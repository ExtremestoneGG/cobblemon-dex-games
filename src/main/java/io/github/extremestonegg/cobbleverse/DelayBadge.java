package io.github.extremestonegg.cobbleverse;

import java.util.Arrays;

/** Presentation-only status on the lower LCD. The worker owns the original frame. */
final class DelayBadge {
    private static final String TEXT="PROCESSANDO";
    static void paint(short[] frame,short[] out,boolean wide,int scale,int phase){
        System.arraycopy(frame,0,out,0,frame.length);
        int width=(wide?400:256)*scale;
        int left=width/2-52*scale,top=frame.length/width-23*scale;
        for(int y=0;y<17;y++){
            int inset=y==0||y==16?3:y==1||y==15?1:0;
            for(int dy=0;dy<scale;dy++){
                int base=(top+y*scale+dy)*width+left;
                Arrays.fill(out,base+inset*scale,base+(104-inset)*scale,(short)0x1128);
            }
        }
        for(int k=0;k<TEXT.length();k++){
            long glyph=DexboyLcd.glyph(TEXT.charAt(k));
            for(int i=0;i<5;i++)for(int j=0;j<7;j++){
                if((glyph&(1L<<(8*(4-i)+j)))!=0)
                    square(out,width,left+(7+6*k+i)*scale,top+(5+j)*scale,scale,(short)0xffff);
            }
        }
        for(int i=0;i<4;i++)square(out,width,left+(77+i*6)*scale,top+(i==phase?5:8)*scale,
                3*scale,(short)(i==phase?0x67fa:0x7494));
    }
    private static void square(short[] out,int width,int x,int y,int size,short value){
        for(int i=0;i<size;i++){
            int base=(y+i)*width+x;
            Arrays.fill(out,base,base+size,value);
        }
    }
}
