package io.github.extremestonegg.cobbleverse;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.client.gui.PokemonGuiUtilsKt;
import com.cobblemon.mod.common.client.gui.ProfileTransformType;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.pokemon.RenderablePokemon;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import org.joml.Quaternionf;
import java.util.*;
import static org.lwjgl.glfw.GLFW.*;

/** Upper LCD for inspection, lower LCD for navigation. Everything belongs to the selected title. */
final class CtrGuide {
    private final CtrNotebook book;
    private final Lcd ui;
    private final boolean creative;
    private int species=1,member,top,pending;
    private boolean roster,back,shiny;
    private CtrMovePanel moves;
    private static final int WHITE=0xffffff,INK=0x1e354d,DIM=0x47637b,BLUE=0x236caa,TEAL=0x007967;
    private static final String[] STATS={"PV","ATQ","DEF","ATQ ESP","DEF ESP","VEL"};
    CtrGuide(CtrNotebook book,Lcd ui,boolean creative,int initial){
        this.book=book;this.ui=ui;this.creative=creative;
        int first=initial>0?initial:book.seen.nextSetBit(1);
        species=Math.clamp(first,1,book.entries.length-1);
        roster=book.team.length>0&&initial==0;
        select(0);
    }
    private int id(){return roster?book.team[member].id():species;}
    private boolean egg(){return roster&&book.team[member].egg();}
    private boolean visible(int i){return creative||book.seen.get(i);}
    private boolean show(){return !egg()&&visible(id());}
    private boolean rare(){return shiny^(roster&&book.team[member].shiny());}
    private int count(){return roster?book.team.length:book.entries.length-1;}
    private int current(){return roster?member:species-1;}
    private void select(int step){
        int index=Math.clamp(current()+step,0,count()-1);
        if(roster)member=index;else species=index+1;
        top=Math.clamp(top,Math.max(0,index-3),Math.min(index,Math.max(0,count()-4)));
        moves=null;shiny=back=false;
    }
    void move(int step){
        if(moves!=null)moves.move(step);
        else select(step);
    }
    void drag(int n){
        pending+=n;
        int height=moves!=null?20:30;
        if(Math.abs(pending)>=height){move(pending/height);pending%=height;}
    }
    boolean key(int code){
        switch(code){
            case GLFW_KEY_UP->move(-1);case GLFW_KEY_DOWN->move(1);
            case GLFW_KEY_LEFT,GLFW_KEY_PAGE_UP->move(-4);
            case GLFW_KEY_RIGHT,GLFW_KEY_PAGE_DOWN->move(4);
            case GLFW_KEY_HOME->move(-999);case GLFW_KEY_END->move(999);
            case GLFW_KEY_S->scan();
            case GLFW_KEY_T->press(roster?101:102);
            case GLFW_KEY_R->press(104);case GLFW_KEY_G->press(106);
            default->{return false;}
        }
        return true;
    }
    boolean back(){
        if(moves==null)return false;
        if(!moves.back())moves=null;
        pending=0;return true;
    }
    void scan(){CtrScanner.start(MinecraftClient.getInstance(),book);}
    void press(int key){
        pending=0;
        if(key==101||key==102&&book.team.length>0){roster=key==102;top=0;select(0);return;}
        if(key==103){scan();return;}
        if(key==104&&show()){back=!back;return;}
        if(key==105&&show()){shiny=!shiny;return;}
        if(key==106&&show()){
            moves=moves==null?new CtrMovePanel(book.entries[id()].moves(),roster?book.team[member].moves():null):null;
            return;
        }
        if(moves!=null)moves.press(key);
        else if(key>=120&&key<124)select(top+key-120-current());
    }
    private String tag(int id){return book.caught.get(id)?"CAPTURADO":book.seen.get(id)?"VISTO":"---";}
    private void tab(int key,int x,int w,String title,boolean on){
        if(key>=0)ui.target(key,x,196,w,20);
        ui.tile(x,196,w,20,on?TEAL:ui.hot(key)?0xb3edde:WHITE);
        ui.center(title,x+w/2,202,on?WHITE:key<0?0x96a6b5:INK);
        if(ui.hot(key))ui.fill(x+6,214,w-12,2,0x2ccdb6);
    }
    private static String decimal(int v){return v/10+","+v%10;}
    private void upper(){
        ui.fill(-32,0,320,192,0xe6eef3);
        ui.fill(-32,0,320,23,INK);
        ui.text(book.game.title.toUpperCase(Locale.ROOT),-22,8,WHITE);
        String section=roster?"EQUIPE":"POKEDEX";
        ui.text(section,277-6*section.length(),8,0x9df7e1);
        ui.tile(-24,30,133,133,WHITE);
        ui.tile(115,30,165,133,WHITE);
        for(int i=0;i<4;i++){
            int x=(i&1)==0?-18:101,y=i<2?36:155;
            ui.fill(x-((i&1)*7),y,9,2,0x91c9d5);
            ui.fill(x,y-(i<2?0:7),2,9,0x91c9d5);
        }
        int id=id();
        var entry=book.entries[id];
        String name=egg()?"OVO":show()?entry.name():"???";
        ui.text(egg()?"EQUIPE":"N. "+id,124,39,DIM);
        String label=egg()?"":tag(id);
        ui.text(label,271-label.length()*6,39,TEAL);
        ui.text(name,124,54,INK,name.length()>12?1:2);
        if(!show()){
            ui.center("?",42,93,DIM);
            ui.text(egg()?"AGUARDE A ECLOSAO":"USE O SCAN PARA",124,92,DIM);
            if(!egg())ui.text("IDENTIFICAR",124,106,DIM);
        }else{
            ui.text(entry.types(),124,75,BLUE);
            ui.fill(124,87,147,1,0xdce7ee);
            if(rare())ui.center("SHINY",42,147,0xa2690c);
            if(roster){
                var p=book.team[member];
                ui.text("NV "+p.level()+"    PV "+p.hp()+"/"+p.max(),124,94,INK);
                ui.fill(124,105,144,4,0xdce7ee);
                int hp=144*p.hp()/Math.max(1,p.max());
                ui.fill(124,105,hp,4,hp<29?0xcf4340:hp<72?0xe19e31:TEAL);
                ui.text(p.nature()+"   /   "+p.friendship(),124,116,DIM);
                ui.text(p.ability(),124,130,BLUE);
                ui.text(p.item().contains("NONE")?"SEM ITEM":p.item(),124,144,DIM);
            }else{
                ui.text(decimal(entry.height())+" M    "+decimal(entry.weight())+" KG",124,94,DIM);
                for(int i=0;i<6;i++){
                    int x=124+i/3*78,y=111+i%3*15,v=entry.stats()[i];
                    ui.text(STATS[i],x,y,DIM);ui.text(""+v,x+47,y,INK);
                    ui.fill(x,y+9,66,2,0xdce7ee);ui.fill(x,y+9,Math.min(66,v*66/180),2,i<3?TEAL:BLUE);
                }
            }
        }
        if(roster){
            int total=0;for(int x:book.boxes)if(x!=0)total++;
            ui.center("PC   "+total+" POKEMON   /   "+book.boxes.length/30+" BOXES",128,175,INK);
        }else ui.center("VISTOS "+book.seen.cardinality()+"     CAPTURADOS "+book.caught.cardinality()+"     TOTAL "+(book.entries.length-1),128,175,INK);
    }
    private void scrollBar(int rows,int size,int offset){
        if(rows<=size)return;
        int h=Math.max(9,120*size/rows);
        ui.fill(249,221,3,120,0xc0d1de);
        ui.fill(249,221+(120-h)*offset/(rows-size),3,h,TEAL);
    }
    private void list(){
        for(int i=0;i<4&&top+i<count();i++){
            int row=top+i,y=221+i*31;
            var p=roster?book.team[row]:null;
            int id=roster?p.id():row+1;
            boolean on=row==current(),egg=roster&&p.egg(),known=visible(id)&&!egg;
            ui.target(120+i,5,y,240,29);
            ui.tile(5,y,240,29,on?INK:ui.hot(120+i)?0xb4f2e7:WHITE);
            ui.tile(8,y+1,42,27,on?0xdbf4f5:0xe9f1f6);
            if(known&&book.icons!=null)book.icons.drawFit(ui,id,29,y+14,1,40,25);
            else ui.center("?",29,y+11,DIM);
            ui.text(Integer.toString(roster?row+1:id),56,y+11,on?0xa1dfee:DIM);
            ui.text(egg?"OVO":known?book.entries[id].name():"???",82,y+11,on?WHITE:INK);
            String right=roster?"NV "+p.level():tag(id);
            ui.text(right,237-right.length()*6,y+11,on?0xadeadc:DIM);
            if(ui.hot(120+i))ui.fill(241,y+4,3,21,0x16c4ac);
        }
        scrollBar(count(),4,top);
    }
    void paint(){
        upper();
        ui.fill(0,192,256,192,0xe5edf3);
        if(moves!=null&&moves.details(ui))return;
        tab(101,5,82,"POKEDEX",!roster);
        tab(book.team.length>0?102:-1,91,78,"EQUIPE",roster);
        tab(103,173,78,"SCAN",false);
        if(moves!=null)moves.list(ui);else list();
        ui.button(100,5,349,61,30,"VOLTAR",true);
        ui.button(show()?106:-1,69,349,66,30,moves!=null?"LISTA":"GOLPES",false);
        ui.button(show()?104:-1,138,349,55,30,back?"FRENTE":"VIRAR",false);
        ui.button(show()?105:-1,196,349,55,30,rare()?"NORMAL":"SHINY",false);
    }

