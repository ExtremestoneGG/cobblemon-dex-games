package io.github.extremestonegg.cobbleverse;

import com.cobblemon.mod.common.api.moves.Moves;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import java.text.Normalizer;
import java.util.*;
import static org.lwjgl.glfw.GLFW.*;

/** One navigation stack for the two LCD layouts. A revealed species is never registered by browsing. */
final class DexBrowser {
    static final String[] TYPE={"NORMAL","LUTA","VOADOR","VENENO","TERRA","PEDRA","INSETO","FANTASMA","ACO","FOGO","AGUA","PLANTA","ELETRICO","PSIQUICO","GELO","DRAGAO","SOMBRIO"};
    private static final String[] STAT={"HP","ATQ","DEF","VEL","A.ESP","D.ESP"};
    private static final int[] ORDER={0,1,2,4,5,3};
    static final int BACK=100,SCAN=101,DETAIL=102,MOVES=103,SHINY=104,FLIP=105,ALL=106,YES=107,
            PREV=108,NEXT=109,TEXT=110,LIST=200;
    private enum Page{LIST,DETAIL,MOVES,TEXT,MOVE_INFO}
    private Page page=Page.LIST,origin=Page.LIST;
    private final Lcd ui;
    private final EmeraldLink link;
    private final EmeraldSave.Tables data;
    private final String[] names;
    private final boolean ds,creative;
    private final int rows,step,top,footer,listWidth;
    private BitSet known;
    private int id,offset,movePage,moveIndex,phase=-1,spin;
    private boolean revealed,confirm,rear,rare;
    private long turn;
    private DexIcons icons;
    private java.util.concurrent.CompletableFuture<BattleArt.Frame> future;
    private BattleArt.Frame art;
    DexBrowser(Lcd ui,EmeraldLink link,boolean creative,int initial){
        this.ui=ui;this.link=link;this.creative=creative;
        data=link.catalog();ds=ui.ds;known=link.discoveries();
        names=new String[data.species.length];
        id=initial>0&&initial<names.length?initial:creative?1:Math.max(1,known.nextSetBit(1));
        top=ds?195:24;rows=ds?4:6;step=ds?34:18;footer=ds?354:135;listWidth=ds?246:115;
        offset=Math.clamp(id-rows/2,1,names.length-rows);
        if(initial>0&&unlocked(id))page=Page.DETAIL;
    }
    boolean live(){return CobbleverseClient.dexLink(data.profile)==link;}
    private boolean unlocked(int i){return creative||revealed||known.get(i);}
    private int angle(long t){return (int)Math.min(8,Math.max(0,(t-turn)/40))%8;}
    // Static Gen V portraits in the compact reader: integer-pixel idle cycle, no resampling.
    private int lift;
    private int lift(long now){
        if(!ds||data.profile.gen4()||art==null||!unlocked(id))return 0;
        return switch((int)(now/145%10)){case 2,5->1;case 3,4->2;default->0;};
    }
    boolean changed(DexIcons set){
        long t=System.nanoTime()/1_000_000;
        return known!=link.discoveries() || set!=icons ||
                (future!=null && art==null && future.isDone() && !future.isCancelled() && future.getNow(null)!=null) ||
                !confirm && (lift!=lift(t) || angle(t)!=spin || unlocked(id)&&phase!=(t/480)%2 && (ds||page!=Page.MOVES));
    }
    private int max(){return names.length-1;}
    private int slot(){return data.species[id];}
    private int pageSize(){return ds?DsMovePanel.SIZE:7;}
    private int pages(){return Math.max(1,(data.learnsets[slot()].length+pageSize()-1)/pageSize());}
    private void select(int n){
        n=Math.clamp(n,1,max());
        if(id==n)return;
        if(page==Page.MOVE_INFO)page=Page.MOVES;
        id=n;movePage=moveIndex=0;rear=rare=false;future=null;art=null;
        turn=System.nanoTime()/1_000_000;PortableSound.play("tick");
        offset=Math.clamp(offset,id-rows+1,id);
        if(!unlocked(id))page=Page.LIST;
    }
    void scroll(int delta){
        if(confirm)return;
        if(page==Page.MOVE_INFO){
            moveIndex=Math.clamp(moveIndex+delta,0,data.learnsets[slot()].length-1);
            movePage=moveIndex/pageSize();PortableSound.play("tick");
        }else if(page==Page.MOVES){movePage=Math.clamp(movePage+delta,0,pages()-1);PortableSound.play("tick");}
        else select(id+delta);
    }
    void dragRows(int delta){
        int next=Math.clamp(offset+delta,1,names.length-rows);
        select(id+next-offset);
        offset=next;
    }
    int rowHeight(){return step;}
    boolean listArea(int p){return !confirm && page==Page.LIST && p>=0 && (p&255)<listWidth &&
            p/256>=top && p/256<top+rows*step;}
    boolean scrollbar(int p){return listArea(p) && (p&255)>=listWidth-10;}
    void dragBar(int y){
        int dest=Math.round((float)(max()-1)*(y-top-5)/(rows*step-11))+1;
        select(dest);offset=Math.clamp(id-rows/2,1,names.length-rows);
    }
    boolean back(){
        if(confirm){confirm=false;return true;}
        if(page==Page.LIST)return false;
        if(page==Page.MOVE_INFO)page=Page.MOVES;
        else if(page==Page.MOVES)page=origin;
        else if(page==Page.TEXT)page=Page.DETAIL;
        else page=Page.LIST;
        return true;
    }
    int key(int key){
        if(confirm)return key==GLFW_KEY_ENTER||key==GLFW_KEY_KP_ENTER?YES:-1;
        switch(key){
            case GLFW_KEY_UP,GLFW_KEY_W->scroll(-1);
            case GLFW_KEY_DOWN->scroll(1);
            case GLFW_KEY_LEFT,GLFW_KEY_PAGE_UP->{if(page==Page.MOVE_INFO||page==Page.MOVES)scroll(-1);else select(id-rows);}
            case GLFW_KEY_RIGHT,GLFW_KEY_PAGE_DOWN->{if(page==Page.MOVE_INFO||page==Page.MOVES)scroll(1);else select(id+rows);}
            case GLFW_KEY_HOME->select(1);
            case GLFW_KEY_END->select(max());
            case GLFW_KEY_S->{return SCAN;}
            case GLFW_KEY_P->{return BACK;}
            case GLFW_KEY_F->{return FLIP;}
            case GLFW_KEY_V->{return ALL;}
            case GLFW_KEY_R->{return SHINY;}
            case GLFW_KEY_G->{return MOVES;}
            case GLFW_KEY_D->{return page==Page.DETAIL?TEXT:DETAIL;}
            case GLFW_KEY_ENTER,GLFW_KEY_KP_ENTER,GLFW_KEY_SPACE->{
                return switch(page){case LIST->DETAIL;case DETAIL->MOVES;case TEXT,MOVE_INFO->BACK;
                    case MOVES->ds&&data.learnsets[slot()].length>0?DsMovePanel.ROW:movePage+1<pages()?NEXT:BACK;};
            }
        }
        return -1;
    }
    void action(int key){
        if(confirm){
            if(key==YES){revealed=true;confirm=false;PortableSound.play("confirmation");}
            return;
        }
        if(key>=LIST){
            int picked=key-LIST;
            if(picked==id && unlocked(id))page=Page.DETAIL;else select(picked);
            return;
        }
        if(ds && page==Page.MOVES && key>=DsMovePanel.ROW && key<DsMovePanel.ROW+pageSize()){
            int index=movePage*pageSize()+key-DsMovePanel.ROW;
            if(index<data.learnsets[slot()].length){
                moveIndex=index;page=Page.MOVE_INFO;PortableSound.play("select");
            }
            return;
        }
        if(key==ALL){
            if(creative)return;
            if(revealed){revealed=false;page=Page.LIST;rear=rare=false;future=null;art=null;}
            else confirm=true;
        }else{
            if(!unlocked(id))return;
            switch(key){
                case DETAIL->page=Page.DETAIL;
                case TEXT->page=Page.TEXT;
                case MOVES->{if(page==Page.MOVE_INFO)page=Page.MOVES;else if(page!=Page.MOVES){origin=page==Page.TEXT?Page.DETAIL:page;page=Page.MOVES;movePage=0;}}
                case FLIP->{if(ds){rear=!rear;future=null;art=null;}}
                case SHINY->rare=!rare;
                case PREV->scroll(-1);
                case NEXT->scroll(1);
            }
        }
        PortableSound.play(key==SHINY||key==FLIP?"switch":"select");
    }
    static String clean(String s,int max){
        var v=Normalizer.normalize(s.toUpperCase(Locale.ROOT),Normalizer.Form.NFD)
                .replaceAll("[^A-Z0-9 ./+,:!?'()-]","").trim();
        return v.substring(0,Math.min(v.length(),max));
    }
    private static String number(int n){return (n<10?"00":n<100?"0":"")+n;}
    private String name(int n){
        if(!unlocked(n))return "----------";
        if(names[n]==null){
            var species=PokemonSpecies.getByPokedexNumber(n,"cobblemon");
            names[n]=species==null?"SEM MODELO":clean(species.getName(),12);
        }
        return names[n];
    }
    private String type(int n){
        if(!ds && n>=9)n--;
        return n>=0 && n<TYPE.length?TYPE[n]:"-";
    }
    private String types(){
        var pair=data.types[slot()];
        return type(pair[0])+(pair[0]==pair[1]?"":"/"+type(pair[1]));
    }
    private void ball(int x,int y){
        double a=spin*Math.PI/4;
        for(int j=-5;j<=5;j++)for(int i=-5;i<=5;i++){
            int d=i*i+j*j;
            if(d>27)continue;
            double height=i*Math.sin(a)+j*Math.cos(a);
            int color=d>19||d<=1?ui.card:d<6||Math.abs(height)<.9?ui.ink:height>0?ui.card:ds?0xf35c72:ui.shade;
            ui.fill(x+i,y+j,1,1,color);
        }
    }
    private void portrait(int x,int y){
        if(art!=null)ui.portrait(art,x,y-lift,phase,rare);
        else ui.sprite(icons,id,phase,x-16,y-16,1);
    }
    void paint(DexIcons set){
        icons=set;known=link.discoveries();
        long now=System.nanoTime()/1_000_000;
        lift=lift(now);spin=angle(now);phase=(int)(now/480%2);
        if(unlocked(id)&&set!=null){
            if(future==null)future=set.art.request(id,rear);
            if(future.isCancelled())future=null;
            art=future==null?null:future.getNow(null);
        }
        ui.fill(0,0,ui.width,ds?384:160,ui.paper);
        ui.fill(0,0,ui.width,21,ui.ink);
        ui.text("POKEDEX",7,7,ui.mint);
        ui.text(data.profile.title().toUpperCase(Locale.ROOT),64,7,ui.card);
        ui.text(number(id)+"/"+max(),ui.width-49,7,ui.mint);
        if(ds)topScreen();
        switch(page){
            case LIST->list();
            case DETAIL->details();
            case MOVES->{if(ds)DsMovePanel.list(ui,icons,data.learnsets[slot()],movePage,pages());else moves();}
            case MOVE_INFO->DsMovePanel.details(ui,icons,data.learnsets[slot()],moveIndex);
            case TEXT->description();
        }
        if(confirm)confirmation();
    }
    private void topScreen(){
        ui.tile(6,26,244,159,ui.card);
        if(!unlocked(id)){
            ui.center("AINDA SEM REGISTRO",128,86,ui.ink);
            ui.center("ESCANEIE ESTA ESPECIE",128,102,ui.muted);return;
        }
        ui.tile(11,36,102,102,ui.paper);portrait(62,87);
        ui.sprite(icons,id,phase,15,145,1);
        ui.text(rare?"SHINY":"NORMAL",52,151,ui.ink);
        ui.text(rear?"COSTAS":"FRENTE",52,165,ui.muted);
        ui.text(name(id),119,38,ui.ink,name(id).length()>10?1:2);
        ui.text(types(),119,60,ui.muted);
        for(int i=0;i<6;i++){
            int n=ORDER[i],y=76+i*17,val=data.base[slot()][n];
            ui.text(STAT[n],119,y,ui.ink);ui.text(""+val,241-6*Integer.toString(val).length(),y,ui.ink);
            ui.fill(119,y+9,122,3,ui.paper);
            ui.fill(119,y+9,Math.max(1,122*val/255),3,0x239e9c);
        }
    }
    private void list(){
        for(int r=0;r<rows;r++){
            int n=offset+r,y=top+r*step,w=listWidth-15,key=LIST+n;
            boolean on=n==id,hot=ui.hot(key);
            ui.target(key,5,y,w,step-1);
            ui.tile(5,y,w,step-2,on?ui.ink:hot?ui.mint:ui.card);
            if(hot){ui.fill(6,y+2,2,step-6,on?ui.mint:ui.ink);ui.fill(5+w-3,y+2,2,step-6,on?ui.mint:ui.ink);}
            int c=on?ui.card:ui.ink,ty=y+step/2-5;
            if(on)ball(15,ty+4);
            ui.text(number(n),ds?25:22,ty,c);
            if(ds && unlocked(n))ui.sprite(icons,n,on?phase:0,54,y,1);
            ui.text(name(n),ds?92:42,ty,c);
            if(ds&&unlocked(n))ui.text(link.caught(n)?"CAPTURADO":known.get(n)?"VISTO":"-",175,ty,on?ui.mint:ui.muted);
        }
        int h=step*rows-2,x=listWidth-8;
        ui.tile(x,top,6,h,ui.shade);
        ui.tile(x,top+(id-1)*(h-13)/(max()-1),6,13,ui.ink);
        if(!ds){
            ui.tile(118,24,116,83,ui.card);
            if(unlocked(id)){
                ui.center(name(id),176,29,ui.ink);
                portrait(154,72);ui.sprite(icons,id,phase,192,53,1);
                ui.target(DETAIL,118,24,116,83);
                if(ui.hot(DETAIL))ui.fill(121,104,110,2,ui.ink);
            }else ui.center("SEM REGISTRO",176,61,ui.muted);
            if(!creative)ui.button(ALL,118,110,116,20,revealed?"OCULTAR":"VER TUDO",false);
            else ui.center("CRIATIVO",176,116,ui.muted);
        }else{
            ui.text("ORDEM NACIONAL",8,339,ui.muted);
            if(!creative)ui.button(ALL,147,332,100,20,revealed?"OCULTAR":"VER TUDO",false);
            else ui.text("CRIATIVO",192,339,ui.muted);
        }
        int hBtn=ds?26:22;
        ui.button(BACK,5,footer,ds?65:60,hBtn,"VOLTAR",false);
        ui.button(unlocked(id)?DETAIL:-1,ds?75:70,footer,ds?88:84,hBtn,"DETALHES",true);
        ui.button(SCAN,ds?168:159,footer,ds?83:76,hBtn,"ESCANEAR",false);
    }
    private void details(){
        if(ds){
            ui.tile(7,199,242,68,ui.card);
            ui.text("FICHA DE "+name(id),16,208,ui.ink);
            ui.text("NACIONAL "+number(id),16,225,ui.muted);
            ui.text("GOLPES POR NIVEL  "+data.learnsets[slot()].length,16,242,ui.ink);
            ui.button(FLIP,7,274,118,31,rear?"VER FRENTE":"VER COSTAS",false);
            ui.button(SHINY,131,274,118,31,rare?"VER NORMAL":"VER SHINY",false);
            ui.button(TEXT,7,311,118,32,"DESCRICAO",true);
            ui.button(MOVES,131,311,118,32,"GOLPES",false);
            ui.button(BACK,7,350,242,27,"VOLTAR A LISTA",false);
        }else{
            ui.tile(6,26,228,102,ui.card);
            portrait(43,67);
            ui.text(name(id),80,32,ui.ink,name(id).length()>12?1:2);ui.text(types(),80,52,ui.muted);
            for(int i=0;i<6;i++){
                int n=ORDER[i],y=68+(i%3)*14,x=80+(i/3)*76;
                ui.text(STAT[n],x,y,ui.ink);ui.text(""+data.base[slot()][n],x+39,y,ui.ink);
            }
            ui.button(SHINY,12,102,61,22,rare?"NORMAL":"SHINY",false);
            ui.text("ATRIBUTOS BASE",80,113,ui.muted);
            ui.button(BACK,5,135,61,22,"VOLTAR",false);
            ui.button(TEXT,70,135,91,22,"DESCRICAO",true);
            ui.button(MOVES,165,135,70,22,"GOLPES",false);
        }
    }
    static String entry(DexIcons images,int id){
        String nativeText=images==null?null:images.entry(id);
        if(nativeText!=null)return nativeText;
        var species=PokemonSpecies.getByPokedexNumber(id,"cobblemon");
        if(species!=null)for(var key:species.getPokedex()){
            String desc=net.minecraft.text.Text.translatable(key).getString();
            if(!key.equals(desc)&&!desc.isBlank())return desc;
        }
        return "Descrição indisponível para esta espécie.";
    }
    private void description(){
        int y0=ds?197:24;
        ui.tile(5,y0,ui.width-10,footer-y0-4,ui.card);
        ui.text(name(id),11,y0+6,ui.ink);ui.text(ds?"COBBLEMON":"DESCRICAO",ui.width-71,y0+6,ui.muted);
        ui.fill(11,y0+18,ui.width-22,1,ui.shade);
        int y=y0+25;
        String line="";
        String desc=clean(entry(icons,id),500);
        for(var word:desc.split(" ")){
            if(line.length()+1+word.length()>(ds?38:36)){
                ui.text(line,11,y,ui.ink);line="";y+=11;
                if(y+7>footer-4)break;
            }
            line+=(line.isEmpty()?"":" ")+word;
        }
        ui.text(line,11,y,ui.ink);
        ui.button(BACK,5,footer,ui.width-10,ds?25:22,"VOLTAR A FICHA",false);
    }
    private void moves(){
        int y=ds?197:24;
        ui.tile(5,y,ui.width-10,footer-y-3,ui.card);
        ui.text("GOLPES  "+(movePage+1)+"/"+pages(),11,y+6,ui.muted);
        ui.text(name(id),ui.width-84,y+6,ui.ink);
        int a=movePage*pageSize(),shift=ds?10:9;
        int[] learn=data.learnsets[slot()];
        for(int i=a;i<Math.min(a+pageSize(),learn.length);i++){
            int code=learn[i],num=code&((1<<shift)-1),level=code>>>shift;
            var move=Moves.getByNumericalId(num);
            String label=move==null?"ID "+num:clean(move.getDisplayName().getString(),ds?26:24);
            int ty=y+21+(i-a)*(ds?16:12);
            ui.text("L"+level,11,ty,ui.muted);ui.text(label,43,ty,ui.ink);
            if(num<data.pp.length)ui.text(data.pp[num]+" PP",ui.width-40,ty,ui.muted);
        }
        ui.button(BACK,5,footer,69,22,"VOLTAR",false);
        ui.button(movePage>0?PREV:-1,78,footer,73,22,"ANTERIOR",false);
        ui.button(movePage+1<pages()?NEXT:-1,155,footer,ui.width-160,22,"PROXIMA",true);
    }
    private void confirmation(){
        ui.controls.clear();
        ui.tile(6,footer-105,ui.width-12,96,ui.ink);ui.tile(8,footer-103,ui.width-16,92,ui.card);
        ui.text("REVELAR A DEX INTEIRA?",20,footer-91,ui.ink);
        ui.text("SO PARA ESTA CONSULTA.",20,footer-74,ui.ink);
        ui.text("SEU SAVE NAO MUDA.",20,footer-62,ui.ink);
        ui.button(BACK,15,footer-47,ui.width/2-17,25,"CANCELAR",false);
        ui.button(YES,ui.width/2+2,footer-47,ui.width/2-17,25,"REVELAR",true);
    }
}
