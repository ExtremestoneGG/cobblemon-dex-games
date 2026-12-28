package io.github.extremestonegg.cobbleverse;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.hit.HitResult;
import java.util.UUID;
import static org.lwjgl.glfw.GLFW.*;

/** World camera, not a pause screen. Only a real Pokémon in the local world can register. */
final class DexScanner {
    private static DexScanner current;
    private final GameProfile game;
    private final EmeraldLink link;
    private final Perspective previous;
    private final DexIcons icons;
    private final long start=System.nanoTime();
    private UUID target;
    private int ticks,mark,read,away;
    private UUID nextTarget;
    private boolean verifying,dirty=true;
    private final DexCamera camera=new DexCamera();
    private final Lcd ui;
    private final boolean previousHud;
    private int level,hp,maxHp;
    private String description;
    private java.util.concurrent.CompletableFuture<DsHabitat.Guide> alternatives;
    private boolean incompatible;
    private String status="MIRE EM UM POKEMON",name="";
    private DexScanner(MinecraftClient mc,GameProfile profile,DexIcons icons){
        this.game=profile;this.icons=icons;link=CobbleverseClient.dexLink(profile);
        ui=new Lcd(game.ds());previousHud=mc.options.hudHidden;mc.options.hudHidden=true;
        if(game.ds())DexDsRenderer.setOpen(true);else DexboyRenderer.raise();
        previous=mc.options.getPerspective();mc.options.setPerspective(Perspective.FIRST_PERSON);
    }
    static void register(){
        ClientTickEvents.END_CLIENT_TICK.register(mc->{if(CtrScanner.active!=null)CtrScanner.active.tick(mc);else if(current!=null){current.dirty=true;current.tick(mc);}});
    }
    static void start(MinecraftClient mc,GameProfile profile,DexIcons icons){
        if(CobbleverseClient.dexLink(profile)==null||mc.getServer()==null)return;
        if(mc.currentScreen!=null)mc.currentScreen.close();
        current=new DexScanner(mc,profile,icons);PortableSound.play("switch");
    }
    static boolean active(){return current!=null||CtrScanner.active!=null;}
    private void leave(MinecraftClient mc,boolean open){
        current=null;camera.close();mc.options.setPerspective(previous);mc.options.hudHidden=previousHud;
        if(game.ds())DexDsRenderer.setOpen(false);else DexboyRenderer.lower(false);
        if(open)CobbleverseClient.openDex(mc,mark);
    }
    static boolean key(MinecraftClient mc,int key,boolean press){
        if(CtrScanner.active!=null)return CtrScanner.active.key(mc,key,press);
        if(current==null)return false;
        if(key==GLFW_KEY_ESCAPE||key==GLFW_KEY_P||key==GLFW_KEY_ENTER){
            if(press)current.leave(mc,true);
            return true;
        }
        return false;
    }
    static PokemonEntity target(MinecraftClient mc){
        var p=mc.player;
        var eye=p.getCameraPosVec(1);
        var direction=p.getRotationVec(1).multiply(16);
        var wall=p.raycast(16,1,false);
        double limit=wall.getType()==HitResult.Type.MISS?256:eye.squaredDistanceTo(wall.getPos());
        var hit=ProjectileUtil.raycast(p,eye,eye.add(direction),p.getBoundingBox().stretch(direction).expand(1),
                e->e instanceof PokemonEntity && e.isAlive() && !e.isInvisibleTo(p),limit);
        return hit!=null && hit.getEntity() instanceof PokemonEntity mon?mon:null;
    }
    private void tick(MinecraftClient mc){
        if(mc.world==null||mc.player==null||!mc.player.isAlive()||mc.currentScreen!=null ||
                mc.getServer()==null||CobbleverseClient.dexLink(game)!=link ||
                !mc.player.getMainHandStack().isOf(game.ds()?Dexboy.DS:Dexboy.ITEM)){
            leave(mc,false);return;
        }
        if(verifying)return;
        var mon=target(mc);
        if(read!=0){
            // Latch the current entity, not the camera. Ignore brief aim jitter, then
            // release the result on a new target or after looking away for a second.
            UUID candidate=mon==null?null:mon.getUuid();
            if(target.equals(candidate)){away=0;nextTarget=null;return;}
            if(!java.util.Objects.equals(candidate,nextTarget)){nextTarget=candidate;away=0;}
            if(++away<(candidate==null?20:3))return;
            read=mark=ticks=away=0;
            target=nextTarget=null;
            description=null;alternatives=null;incompatible=false;
        }
        if(mon==null){
            target=null;ticks=0;name="";status="MIRE EM UM POKEMON";return;
        }
        if(!mon.getUuid().equals(target)){target=mon.getUuid();ticks=0;PortableSound.play("tick");}
        var species=mon.getPokemon().getSpecies();
        var catalog=link.catalog();
        if(catalog==null)return;
        int id=species.getNationalPokedexNumber();
        name=species.getName();
        if(id<1||id>=catalog.species.length||catalog.species[id]==0){
            incompatible=true;read=id>0?id:-1;ticks=0;
            status="MIRE EM OUTRO POKEMON   /   ESC VOLTAR";
            alternatives=link.alternatives(id);
            return;
        }
        if(link.registered(id)){
            var known=mon.getPokemon();
            result(id,known.getLevel(),known.getCurrentHealth(),known.getMaxHealth(),true);
            return;
        }
        status="ANALISANDO";
        if(++ticks<40)return;
        var server=mc.getServer();
        var who=mc.player.getUuid();var seen=target;
        verifying=true;
        server.execute(()->{
            var p=server.getPlayerManager().getPlayer(who);
            if(p==null || !(p.getServerWorld().getEntity(seen) instanceof PokemonEntity entity)
                    || !entity.isAlive() || !p.canSee(entity) || p.squaredDistanceTo(entity)>324
                    || entity.getPokemon().getSpecies().getNationalPokedexNumber()!=id){
                mc.execute(()->{verifying=false;ticks=0;});return;
            }
            var pokemon=entity.getPokemon();
            var scan=new DexFlags.Scan(id,pokemon.getGender().name().equals("FEMALE"),pokemon.getShiny());
            int lv=pokemon.getLevel(),pv=pokemon.getCurrentHealth(),max=pokemon.getMaxHealth();
            mc.execute(()->{
                if(current!=this)return;
                verifying=false;
                if(CobbleverseClient.dexLink(game)!=link)return;
                if(link.registered(id)){result(id,lv,pv,max,true);return;}
                if(!link.queue(scan)){
                    status="LEITURA INTERROMPIDA";read=id;incompatible=true;alternatives=link.alternatives(id);return;
                }
                result(id,lv,pv,max,false);
            });
        });
    }
    private void result(int id,int lv,int pv,int max,boolean known){
        away=0;nextTarget=null;
        read=id;level=lv;hp=pv;maxHp=max;dirty=true;ticks=40;
        mark=id;
        if(!known)PortableSound.play("confirmation");
        status=(link.caught(id)?"CAPTURADO":known?"JA VISTO":"VISTO")+"   /   ENTER  DETALHES";
        description=(game.ds()||icons==null?"COBBLEMON / ":"")+DexBrowser.entry(icons,id);
    }
    static void lens(net.minecraft.client.util.math.MatrixStack m,net.minecraft.client.render.VertexConsumerProvider out){
        if(CtrScanner.active!=null){CtrScanner.active.paint(m,out);return;}
        if(current==null)return;
        var scan=current;
        if(scan.read==0 || scan.game.ds())scan.camera.draw(m,out,scan.game.ds());
        if(scan.dirty){
            scan.paint();
            scan.dirty=false;
        }
    }
    private void panel(int x,int y,int w,int h,int ink,int edge){
        ui.tile(x,y,w,h,edge);ui.tile(x+2,y+2,w-4,h-4,ink);
    }
    private void badge(int x,int y,int color){
        for(int j=-5;j<=5;j++)for(int i=-5;i<=5;i++){
            int d=i*i+j*j;
            if(d<=26 && (Math.abs(j)>0 && d>6 || d<3))ui.fill(x+i,y+j,1,1,color);
        }
    }
    private void suggestion(String title,String games,int y,int accent,int ink){
        ui.text(title,13,y,accent);
        String line="";
        for(String game:games.split(", ")){
            String next=line.isEmpty()?game:line+", "+game;
            if(next.length()>(ui.width-26)/6){ui.text(line,13,y+=11,ink);line=game;}
            else line=next;
        }
        ui.text(line,13,y+11,ink);
    }
    private void paint(){
        ui.clear();
        boolean ds=game.ds();
        if(ds)DexDsLcd.transparent();else DexboyLcd.transparent();
        int w=ui.width,h=ds?192:160,cx=w/2,cy=h/2;
        int dark=0x103549,medium=0x227696,ice=0xbefaf1,white=0xf3ffff,cyan=0x57e1da;
        int accent=mark>0?0x8cfaab:ticks==0?cyan:0xffe278;
        String title=game.title().toUpperCase(java.util.Locale.ROOT);
        if(read==0 || ds){
            // Notched cyan bezel and small status lamps, all in the handheld LCD plane.
            for(int i=0;i<2;i++){
                int border=i==0?dark:cyan;
                ui.fill(i,i,w-i*2,1,border);ui.fill(i,h-i-1,w-i*2,1,border);
                ui.fill(i,i,1,h-i*2,border);ui.fill(w-1-i,i,1,h-i*2,border);
            }
            panel(4,4,96,18,dark,cyan);badge(15,12,cyan);
            ui.text(title,26,9,white);
            panel(w-57,4,53,18,dark,cyan);
            for(int n=0;n<4;n++)ui.fill(w-50+4*n,16-2*n,3,2*n+1,accent);
            ui.text("DEX",w-29,9,white);
            if(read==0){
                int r=32-ticks/4;
                for(int a=-1;a<=1;a+=2)for(int b=-1;b<=1;b+=2){
                    int x=cx+a*r,y=cy+b*r,dx=x-(a>0?9:0),dy=y-(b>0?9:0);
                    ui.fill(dx-1,y-1,13,4,dark);ui.fill(x-1,dy-1,4,13,dark);
                    ui.fill(dx,y,11,2,accent);ui.fill(x,dy,2,11,accent);
                }
                ui.fill(cx-2,cy-2,5,5,dark);ui.fill(cx-1,cy-1,3,3,white);
                int j=(int)((System.nanoTime()-start)/25_000_000L%100);
                int y=cy-25+Math.min(j,100-j);
                ui.fill(cx-r+3,y,7,1,cyan);ui.fill(cx+r-8,y,7,1,cyan);
            }
            int bar=ds?26:27;
            panel(5,h-bar-3,w-10,bar,dark,cyan);
            ui.center(incompatible?"FORA DESTA EDICAO":read!=0?DexBrowser.clean(name,16)+"   NV "+level:ticks>0?"ANALISANDO  "+ticks*100/40+" / 100":status,cx,h-bar+3,white);
            for(int n=0;n<20;n++)ui.tile(cx-100+10*n,h-12,9,5,n*2<ticks?accent:medium);
        }
        if(ds||read!=0){
            int y=ds?192:0;
            ui.fill(0,y,w,h,medium);
            for(int r=y+10;r<y+h;r+=12)ui.fill(0,r,w,1,0x2a88a2);
            ui.fill(0,y,w,22,dark);
            badge(13,y+10,accent);
            ui.text("POKEDEX  /  "+title,26,y+7,white);
            ui.text(read>0?"N. "+String.format(java.util.Locale.ROOT,"%03d",read):"CAMERA",w-46,y+7,ice);
            if(read==0){
                panel(8,y+31,w-16,117,dark,cyan);
                int top=y+42;
                for(int radius=20;radius>=7;radius-=7){
                    for(int n=0;n<360;n+=3){
                        double a=Math.toRadians(n);
                        ui.fill(cx+(int)Math.round(Math.cos(a)*radius),top+22+(int)Math.round(Math.sin(a)*radius),1,1,medium);
                    }
                }
                double phase=(System.nanoTime()-start)/270000000.0;
                for(int k=5;k<=21;k++)ui.fill(cx+(int)(Math.cos(phase)*k),top+22+(int)(Math.sin(phase)*k),1,1,cyan);
                badge(cx,top+22,accent);
                ui.center(ticks>0?"MANTENHA O FOCO":"LEITURA DE CAMPO",cx,top+55,accent);
                ui.center(ticks>0?"ANALISANDO A ESPECIE":"APONTE PARA UM POKEMON",cx,top+74,white);
                ui.center("ATE 16 BLOCOS    /    2 SEGUNDOS",cx,top+89,ice);
            }else if(incompatible){
                panel(6,y+26,w-12,h-52,dark,cyan);
                ui.text(DexBrowser.clean(name,16),13,y+33,white);
                ui.text("NAO FAZ PARTE DE "+title,13,y+46,0xffd584);
                var guide=alternatives.getNow(null);
                if(guide==null)ui.text("CONSULTANDO OS CARTUCHOS...",13,y+66,ice);
                else if(guide.use().isEmpty())ui.text("SEM OUTRA EDICAO LOCAL COMPATIVEL",13,y+66,ice);
                else{
                    suggestion("USAR A ESPECIE",guide.use(),y+61,cyan,white);
                    suggestion("CAPTURA NA NATUREZA",guide.wild().isEmpty()?"NAO CONFIRMADA":guide.wild(),y+(ds?108:96),cyan,white);
                }
            }else{
                int y1=y+26;
                panel(5,y1,w-10,43,dark,cyan);
                ui.tile(10,y1+5,34,33,ice);
                ui.sprite(icons,read,0,11,y1+4,1);
                String display=DexBrowser.clean(name,12);
                ui.text(display,50,y1+6,white,2);
                ui.text("NV "+level,w-45,y1+10,ice);
                ui.text("PV "+hp+"/"+maxHp,50,y1+27,white);
                ui.fill(114,y1+28,w-134,5,medium);
                ui.fill(114,y1+28,(w-134)*hp/Math.max(maxHp,1),5,accent);
                panel(5,y+72,w-10,h-98,0xe9fffa,cyan);
                int row=y+78;
                String line="";
                for(String word:DexBrowser.clean(description,400).split(" ")){
                    if(line.length()+1+word.length()>(w-22)/6){
                        ui.text(line,11,row,dark);row+=10;line="";
                        if(row+7>y+h-27)break;
                    }
                    line+=(line.isEmpty()?"":" ")+word;
                }
                ui.text(line,11,row,dark);
            }
            ui.fill(0,y+h-22,w,22,dark);
            ui.center(read!=0?status:"WASD  ANDAR     /     ESC  VOLTAR",cx,y+h-14,accent);
        }
        ui.commit();
    }
}
