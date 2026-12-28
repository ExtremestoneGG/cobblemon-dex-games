package io.github.extremestonegg.cobbleverse;

import com.cobblemon.mod.common.api.moves.MoveTemplate;
import com.cobblemon.mod.common.api.moves.Moves;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Native level-up and party data. Battle values refer to the installed Cobblemon ruleset. */
final class CtrMovePanel {
    private static final List<String> TYPES=List.of("normal","fighting","flying","poison","ground","rock","bug",
            "ghost","steel","fire","water","grass","electric","psychic","ice","dragon","dark","fairy");
    private static final List<String> CLASS=List.of("physical","special","status");
    private static final String[] CATEGORY={"FISICO","ESPECIAL","STATUS"};
    private static final int[] FAIRY={16,16,56,124,511,124,56,16,16};
    private static final int ROW=130,PREV=140,NEXT=141;
    private record Line(String name,int level,MoveTemplate data,int type,int category){}
    private final List<Line> lines=new ArrayList<>();
    private int first,selected=-1;

    CtrMovePanel(CtrNotebook.Learn[] learn,String[] active){
        if(active!=null)for(String name:active){
            String key=key(name);
            if(!key.isEmpty()&&!key.equals("none")&&!key.equals("empty"))add(name,-1);
        }
        for(var move:learn)add(move.move(),move.level());
    }
    private static String key(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");}
    private void add(String name,int level){
        MoveTemplate m=Moves.getByName(key(name));
        String title=m==null?name:m.getDisplayName().getString();
        if(title.isBlank()||title.startsWith("cobblemon."))title=name;
        int type=m==null?-1:TYPES.indexOf(m.getElementalType().getName().toLowerCase(Locale.ROOT));
        int cat=m==null?-1:CLASS.indexOf(m.getDamageCategory().getName().toLowerCase(Locale.ROOT));
        lines.add(new Line(DexBrowser.clean(title,28),level,m,type,cat));
    }
    void move(int step){
        if(selected>=0){
            selected=Math.clamp(selected+step,0,lines.size()-1);
            first=Math.clamp(first,Math.max(0,selected-5),selected);
        }else first=Math.clamp(first+step,0,Math.max(0,lines.size()-6));
    }
    boolean back(){
        if(selected<0)return false;
        selected=-1;
        return true;
    }
    void press(int key){
        if(selected<0&&key>=ROW&&key<ROW+6&&first+key-ROW<lines.size())selected=first+key-ROW;
        else if(selected>=0&&(key==PREV||key==NEXT))move(key==PREV?-1:1);
    }
    private static void typeIcon(Lcd ui,int type,int x,int y){
        if(type==17){
            ui.tile(x,y,17,17,0xcd5796);
            for(int j=0;j<9;j++)for(int i=0;i<9;i++)
                if((FAIRY[j]&(256>>i))!=0)ui.fill(x+4+i,y+4+j,1,1,ui.card);
        }else if(type>=0)DsMovePanel.symbol(ui,type,x,y);
    }
    void list(Lcd ui){
        if(lines.isEmpty()){ui.center("SEM GOLPES POR NIVEL",128,278,ui.muted);return;}
        for(int i=0;i<6&&first+i<lines.size();i++){
            var line=lines.get(first+i);
            int key=ROW+i,y=221+i*21;
            ui.target(key,5,y,240,20);
            ui.tile(5,y,240,20,ui.hot(key)?ui.mint:ui.card);
            String tag=line.level<0?"EM USO":line.level==0?"EVOL.":"NV "+line.level;
            ui.text(tag,10,y+7,line.level<0?0x007967:ui.muted);
            ui.fill(50,y+4,1,12,ui.shade);
            ui.text(line.name.length()>21?line.name.substring(0,20)+".":line.name,56,y+7,ui.ink);
            typeIcon(ui,line.type,185,y+1);
            if(line.category>=0)DsMovePanel.symbol(ui,18+line.category,206,y+1);
            for(int k=-4;k<=4;k++)ui.fill(237-Math.abs(k),y+10+k,2,1,ui.hot(key)?ui.ink:ui.muted);
        }
        if(lines.size()>6){
            int h=Math.max(9,125*6/lines.size());
            ui.fill(249,221,3,125,0xc0d1de);
            ui.fill(249,221+(125-h)*first/(lines.size()-6),3,h,0x007967);
        }
    }
    private static void stat(Lcd ui,int x,String key,String value){
        ui.tile(x,247,78,30,ui.card);
        ui.center(key,x+39,252,ui.muted);
        ui.center(value,x+39,265,ui.ink);
    }
    boolean details(Lcd ui){
        if(selected<0)return false;
        var line=lines.get(selected);
        var m=line.data;
        ui.tile(6,197,244,46,ui.card);
        ui.text(line.name,12,203,ui.ink);
        String tag=line.level<0?"EQUIPADO":line.level==0?"EVOLUCAO":"NV "+line.level;
        ui.text(tag,243-6*tag.length(),203,0x007967);
        if(line.type>=0){
            typeIcon(ui,line.type,12,219);
            ui.text(line.type==17?"FADA":DexBrowser.TYPE[line.type],36,224,ui.ink);
        }
        if(line.category>=0){
            DsMovePanel.symbol(ui,18+line.category,130,219);
            ui.text(CATEGORY[line.category],154,224,ui.ink);
        }
        stat(ui,6,"POTENCIA",m==null||m.getPower()<=0?"-":m.getPower()==1?"VARIAVEL":""+Math.round(m.getPower()));
        stat(ui,89,"PRECISAO",m==null||m.getAccuracy()<=0?"-":Math.round(m.getAccuracy())+"%");
        stat(ui,172,"PP",m==null?"-":""+m.getPp());
        ui.tile(6,281,244,68,ui.card);
        ui.text(m==null?"SEM CORRESPONDENCIA":"DADOS E EFEITO / COBBLEMON",13,287,ui.muted);
        String text=m==null?"":m.getDescription().getString();
        if(text.isBlank()||text.startsWith("cobblemon."))text="SEM DESCRICAO DISPONIVEL.";
        String rest=DexBrowser.clean(text.replace("%"," POR CENTO").replace('\n',' '),500);
        for(int i=0;i<4&&!rest.isEmpty();i++){
            int end=rest.length()<=38?rest.length():rest.lastIndexOf(' ',38);
            if(end<=0)end=38;
            ui.text(i==3&&rest.length()>38?rest.substring(0,35)+"...":rest.substring(0,end),13,301+i*11,ui.ink);
            rest=rest.substring(end).stripLeading();
        }
        ui.button(100,6,354,78,26,"VOLTAR",false);
        ui.button(selected>0?PREV:-1,89,354,78,26,"ANTERIOR",false);
        ui.button(selected+1<lines.size()?NEXT:-1,172,354,78,26,"PROXIMO",true);
        return true;
    }
}
