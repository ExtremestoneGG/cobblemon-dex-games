package io.github.extremestonegg.cobbleverse;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.*;
import static org.lwjgl.glfw.GLFW.*;
import static io.github.extremestonegg.cobbleverse.DsBridge.*;

/** The world renderer and emulator clocks are independent, even when textures repeat. */
public final class FrameMonitor {
    private static final Series host=new Series(),game=new Series();
    private static volatile boolean enabled;
    private static boolean visible;
    private static Path directory;
    private static DsBridge bridge;
    private static int read;
    private static long previous,sequence;
    private static Capture capture;
    private static Thread lastWriter;
    private static final int WIDTH=132;
    private static final int INK=0xff103b46,MINT=0xff88dfc1,RED=0xffff947e,CREAM=0xffedffef;
    private FrameMonitor(){}
    static void register(Path root){
        directory=root.resolve("diagnostics");
        WorldRenderEvents.START.register(ctx->{if(enabled)frame();});
        HudRenderCallback.EVENT.register((ctx,t)->{
            if(enabled && MinecraftClient.getInstance().currentScreen==null)draw(ctx);
        });
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->
            ScreenEvents.afterRender(screen).register((s,ctx,x,y,t)->{if(enabled)draw(ctx);}));
        ClientPlayConnectionEvents.DISCONNECT.register((h,c)->reset());
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc->{
            reset();
            if(lastWriter!=null)try{lastWriter.join(2500);}
            catch(InterruptedException ex){Thread.currentThread().interrupt();}
        });
    }
    private static synchronized void reset(){
        if(capture!=null)stop();
        visible=enabled=false;
        bridge=null;
    }
    public static synchronized boolean hotkey(MinecraftClient mc,int key,int action){
        if((key!=GLFW_KEY_1 && key!=GLFW_KEY_2) || mc.player==null || mc.world==null
                || (mc.currentScreen!=null && !(mc.currentScreen instanceof DsScreen)
                && !(mc.currentScreen instanceof EmeraldScreen) && !(mc.currentScreen instanceof DeviceMenu)))return false;
        if(action!=GLFW_PRESS)return true;
        if(!enabled){
            game.clear();host.clear();previous=sequence=0;bridge=null;
        }
        if(key==GLFW_KEY_1)visible=!visible;
        else if(capture!=null)stop();
        else{
            capture=new Capture();
            var job=capture;
            lastWriter=Thread.ofPlatform().daemon().name("CobbleGames-FPS").start(()->job.write(mc));
        }
        enabled=visible || capture!=null;
        if(!enabled)bridge=null;
        return true;
    }
    private static void stop(){
        capture.open=false;
        capture=null;
    }

    static void sample(String title,long frame,long now,long last){
        if(enabled && last!=0)emulated(title,frame,now,(int)Math.clamp((now-last)/1000,1,Integer.MAX_VALUE));
    }
    private static synchronized void emulated(String title,long frame,long now,int us){
        if(!enabled || us<=0)return;
        if(!title.equals(game.name))game.clear();
        game.name=title;
        game.add(us,now);
        if(capture!=null)capture.add("game",title,frame,now,us);
    }
    private static synchronized void frame(){
        long now=System.nanoTime();
        var ds=DsView.current==null?null:DsView.current.session.bridge;
        if(ds!=bridge){
            bridge=ds;read=ds==null?0:ds.get(NUMBER);
            game.clear();
        }
        if(ds!=null){
            int n=ds.get(NUMBER);
            if(n-read>RING){
                if(capture!=null)capture.dropped+=n-read-RING;
                read=n-RING;
            }
            // Drain every DS frame, including multiple steps between two Minecraft renders.
            long at=now;
            for(int i=n;i>read;i--)at-=1000L*ds.get(CLOCK+4*(i&(RING-1)));
            while(read<n){
                int us=ds.get(CLOCK+4*(++read&(RING-1)));
                at+=1000L*us;
                emulated(DsView.current.session.title(),read,at,us);
            }
        }
        if(previous!=0){
            int us=(int)Math.clamp((now-previous)/1000,1,Integer.MAX_VALUE);
            host.add(us,now);
            if(capture!=null)capture.add("Minecraft",game.active(now)?game.name:"",++sequence,now,us);
        }
        previous=now;
    }

    private static final class Series {
        final int[] times=new int[1024];
        int size,pos,peak;
        long last;
        String name="";
        void clear(){size=pos=0;last=0;name="";}
        void add(int us,long now){
            last=now;
            times[pos++]=us;pos&=1023;
            if(size<times.length)size++;
        }
        boolean active(long now){return size>0 && now-last<1_500_000_000L;}
        int get(int ago){return times[(pos-1-ago)&1023];}
        String rate(){
            long total=0;peak=0;
            int n=0;
            while(n<size && total<1_000_000){
                int us=get(n++);
                total+=us;peak=Math.max(peak,us);
            }
            return Math.round(n*1_000_000.0/total)+" FPS";
        }
    }
    private static String ms(int us){
        long tenths=(us+50L)/100;
        return tenths/10+"."+tenths%10+" ms";
    }
    private static final int[] graph=new int[WIDTH-8];
    private static void draw(DrawContext c){
        var mc=MinecraftClient.getInstance();
        if(mc.player==null)return;
        var font=mc.textRenderer;
        var m=c.getMatrices();
        m.push();m.translate(0,0,494);
        float scale=Math.min(1f,c.getScaledWindowWidth()/650f);
        m.scale(scale,scale,1);
        int x=(int)(c.getScaledWindowWidth()/scale)-WIDTH-7,y=7;
        if(!visible || mc.currentScreen instanceof CampaignScreen){
            if(capture!=null){
                c.fill(x+90,y,x+WIDTH,y+14,0xe50d252c);
                c.drawText(font,"● REC",x+96,y+3,RED,false);
            }
            m.pop();return;
        }
        long now=System.nanoTime();
        boolean live;
        String title,speed,interval,peak;
        int count;
        synchronized(FrameMonitor.class){
            live=game.active(now);
            title=live?game.name:"Jogo";
            speed=live?game.rate():"— FPS";
            interval=live?ms(game.get(0)):"— ms";
            peak=live?ms(game.peak):"— ms";
            count=live?Math.min(graph.length,game.size):0;
            for(int i=0;i<count;i++)graph[i]=game.get(i);
        }
        var active=bridge;
        int renderer=live&&active!=null?active.get(RENDERER):0;
        c.fill(x,y,x+WIDTH,y+(renderer==0?77:89),0xe80b252e);
        c.fill(x,y,x+WIDTH,y+14,MINT);
        c.drawText(font,"§l"+title,x+4,y+3,INK,false);
        c.drawText(font,speed,x+WIDTH-font.getWidth(speed)-4,y+3,INK,false);
        c.drawText(font,interval,x+4,y+17,CREAM,false);
        String label="Pico "+peak;
        c.drawText(font,label,x+WIDTH-font.getWidth(label)-4,y+17,CREAM,false);
        int floor=y+54;
        c.fill(x+4,y+28,x+WIDTH-4,floor,0x9902151c);
        for(int bar=1;bar<=2;bar++)c.fill(x+4,floor-9*bar,x+WIDTH-4,floor-9*bar+1,0x665ca99b);
        for(int i=0;i<count;i++){
            int us=graph[i],column=x+WIDTH-5-i;
            int height=Math.clamp(Math.round(us*.00054f),1,26);
            c.fill(column,floor-height,column+1,floor,us>25000?RED:0xff6cdabb);
        }
        if(!live)c.drawCenteredTextWithShadow(font,"Aguardando jogo",x+WIDTH/2,y+37,CREAM);
        c.drawText(font,"Minecraft",x+4,y+57,CREAM,false);
        String rate=host.active(now)?host.rate():"— FPS";
        c.drawText(font,rate,x+WIDTH-font.getWidth(rate)-4,y+57,CREAM,false);
        if(renderer!=0){
            c.drawText(font,(renderer&VULKAN)!=0?"3DS · Vulkan":"3DS · OpenGL",x+4,y+68,MINT,false);
            String resolution=active.get(SCALE)+"×";
            c.drawText(font,resolution,x+WIDTH-font.getWidth(resolution)-4,y+68,MINT,false);
        }
        c.drawText(font,capture==null?"ALT+2  Gravar":"● REC   ALT+2  Parar",x+4,y+(renderer==0?67:79),capture==null?MINT:RED,false);
        m.pop();
    }

    private record Row(long elapsed,String source,String title,long frame,int us,int renderer,int scale){
        String video(){
            if(renderer==0)return ",,,,";
            if((renderer&VULKAN)==0)return ",OpenGL,"+scale+",,";
            return ",Vulkan,"+scale+","+((renderer&ASYNC_SHADERS)!=0?1:0)+","+((renderer&ASYNC_PRESENT)!=0?1:0);
        }
    }
    private static final class Capture {
        private final long start=System.nanoTime();
        private final ArrayBlockingQueue<Row> queue=new ArrayBlockingQueue<>(8192);
        private volatile boolean open=true;
        private long dropped;
        void add(String source,String title,long frame,long now,int us){
            var active=bridge;
            int renderer=active==null?0:active.get(RENDERER);
            int scale=renderer==0?0:active.get(SCALE);
            if(now>=start && !queue.offer(new Row((now-start)/1000,source,title,frame,us,renderer,scale)))dropped++;
        }
        void write(MinecraftClient mc){
            String name="frames-"+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))+".csv";
            try{
                Files.createDirectories(directory);
                try(var out=Files.newBufferedWriter(directory.resolve(name),StandardOpenOption.CREATE_NEW)){
                    out.write("elapsed_us,source,game,frame,frame_time_us,over_25ms,ctr_renderer,ctr_scale,async_shaders,async_present\n");
                    long flush=start;
                    while(open || !queue.isEmpty()){
                        Row row=queue.poll(100,TimeUnit.MILLISECONDS);
                        if(row!=null)out.write(row.elapsed+","+row.source+","+row.title+","+row.frame+","+row.us+","+(row.us>25000?1:0)+row.video()+"\n");
                        if(System.nanoTime()-flush>=1_000_000_000L){out.flush();flush=System.nanoTime();}
                    }
                }
                CobbleverseClient.LOG.info("CobbleGames FPS | {} | {} amostras perdidas",name,dropped);
                mc.execute(()->{if(mc.player!=null)CampaignNotice.show("Gravação em diagnostics/"+name
                        +(dropped>0?" • "+dropped+" amostras perdidas":""));});
            }catch(Exception e){
                CobbleverseClient.LOG.warn("Falha no registro de quadros",e);
                mc.execute(()->{
                    synchronized(FrameMonitor.class){
                        if(capture==this){stop();enabled=visible;}
                    }
                    CampaignNotice.show("Falha ao gravar as medições. Confira a pasta diagnostics.");
                });
            }
        }
    }
}
