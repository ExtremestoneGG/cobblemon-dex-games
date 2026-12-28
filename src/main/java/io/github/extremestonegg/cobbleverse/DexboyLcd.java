package io.github.extremestonegg.cobbleverse;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/** 240 by 160 LCD. Updated only when a visible menu value changes. */
final class DexboyLcd {
    private DexboyLcd(){}
    static final Identifier ID=Identifier.of("cobblegames","dexboy/lcd");
    static final int INK=0x103b46, SHADE=0x50aa94, GREEN=0x88dfc1, PALE=0xaaf2d3;
    private static NativeImageBackedTexture texture;
    private static final String LETTERS="ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-./:+,!?'()";
    // Five vertical columns per glyph, low bit at the top.
    private static final long[] FONT={
        0x7e1111117eL,0x7f49494936L,0x3e41414122L,0x7f4141221cL,0x7f49494941L,
        0x7f09090901L,0x3e41495172L,0x7f0808087fL,0x00417f4100L,0x2040413f01L,
        0x7f08142241L,0x7f40404040L,0x7f020c027fL,0x7f0408107fL,0x3e4141413eL,
        0x7f09090906L,0x3e4151215eL,0x7f09192946L,0x2649494932L,0x01017f0101L,
        0x3f4040403fL,0x1f2040201fL,0x7f2018207fL,0x6314081463L,0x0304780403L,0x6151494543L,
        0x3e5149453eL,0x00427f4000L,0x6251494946L,0x2241494936L,0x1814127f10L,
        0x2745454539L,0x3e49494932L,0x0161190503L,0x3649494936L,0x264949493eL,
        0x0808080808L,0x0060600000L,0x6010080403L,0x0036360000L,0x08083e0808L,0x0050300000L,0x00005f0000L,0x0201510906L,0x0000030000L,0x001c224100L,0x0041221c00L
    };
    static long glyph(char ch){
        int n=LETTERS.indexOf(ch);
        return n<0?0:FONT[n];
    }
    static void fill(int x,int y,int w,int h,int color){
        int abgr=0xff000000 | (color&255)<<16 | (color&0xff00) | color>>>16;
        texture.getImage().fillRect(x,y,w,h,abgr);
    }
    static void tile(int x,int y,int w,int h,int color){
        fill(x+1,y,w-2,h,color);fill(x,y+1,w,h-2,color);
    }
    static void type(String text,int x,int y,int c){type(text,x,y,c,1);}
    static void type(String text,int x,int y,int c,int scale){
        for(int k=0;k<text.length();k++,x+=6*scale){
            int g=LETTERS.indexOf(text.charAt(k));
            if(g<0)continue;
            for(int col=0;col<5;col++){
                int bits=(int)(FONT[g]>>>(32-8*col));
                for(int row=0;row<7;row++)if((bits&(1<<row))!=0)
                    fill(x+col*scale,y+row*scale,scale,scale,c);
            }
        }
    }
    static void arrow(int x,int y,boolean right,int color){
        for(int i=0;i<5;i++)fill(x+(right?i:-i),y+i,1,9-i*2,color);
    }
    static void begin(){
        if(texture==null){
            texture=new NativeImageBackedTexture(240,160,false);
            MinecraftClient.getInstance().getTextureManager().registerTexture(ID,texture);
            texture.setFilter(false,false);
        }
        fill(0,0,240,160,GREEN);
        fill(0,0,240,2,SHADE); fill(0,158,240,2,PALE);
    }
    static void transparent(){texture.getImage().fillRect(0,0,240,160,0);}
    static void commit(){texture.upload();}
    static void clear(){
        if(texture==null)return;
        MinecraftClient.getInstance().getTextureManager().destroyTexture(ID);texture=null;
    }
}