    private int last=-1;
    private boolean alternate;
    private RenderablePokemon model;
    private FloatingState state;
    void draw(MatrixStack matrices){
        if(!show())return;
        if(last!=id()||alternate!=rare()){
            last=id();alternate=rare();model=null;
            var species=PokemonSpecies.getByPokedexNumber(last,"cobblemon");
            if(species==null)return;
            model=new RenderablePokemon(species,alternate?Set.of("shiny"):Set.of(),ItemStack.EMPTY);
            state=new FloatingState();
        }
        if(model==null)return;
        matrices.push();
        try{
            matrices.translate(-86*.002197265625f,DexDsRenderer.CENTER+.170f,DexDsRenderer.LCD+.014f);
            matrices.scale(.002197265625f,-.002197265625f,.000055f);
            var turn=new Quaternionf().rotationY((float)Math.toRadians(back?205:25));
            var delta=MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
            // Cobblemon 1.7 packs (brightness, 0). Feed both sky and block channels
            // through its four-bit shift so this LCD never inherits a dark sky.
            int lcdBrightness=LightmapTextureManager.MAX_LIGHT_COORDINATE >>> 4;
            PokemonGuiUtilsKt.drawProfilePokemon(model,matrices,turn,PoseType.PROFILE,state,delta,61,
                    ProfileTransformType.PROFILE,false,1,1,1,1,0,0,lcdBrightness);
        }finally{matrices.pop();}
    }
}
