package io.github.extremestonegg.cobbleverse;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.VertexConsumerProvider;
import java.util.*;
import static org.lwjgl.glfw.GLFW.*;

final class CtrScanner {
    static CtrScanner active;
    private final CtrNotebook book;
    private final Perspective previous;
    private final boolean hud;
    private final Lcd ui=new Lcd(true);
    private final DexCamera lens=new DexCamera();
    private UUID target,candidate;
    private int generation,away;
    private int ticks,found,level,hp,max;
    private boolean waiting,dirty=true;
    private String status="MIRE EM UM POKEMON",outside="";
    private static final int INK=0x12344c,DEEP=0x09263a,MINT=0x66f4d8,PAPER=0xf2fafc,DIM=0x42657a;
    private CtrScanner(MinecraftClient mc,CtrNotebook book){
        this.book=book;
        hud=mc.options.hudHidden;previous=mc.options.getPerspective();
        mc.options.hudHidden=true;mc.options.setPerspective(Perspective.FIRST_PERSON);
        DexDsRenderer.setOpen(true);PortableSound.play("switch");
    }
    static void start(MinecraftClient mc,CtrNotebook book){
        if(mc.getServer()==null||mc.player==null||!mc.player.getMainHandStack().isOf(Dexboy.CTR))return;
        if(mc.currentScreen!=null)mc.currentScreen.close();
        active=new CtrScanner(mc,book);
    }
    private void leave(MinecraftClient mc,boolean open){
        active=null;lens.close();mc.options.hudHidden=hud;mc.options.setPerspective(previous);
        DexDsRenderer.setOpen(false);
        if(open && mc.player!=null&&mc.world!=null){
            var menu=new CtrMenu(CobbleverseClient.localRoot(),mc.player.getUuid(),book.game);
            mc.setScreen(menu);
            if(found>0)menu.showBook(book,found);
        }
    }
    boolean key(MinecraftClient mc,int key,boolean press){
        if(key!=GLFW_KEY_ESCAPE&&key!=GLFW_KEY_ENTER&&key!=GLFW_KEY_P)return false;
        if(press)leave(mc,true);
        return true;
    }
    void tick(MinecraftClient mc){
        if(mc.player==null||mc.world==null||mc.getServer()==null||!mc.player.isAlive()||
                mc.currentScreen!=null||!mc.player.getMainHandStack().isOf(Dexboy.CTR)){
            leave(mc,false);return;
        }
        var mon=DexScanner.target(mc);
        var id=mon==null?null:mon.getUuid();
        // Hold a completed card through aim jitter, but never block the next scan.
        if(found!=0){
            if(Objects.equals(target,id)){away=0;candidate=null;return;}
            if(!Objects.equals(candidate,id)){candidate=id;away=0;}
            if(++away<(id==null?20:3))return;
            away=0;candidate=null;
        }
        if(!Objects.equals(target,id)){
            target=id;generation++;ticks=found=0;waiting=false;dirty=true;status="MIRE EM UM POKEMON";
        }
        if(mon==null||found!=0||waiting)return;
        int n=mon.getPokemon().getSpecies().getNationalPokedexNumber();
        if(n<1||n>=book.entries.length){
            found=-1;status="FORA DESTA EDICAO";dirty=true;
            outside=DexBrowser.clean(mon.getPokemon().getSpecies().getName(),18);return;
        }
        boolean known=book.seen.get(n);
        dirty=true;status="ANALISANDO";
        if(++ticks<40&&!known)return;
        waiting=true;
        int attempt=generation;
        var owner=mc.player.getUuid();
        var server=mc.getServer();
        server.execute(()->{
            var p=server.getPlayerManager().getPlayer(owner);
            if(p==null||!(p.getServerWorld().getEntity(id) instanceof PokemonEntity e)||!e.isAlive()
                    ||e.isInvisibleTo(p)||!p.canSee(e)||p.squaredDistanceTo(e)>324||e.getPokemon().getSpecies().getNationalPokedexNumber()!=n){
                mc.execute(()->{if(active==this&&attempt==generation&&id.equals(target)){
                    waiting=false;ticks=0;status="AJUSTE A MIRA";dirty=true;
                }});return;
            }
            var pokemon=e.getPokemon();
            int lv=pokemon.getLevel(),life=pokemon.getCurrentHealth(),total=pokemon.getMaxHealth();
            mc.execute(()->{
                if(active!=this||attempt!=generation||!id.equals(target))return;
                level=lv;hp=life;max=total;found=n;ticks=40;waiting=false;
                status=book.caught.get(n)?"CAPTURADO":known?"JA VISTO":"VISTO";
                book.observe(n);dirty=true;
                if(!known)PortableSound.play("confirmation");
            });
        });
    }
    private void corners(int cx,int cy,int r,int accent){
        for(int a=-1;a<=1;a+=2)for(int b=-1;b<=1;b+=2){
            int x=cx+a*r,y=cy+b*r,left=x-(a>0?10:0),top=y-(b>0?10:0);
            ui.fill(left-1,y-1,14,4,DEEP);ui.fill(x-1,top-1,4,14,DEEP);
            ui.fill(left,y,12,2,accent);ui.fill(x,top,2,12,accent);
        }
    }
    private void finder(String game,int accent){
        ui.tile(-26,6,game.length()*6+30,18,DEEP);
        ui.tile(-19,11,8,8,accent);ui.fill(-17,13,4,4,DEEP);
        ui.text(game,-4,12,PAPER);
        ui.tile(216,6,66,18,DEEP);
        for(int n=0;n<4;n++)ui.fill(222+4*n,18-2*n,3,2*n+1,accent);
        ui.text("SCAN",247,12,accent);
        corners(127,95,41-ticks/4,accent);
        if(found==0){
            ui.fill(125,93,6,6,DEEP);ui.fill(126,94,4,4,accent);ui.fill(127,95,2,2,DEEP);
        }
        ui.tile(32,161,192,25,DEEP);
        String label=found>0?book.entries[found].name()+"   NV "+level:
                ticks>0?status+"   "+ticks*100/40+"%":status;
        ui.center(label,128,167,PAPER);
        for(int i=0;i<20;i++)ui.fill(39+9*i,179,7,3,i*2<ticks?accent:0x2a596c);
    }
    private void card(){
        var s=book.entries[found];
        ui.tile(8,225,240,78,PAPER);ui.tile(13,230,69,68,0xd5eeef);
        if(book.icons!=null)book.icons.drawFit(ui,found,47,264,2,65,64);
        else ui.center("N. "+found,47,260,DIM);
        int size=s.name().length()<=12?2:1;
        ui.text(s.name(),90,235,INK,size);
        ui.text(s.types(),90,255,0x007669);
        ui.text("NV "+level+"    PV "+hp+"/"+max,90,273,INK);
        ui.fill(90,287,148,5,0xd2e2eb);
        int health=Math.clamp(148L*hp/Math.max(1,max),0,148);
        ui.fill(90,287,health,5,health<30?0xd75645:health<74?0xe8a739:0x009b7f);
        ui.tile(8,310,117,39,INK);ui.tile(131,310,117,39,INK);
        ui.center("ALTURA",66,317,MINT);ui.center("PESO",189,317,MINT);
        ui.center(s.height()/10+","+s.height()%10+" M",66,333,PAPER);
        ui.center(s.weight()/10+","+s.weight()%10+" KG",189,333,PAPER);
    }
    private void focus(String game,int accent){
        ui.tile(8,225,240,124,INK);
        corners(127,260,21,accent);
        for(int j=-10;j<=10;j++)for(int i=-10;i<=10;i++){
            int d=i*i+j*j;
            if(d<=100&&(Math.abs(j)>1&&d>22||d<7))ui.fill(128+i,261+j,1,1,accent);
        }
        if(found<0){
            ui.center(outside,128,293,accent);
            ui.center("ESTA ESPECIE NAO FAZ PARTE DE",128,312,PAPER);
            ui.center(game,128,327,PAPER);
        }else{
            ui.center(ticks>0?"MANTENHA O FOCO":"LEITURA DE CAMPO",128,293,accent);
            ui.center("APONTE PARA UM POKEMON",128,312,PAPER);
            ui.center("ATE 16 BLOCOS   /   2 SEGUNDOS",128,327,0xadd9ea);
        }
    }
    void paint(MatrixStack stack,VertexConsumerProvider out){
        lens.draw(stack,out,true);
        if(!dirty)return;
        dirty=false;ui.clear();DexDsLcd.transparent();
        int accent=found<0?0xffb796:found>0?0x98ffb5:ticks>0?0xffde85:MINT;
        String game=book.game.title.toUpperCase(Locale.ROOT);
        finder(game,accent);
        ui.fill(0,192,256,192,DEEP);
        ui.fill(0,192,256,25,INK);ui.fill(0,216,256,1,accent);
        ui.text("POKEDEX   /   "+game,10,201,PAPER);
        String code=found>0?"N. "+found:"CAMERA";
        ui.text(code,246-code.length()*6,201,accent);
        if(found>0)card();else focus(game,accent);
        ui.center(found>0?status+"    /    ENTER  DETALHES":"WASD  MOVER       ESC  VOLTAR",128,364,accent);
        ui.commit();
    }
}
