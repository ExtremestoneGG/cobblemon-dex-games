package io.github.extremestonegg.cobbleverse;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;

import static org.lwjgl.glfw.GLFW.*;

/** Navigation shared by both physical handhelds. One projection for hover, click and drag. */
abstract class DeviceMenu extends Screen {
    final Lcd ui;
    final GameProfile active;
    final Set<GameProfile> installed=EnumSet.noneOf(GameProfile.class),saved=EnumSet.noneOf(GameProfile.class);
    private final Map<GameProfile,CompletableFuture<DexIcons>> images=new EnumMap<>(GameProfile.class);
    private final Matrix4f inverse=new Matrix4f();
    final Path root;
    private boolean mapped,hidden,entered,hud,dragged,pointer=true;
    private int anchor=-1,lastX,lastY,loaded;
    private long second=-1;
    private Perspective previous;
    DexBrowser dex;
    int team;
    boolean dirty=true,changing,canBrowse;
    DeviceMenu(boolean ds,Path root,UUID owner,GameProfile active){
        super(Text.literal(ds?"DexDS":"DexBoy"));
        ui=new Lcd(ds);this.active=active;this.root=root;
        for(var g:ds?GameProfile.DS:GameProfile.GBA){
            Path d=g.folder(root,owner);
            if(Files.isRegularFile(d.resolve("current.cv"))||Files.isRegularFile(d.resolve("backup.cv")))saved.add(g);
            if(Files.isRegularFile(root.resolve("roms").resolve(g.fileName)) &&
                    (ds || !g.legacy(root,owner) || Files.isRegularFile(root.resolve("gen3/Gen3Recomp.exe"))))installed.add(g);
        }
        if(active!=null)icons(active);
        canBrowse=CobbleverseClient.dexLink(active)!=null;
    }
    String waiting(){
        if(active==null)return "START A GAME TO USE THE DEX";
        return "LINKING DEX FOR "+active.title().toUpperCase(Locale.ROOT);
    }
    DexIcons icons(GameProfile g){
        if(g==null||!installed.contains(g))return null;
        return images.computeIfAbsent(g,k->DexIcons.request(root,k)).getNow(null);
    }
    @Override protected void init(){
        if(entered)return;
        previous=client.options.getPerspective();hud=client.options.hudHidden;entered=true;
        client.options.hudHidden=true;client.options.setPerspective(Perspective.FIRST_PERSON);
        if(ui.ds)DexDsRenderer.setOpen(true);
        PortableSound.play("open");
    }
    @Override public void removed(){
        if(!entered)return;
        if(hidden)glfwSetInputMode(client.getWindow().getHandle(),GLFW_CURSOR,GLFW_CURSOR_NORMAL);
        client.options.hudHidden=hud;
        if(!changing)client.options.setPerspective(previous);
        if(ui.ds)DexDsRenderer.setOpen(false);else if(!changing)DexboyRenderer.lower(false);
        if(!changing)PortableSound.play("close");
        entered=false;
    }
    @Override public boolean shouldPause(){return false;}
    @Override public void tick(){
        if(client.player==null || !client.player.isAlive() ||
                !client.player.getMainHandStack().isOf(this instanceof CtrMenu?Dexboy.CTR:ui.ds?Dexboy.DS:Dexboy.ITEM)){close();return;}
        if(ui.ds && !hidden && client.isWindowFocused()){
            long window=client.getWindow().getHandle();
            if(glfwGetWindowAttrib(window,GLFW_VISIBLE)!=0 && glfwGetWindowAttrib(window,GLFW_FOCUSED)!=0){
                if(client.mouse.isCursorLocked())client.mouse.unlockCursor();
                glfwSetInputMode(window,GLFW_CURSOR,GLFW_CURSOR_HIDDEN);hidden=true;
            }
        }
        int count=0,done=0;
        for(var p:CobblemonClient.INSTANCE.getStorage().getParty().getSlots())if(p!=null)count++;
        for(var task:images.values())if(task.isDone())done++;
        boolean available=CobbleverseClient.dexLink(active)!=null;
        if(done!=loaded||team!=count||canBrowse!=available){
            loaded=done;team=count;canBrowse=available;dirty=true;
        }
        if(dex!=null&&!dex.live()){dex=null;reset();}
    }
    @Override public void render(DrawContext c,int x,int y,float t){
        if(hidden)ControlHints.pointer(c,x,y,ui.down>=0);
        String msg=ui.ds?DexDsRenderer.adjustment():null;
        if(msg!=null)c.drawText(textRenderer,msg,9,height-18,0xff9af5c6,true);
    }
    final void update(MatrixStack m,float t){
        inverse.set(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix())
                .mul(m.peek().getPositionMatrix()).invert();
        mapped=t>.82f;
        if(pointer && mapped && anchor<0){
            var w=client.getWindow();
            hover(point(client.mouse.getX()*width/w.getWidth(),client.mouse.getY()*height/w.getHeight()),false);
        }
        long now=System.currentTimeMillis()/1000;
        DexIcons icons=dex==null?null:icons(active);
        if(!dirty && !(dex!=null?dex.changed(icons):ui.ds&&now!=second))return;
        dirty=false;second=now;
        ui.clear();
        if(dex==null)home();else dex.paint(icons);
        ui.commit();
    }
    int point(double x,double y){
        if(!mapped||width<1||height<1)return -1;
        float sx=(float)(2*x/width-1),sy=(float)(1-2*y/height);
        var a=inverse.transform(new Vector4f(sx,sy,-1,1));
        var b=inverse.transform(new Vector4f(sx,sy,1,1));
        a.div(a.w);b.div(b.w);
        if(Math.abs(b.z-a.z)<.0001f)return -1;
        a.lerp(b,((ui.ds?DexDsRenderer.LCD:.1f)-a.z)/(b.z-a.z));
        x=ui.width*(.5+a.x*16/9);
        y=ui.ds?288-(a.y+DexDsRenderer.CENTER)*3072/6.75:(3.25f/16-a.y)*(160f*16/6);
        if(x<0||x>=ui.width||y<ui.base||y>=(ui.ds?384:160))return -1;
        return (int)y*256+(int)x;
    }
    final void reset(){
        ui.focus=ui.hover=ui.down=anchor=-1;ui.controls.clear();dirty=true;
    }
    private void hover(int pos,boolean sound){
        int next=ui.hit(pos);
        if(ui.hover!=next || ui.focus!=-1){
            if(sound && next>=0 && next!=ui.hover)PortableSound.play("tick");
            ui.hover=next;ui.focus=-1;dirty=true;
        }
    }
    @Override public void mouseMoved(double x,double y){pointer=true;if(anchor<0)hover(point(x,y),true);}
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==1){back();return true;}
        if(button!=0)return false;
        pointer=true;anchor=point(x,y);hover(anchor,false);
        ui.down=ui.hover;lastY=anchor>>8;lastX=anchor&255;dragged=false;dirty=true;
        if(dex!=null&&dex.scrollbar(anchor)){dex.dragBar(lastY);dragged=true;}
        return true;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
        if(button!=0||anchor<0)return false;
        int p=point(x,y);
        if(p<0){dragged=true;hover(-1,false);return true;}
        int by=p>>8,bx=p&255;
        if(dex!=null && dex.scrollbar(anchor)){
            dex.dragBar(by);dragged=dirty=true;
        }else if(dex!=null && dex.listArea(anchor)){
            int delta=(lastY-by)/dex.rowHeight();
            if(Math.abs(by-(anchor>>8))>4)dragged=true;
            if(delta!=0){dex.dragRows(delta);lastY-=delta*dex.rowHeight();dirty=true;}
        }else if(this instanceof CtrMenu shelf && swipe(anchor)){
            if(Math.abs(shelf.inGuide()?by-lastY:bx-lastX)>4)dragged=true;
            if(dragged){shelf.drag(lastX-bx,lastY-by);lastX=bx;lastY=by;dirty=true;}
        }else if(dex==null && swipe(anchor) && Math.abs(bx-lastX)>=37){
            page(bx<lastX?1:-1);lastX=bx;dragged=dirty=true;
        }
        hover(dragged?-1:p,false);
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button){
        if(button!=0)return false;
        int hit=ui.hit(point(x,y)),start=ui.down;
        boolean tap=anchor>=0 && !dragged && hit>=0 && start==hit;
        if(dragged && this instanceof CtrMenu shelf)shelf.snap();
        ui.down=anchor=-1;dirty=true;
        if(tap)activate(hit);
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        int step=-(int)Math.signum(vertical);
        if(step==0)return true;
        if(ui.ds && (hasShiftDown() || hasControlDown()))DexDsRenderer.adjust(vertical,hasShiftDown());
        else if(dex!=null)dex.scroll(step);
        else if(ui.ds && point(x,y)<0)DexDsRenderer.adjust(vertical,false);
        else page(step);
        dirty=true;return true;
    }
    final void browse(int id){
        var link=CobbleverseClient.dexLink(active);
        if(link==null){CampaignNotice.show("Start a game on this device to open the Pokédex.");return;}
        dex=new DexBrowser(ui,link,client.player.isCreative(),id);
        reset();
    }
    final void back(){
        PortableSound.play("back");
        if(dex!=null){if(!dex.back())dex=null;reset();}
        else if(!backHome())close();
    }
    final void activate(int action){
        if(action<0)return;
        if(dex==null){homeAction(action);return;}
        if(action==DexBrowser.BACK){back();return;}
        if(action==DexBrowser.SCAN){DexScanner.start(client,active,icons(active));return;}
        dex.action(action);reset();
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        pointer=false;ui.hover=-1;dirty=true;
        if(key==GLFW_KEY_ESCAPE||key==GLFW_KEY_BACKSPACE){back();return true;}
        if(key==GLFW_KEY_TAB){ui.tab(hasShiftDown());PortableSound.play("tick");return true;}
        if((key==GLFW_KEY_ENTER||key==GLFW_KEY_SPACE||key==GLFW_KEY_KP_ENTER)&&ui.focus>=0){
            activate(ui.focus);return true;
        }
        if(dex!=null||key!=GLFW_KEY_DOWN&&key!=GLFW_KEY_UP)ui.focus=-1;
        if(dex!=null){
            int action=dex.key(key);
            if(action>=0)activate(action);
        }else if(key==GLFW_KEY_P && !(this instanceof CtrMenu)){backHome();browse(0);}
        else homeKey(key);
        return true;
    }
    abstract void home();
    abstract void homeAction(int key);
    abstract void homeKey(int key);
    abstract void page(int step);
    abstract boolean swipe(int point);
    boolean backHome(){return false;}
}
