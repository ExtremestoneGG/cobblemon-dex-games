package io.github.extremestonegg.cobbleverse;

import java.util.Locale;

/** Lower DS carousel, measured in native LCD pixels. */
final class DsShelf {
    private DsShelf(){}
    static final int FIRST_DOT=20;
    private static final int LEFT=46,TOP=206,SIDE=48,TEXT=110,RIGHT=211;
    // 7 x 9 headings. The clock and labels keep their 5 x 7 font.
    private static final String LETTERS="ABCDEGHIKLMNOPRSTUVW2 ";
    private static final int[][] FONT={
        {28,54,99,99,127,99,99,99,99},
        {126,99,99,99,126,99,99,99,126},
        {62,99,96,96,96,96,96,99,62},
        {124,102,99,99,99,99,99,102,124},
        {127,96,96,96,126,96,96,96,127},
        {62,99,96,96,111,99,99,99,62},
        {99,99,99,99,127,99,99,99,99},
        {62,8,8,8,8,8,8,8,62},
        {99,102,108,120,112,120,108,102,99},
        {96,96,96,96,96,96,96,96,127},
        {99,119,127,107,107,99,99,99,99},
        {99,99,115,115,107,103,103,99,99},
        {62,99,99,99,99,99,99,99,62},
        {126,99,99,99,126,96,96,96,96},
        {126,99,99,99,126,120,108,102,99},
        {62,99,96,96,62,3,3,99,62},
        {127,8,8,8,8,8,8,8,8},
        {99,99,99,99,99,99,99,99,62},
        {99,99,99,99,99,54,54,28,8},
        {99,99,99,99,107,107,127,119,99},
        {62,99,3,6,12,24,48,96,127},
        new int[9]
    };
    static String title(GameProfile game){
        return game.title().toUpperCase(Locale.ROOT).replace("2"," 2");
    }
    static boolean fits(String s){
        return TEXT+9*s.length()-2<=RIGHT && s.chars().allMatch(c->LETTERS.indexOf(c)>=0);
    }
    private static void heading(Lcd ui,String s){
        if(!fits(s)){ui.text(s.substring(0,Math.min(s.length(),16)),TEXT,215,ui.ink);return;}
        for(int i=0;i<s.length();i++){
            int[] glyph=FONT[LETTERS.indexOf(s.charAt(i))];
            for(int y=0;y<9;y++)for(int x=0;x<7;x++)
                if((glyph[y]&(64>>x))!=0)ui.fill(TEXT+9*i+x,214+y,1,1,ui.ink);
        }
    }

    // Fit only opaque bounds. Preserve aspect ratio and palette. Cache per menu.
    record Art(int width,int height,int[] pixels){
        static Art fit(DexIcons icons,int id){
            int l=32,t=32,r=-1,b=-1;
            for(int y=0;y<32;y++)for(int x=0;x<32;x++)if(icons.pixel(id,0,x,y)>=0){
                l=Math.min(l,x);t=Math.min(t,y);r=Math.max(r,x);b=Math.max(b,y);
            }
            if(r<0)return null;
            int w=r-l+1,h=b-t+1,span=Math.max(w,h);
            int width=(w*SIDE+span/2)/span,height=(h*SIDE+span/2)/span;
            int[] pixels=new int[width*height];
            for(int y=0;y<height;y++)for(int x=0;x<width;x++)
                pixels[y*width+x]=icons.pixel(id,0,l+(2*x+1)*w/(width*2),t+(2*y+1)*h/(height*2));
            return new Art(width,height,pixels);
        }
        void draw(Lcd ui){
            int left=LEFT+(SIDE-width)/2,top=TOP+(SIDE-height)/2;
            for(int y=0;y<height;y++)for(int x=0;x<width;){
                int c=pixels[width*y+x],end=x+1;
                while(end<width && pixels[width*y+end]==c)end++;
                if(c>=0)ui.fill(left+x,top+y,end-x,1,c);
                x=end;
            }
        }
    }

    static void card(Lcd ui,GameProfile g,Art art,String state,int selected){
        ui.tile(35,198,186,67,0x7394b3);
        ui.tile(35,196,186,67,0x99b7ce);
        ui.tile(36,197,184,65,0xf9fcff);
        // A 58px well with a 5px safe margin. The label starts 11px after it.
        ui.tile(41,201,58,58,0x89abc9);
        ui.tile(42,202,56,56,0xd8e9f8);
        for(int i=0;i<54;i+=6)ui.fill(43,203+i,54,1,0xe1effb);
        ui.fill(44,203,52,1,0xf1f8ff);
        ui.fill(44,256,52,1,0xc2d9ed);
        if(art!=null)art.draw(ui);
        else{
            ui.tile(56,214,28,32,ui.muted);ui.tile(58,216,24,27,ui.card);
            ui.tile(61,218,18,12,ui.shade);
            for(int i=0;i<4;i++)ui.fill(62+5*i,236,2,6,ui.muted);
        }
        heading(ui,title(g));
        ui.fill(TEXT,229,RIGHT-TEXT,1,0xc6d9e9);
        ui.text(state,TEXT,237,ui.muted);
        int count=GameProfile.DS.size();
        for(int i=0;i<count;i++){
            int x=128+(2*i-count+1)*7,key=FIRST_DOT+i;
            ui.target(key,x-7,266,14,14);
            int c=ui.hot(key)?0x397ac6:i==selected?ui.ink:ui.shade;
            for(int dy=-3;dy<=3;dy++){
                int half=Math.abs(dy)==3?1:Math.abs(dy)==2?2:3;
                ui.fill(x-half,273+dy,2*half+1,1,c);
            }
            if(ui.hot(key))ui.fill(x-1,272,3,3,ui.card);
        }
    }
}
