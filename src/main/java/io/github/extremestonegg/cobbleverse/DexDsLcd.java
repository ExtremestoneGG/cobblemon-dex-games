package io.github.extremestonegg.cobbleverse;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import java.time.LocalDateTime;

/** Both LCDs share a texture with a separate viewport for each aspect ratio, refreshed only on a UI change. */
final class DexDsLcd {
    static final Identifier ID=Identifier.of("cobblegames","dex_ds/panels");
    private static NativeImageBackedTexture texture;
    static boolean wide;
    private static final int PAPER=0xf3f7fa,LINE=0xdbe5ed,BLUE=0x42719c,TEAL=0x22b9ae,
            WHITE=0xffffff,RED=0xe84463,INK=0x1b2d49,DARK=0x1b1834,LILAC=0xc2bfff;
    private static final String[] MONTHS={"JAN","FEB","MAR","APR","MAY","JUN","JUL","AUG","SEP","OCT","NOV","DEC"};
    static void clear(){
        if(texture!=null)MinecraftClient.getInstance().getTextureManager().destroyTexture(ID);
        texture=null;
    }
    static void rect(int x,int y,int w,int h,int rgb){
        texture.getImage().fillRect(x+(wide?32:0),y,w,h,0xff000000 | (rgb&255)<<16 | (rgb&0xff00) | rgb>>>16);
    }
    private static void tile(int x,int y,int w,int h,int color){
        rect(x+2,y,w-4,h,color);rect(x,y+2,w,h-4,color);rect(x+1,y+1,w-2,h-2,color);
    }
    private static void label(String s,int x,int y,int color){label(s,x,y,color,1);}
    static void label(String s,int x,int y,int color,int scale){
        for(int i=0;i<s.length();i++,x+=6*scale){
            long glyph=s.charAt(i)=='%'?0x2313086462L:DexboyLcd.glyph(s.charAt(i));
            for(int j=0;j<5;j++){
                int column=(int)(glyph>>>(8*(4-j)))&127;
                for(int r=0;r<7;r++)if((column&(1<<r))!=0)rect(x+j*scale,y+r*scale,scale,scale,color);
            }
        }
    }
    private static String pad(int n){return n<10?"0"+n:""+n;}
    private static void hand(int steps,double f,int thickness,int color){
        for(int i=0;i<=steps;i++)rect(63+(int)Math.round(i*Math.sin(f*2*Math.PI)),
                85-(int)Math.round(i*Math.cos(f*2*Math.PI)),thickness,thickness,color);
    }
    private static void calendar(LocalDateTime time){
        int m=time.getMinute(),h=time.getHour();
        tile(9,33,111,115,BLUE);tile(10,34,109,113,WHITE);
        for(int i=0;i<60;i++){
            int x=63+(int)Math.round(47*Math.sin(i*Math.PI/30));
            int y=85-(int)Math.round(47*Math.cos(i*Math.PI/30));
            int r=i%5==0?3:1;
            rect(x,y,r,r,i%5==0?INK:0xb5c5d6);
        }
        label("12",59,47,BLUE);label("6",62,118,BLUE);label("9",26,82,BLUE);label("3",98,82,BLUE);
        hand(26,(h+m/60.0)/12,3,INK);hand(39,m/60.0,2,INK);
        hand(40,time.getSecond()/60.0,1,RED);tile(61,83,7,7,RED);
        label(pad(h)+":"+pad(m),50,137,INK);
        tile(127,33,120,115,BLUE);tile(128,34,118,113,WHITE);
        rect(128,34,118,17,0xc8d9ed);
        label(MONTHS[time.getMonthValue()-1]+" "+time.getYear(),165,39,INK);
        for(int i=0;i<7;i++){
            int x=131+16*i;
            rect(x,54,15,11,i==0?RED:i==6?BLUE:0x6986a4);
            label("SMTWTFS".substring(i,i+1),x+5,56,WHITE);
        }
        int first=time.withDayOfMonth(1).getDayOfWeek().getValue()%7;
        for(int day=1;day<=time.toLocalDate().lengthOfMonth();day++){
            int index=first+day-1,x=131+16*(index%7),y=67+13*(index/7);
            boolean today=time.getDayOfMonth()==day;
            rect(x,y,15,12,today?RED:PAPER);
            label(""+day,x+(day<10?5:2),y+2,today?WHITE:index%7==0?RED:INK);
        }
    }
    static void banner(int team,LocalDateTime time){
        for(int y=0;y<384;y++)rect(0,y,256,1,y%4==0?0xe7eff4:PAPER);
        for(int x=0;x<256;x+=16)rect(x,0,1,192,LINE);
        for(int y=0;y<192;y+=16)rect(0,y,256,1,LINE);
        rect(0,0,256,22,INK);
        rect(0,22,256,2,TEAL);
        for(int y:new int[]{4,12}){tile(8,y,12,6,WHITE);rect(10,y+1,8,4,TEAL);}
        label("DEXDS",27,7,WHITE);
        label("LOCAL",137,7,0x9be4e0);
        label(pad(time.getHour())+":"+pad(time.getMinute()),186,7,WHITE);
        rect(226,6,19,10,WHITE);rect(245,9,2,4,WHITE);rect(227,7,17,8,INK);
        for(int i=0;i<3;i++)rect(229+i*5,8,4,6,0x7ee6bc);
        calendar(time);
        tile(9,157,238,26,INK);label("COBBLEMON",18,167,WHITE);
        label("PARTY "+team+"/6",93,167,0xa3efdf);
        for(int i=0;i<6;i++){
            int x=165+i*13;
            tile(x,165,10,10,i<team?WHITE:0x455774);
            rect(x,169,10,2,INK);
            if(i<team){rect(x+1,166,8,3,RED);rect(x+4,169,2,2,WHITE);}
        }
    }
    static void begin(){
        var screen=MinecraftClient.getInstance().currentScreen;
        boolean ctr=CtrScanner.active!=null||screen instanceof CtrMenu||screen instanceof ConsoleTransition t&&t.ctr;
        if(texture!=null && wide==ctr)return;
        if(texture!=null)clear();
        wide=ctr;
        texture=new NativeImageBackedTexture(wide?320:256,384,false);
        MinecraftClient.getInstance().getTextureManager().registerTexture(ID,texture);
        texture.setFilter(false,false);
    }
    static void transparent(){texture.getImage().fillRect(0,0,wide?320:256,384,0);}
    static void commit(){texture.upload();}
}
