package io.github.extremestonegg.cobbleverse;

import com.cobblemon.mod.common.api.moves.Moves;

/** Lower touch screen. All coordinates and icon masks are native LCD pixels. */
final class DsMovePanel {
    static final int ROW=120, SIZE=5;
    private static final int[] COLOR={0x687588,0xb34734,0x526fc1,0x973992,0x966021,0x837439,
            0x628222,0x665499,0x526d7c,0xcb431c,0x2269c4,0x308541,0xeeb934,0xc73970,0x278294,0x5542b9,0x453e56,0x647389};
    private static final String[] CLASS={"FISICO","ESPECIAL","STATUS"};
    // A 9 x 9 silhouette for each type followed by impact, pulse and stat change.
    private static final int[][] SYMBOL={
            {56,124,198,131,131,131,198,124,56},
            {40,124,254,170,254,247,131,126,60},
            {1,15,62,124,255,252,240,224,128},
            {56,124,254,170,254,124,84,0,0},
            {16,56,108,68,238,387,0,511,0},
            {14,63,115,211,403,395,390,252,0},
            {130,68,56,124,214,470,214,124,56},
            {56,124,254,170,254,254,254,214,130},
            {56,124,254,455,455,455,254,124,56},
            {16,24,56,122,254,254,214,198,108},
            {16,16,56,56,124,254,222,110,60},
            {3,31,63,123,246,236,216,96,128},
            {12,24,48,96,254,12,24,48,32},
            {124,198,259,313,365,305,158,192,120},
            {16,146,84,56,511,56,84,146,16},
            {66,99,63,126,238,62,12,56,112},
            {56,112,224,224,224,240,246,126,60},
            {56,68,68,12,24,16,0,16,16},
            {16,146,124,254,511,254,124,146,16},
            {56,198,257,313,297,313,257,198,56},
            {16,56,124,16,16,16,124,56,16}
    };
    static void symbol(Lcd ui,int icon,int x,int y){
        int color=icon<18?COLOR[icon]:icon==18?0xb74327:icon==19?0x3e64b2:0x64667b;
        ui.tile(x,y,17,17,color);
        for(int j=0;j<9;j++)for(int i=0;i<9;i++)
            if((SYMBOL[icon][j]&(256>>i))!=0)ui.fill(x+4+i,y+4+j,1,1,icon==12?ui.ink:ui.card);
    }
    private static String title(int n){
        var m=Moves.getByNumericalId(n);
        return m==null?"ID "+n:DexBrowser.clean(m.getDisplayName().getString(),24);
    }
    private static DsMove lookup(DexIcons art,int num){
        return art!=null&&art.moves!=null&&num<art.moves.length?art.moves[num]:null;
    }
    static void list(Lcd ui,DexIcons art,int[] learn,int page,int pages){
        ui.text("NV",15,201,ui.muted);ui.text("GOLPE",47,201,ui.ink);
        ui.text("TIPO",164,201,ui.muted);ui.text("CAT",194,201,ui.muted);
        ui.text((page+1)+"/"+pages,222,201,ui.ink);
        for(int i=0;i<SIZE&&page*SIZE+i<learn.length;i++){
            int code=learn[page*SIZE+i],id=code&1023,y=214+27*i,key=ROW+i;
            var move=lookup(art,id);
            ui.target(key,6,y,244,25);
            ui.tile(6,y,244,25,ui.hot(key)?ui.mint:ui.card);
            ui.center(""+(code>>>10),21,y+9,ui.muted);
            ui.fill(36,y+5,1,15,ui.shade);
            String label=title(id);
            ui.text(label.length()>19?label.substring(0,18)+".":label,44,y+9,ui.ink);
            if(move!=null){
                symbol(ui,move.type(),167,y+4);
                symbol(ui,18+move.category(),194,y+4);
            }
            for(int k=-4;k<=4;k++)ui.fill(236-Math.abs(k),y+12+k,2,1,ui.hot(key)?ui.ink:ui.muted);
        }
        if(learn.length==0)ui.center("SEM GOLPES POR NIVEL",128,280,ui.muted);
        ui.button(DexBrowser.BACK,6,354,78,26,"VOLTAR",false);
        ui.button(page>0?DexBrowser.PREV:-1,89,354,78,26,"ANTERIOR",false);
        ui.button(page+1<pages?DexBrowser.NEXT:-1,172,354,78,26,"PROXIMA",true);
    }
    private static void stat(Lcd ui,int x,String key,String value){
        ui.tile(x,248,78,32,ui.card);
        ui.center(key,x+39,253,ui.muted);
        ui.center(value,x+39,266,ui.ink);
    }
    static void details(Lcd ui,DexIcons art,int[] learn,int index){
        int code=learn[index],id=code&1023;
        var m=lookup(art,id);
        ui.tile(6,197,244,45,ui.card);
        ui.text(title(id),13,203,ui.ink);
        ui.text("NV "+(code>>>10),206,203,ui.muted);
        if(m!=null){
            symbol(ui,m.type(),13,219);
            ui.text(m.type()==17?"???":DexBrowser.TYPE[m.type()],36,224,ui.ink);
            symbol(ui,18+m.category(),131,219);ui.text(CLASS[m.category()],154,224,ui.ink);
            stat(ui,6,"POTENCIA",m.power()==0?"-":m.power()==1?"VARIAVEL":""+m.power());
            stat(ui,89,"PRECISAO",m.accuracy()==0?"-":m.accuracy()+"%");
            stat(ui,172,"PP",""+m.pp());
        }else ui.text("DADOS DA EDICAO INDISPONIVEIS",13,224,ui.muted);
        String body=m==null?null:m.note();
        boolean local=body!=null;
        if(!local){
            var template=Moves.getByNumericalId(id);
            body=template==null?"":template.getDescription().getString();
            if(body.isBlank()||body.startsWith("cobblemon."))body="SEM DESCRICAO DISPONIVEL.";
            body=DexBrowser.clean(body.replace("%"," POR CENTO"),500);
        }
        ui.tile(6,285,244,64,ui.card);
        ui.text(local?"EFEITO":"EFEITO / COBBLEMON",13,290,ui.muted);
        int y=303;
        for(String rest=body;!rest.isEmpty();y+=11){
            int end=rest.length()<=38?rest.length():rest.lastIndexOf(' ',38);
            if(end<=0)end=38;
            if(y==336&&end<rest.length()){ui.text(rest.substring(0,35)+"...",13,y,ui.ink);break;}
            ui.text(rest.substring(0,end),13,y,ui.ink);
            rest=rest.substring(end).stripLeading();
        }
        ui.button(DexBrowser.BACK,6,354,104,26,"VOLTAR A LISTA",false);
        ui.button(index>0?DexBrowser.PREV:-1,115,354,65,26,"ANTERIOR",false);
        ui.button(index+1<learn.length?DexBrowser.NEXT:-1,185,354,65,26,"PROXIMO",true);
    }
}
