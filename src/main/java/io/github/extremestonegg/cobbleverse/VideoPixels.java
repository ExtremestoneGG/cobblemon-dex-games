package io.github.extremestonegg.cobbleverse;

import static io.github.extremestonegg.cobbleverse.EngineSettings.*;

/** ABGR. Never sample a pixel from the other half of the DS hinge. */
final class VideoPixels {
    private static final int[] RGB565=new int[65536];
    static {
        for(int v=0;v<RGB565.length;v++)
            RGB565[v]=0xff000000|((v&31)*255/31<<16)|(((v>>>5)&63)*255/63<<8)|((v>>>11)*255/31);
    }
    static void decode(short[] ds,int[] abgr){
        for(int i=0;i<ds.length;i++)abgr[i]=RGB565[ds[i]&65535];
    }
    static void decode(byte[] gba,int[] abgr){
        for(int i=0,k=0;i<abgr.length;i++,k+=3)
            abgr[i]=0xff000000|((gba[k+2]&255)<<16)|((gba[k+1]&255)<<8)|(gba[k]&255);
    }
    // Blend ABGR channels separately, keeping alpha opaque and preventing channel carries.
    static int blend(int a,int b,int weight){
        if(weight>=256 || a==b)return b;
        if(weight<=0)return a;
        int m=0x00ff00ff;
        int rb=(((a&m)*(256-weight)+(b&m)*weight)>>>8)&m;
        int g=((((a>>>8)&255)*(256-weight)+((b>>>8)&255)*weight)&0xff00);
        return 0xff000000|rb|g;
    }
    static int average(int a,int b){
        return (a&b)+(((a^b)&0xfefefefe)>>>1);
    }
    static int filter(int a,int b,int c,int d,int center,Filter filter,int y){
        return switch(filter){
            case PIXEL -> center;
            case SOFT -> average(center,average(average(a,b),average(c,d)));
            case GRAY -> {
                int l=((center&255)*77+((center>>>8)&255)*150+((center>>>16)&255)*29)>>>8;
                yield 0xff000000|l*0x010101;
            }
            case WARM -> (center&0xff0000ff)|((((center>>>8)&255)*245>>>8)<<8)|((((center>>>16)&255)*218>>>8)<<16);
            case LCD -> (y&1)==0?center:average(center,average(center,0xff000000));
        };
    }
    static void convert(int[] src,int[] dst,int w,int h,int rows,Profile profile){
        int scale=rows==160?profile.scale():100;
        var filter=profile.filter();
        for(int y=0;y<h;y++){
            int above=y%rows==0?0:-w,below=y%rows==rows-1?0:w;
            for(int x=0,i=y*w;x<w;x++,i++){
                int center=src[i],a=src[i+above],b=x==0?center:src[i-1],
                        c=x==w-1?center:src[i+1],d=src[i+below];
                int e=filter(a,b,c,d,center,filter,y);
                if(scale==100){dst[i]=e;continue;}
                int at=4*y*w+2*x;
                // Scale2x preserves hard edges. The output is presentation only.
                boolean edge=a!=d && b!=c && filter==Filter.PIXEL;
                dst[at]=edge && a==b?a:e;
                dst[at+1]=edge && a==c?a:e;
                dst[at+2*w]=edge && d==b?d:e;
                dst[at+2*w+1]=edge && d==c?d:e;
            }
        }
    }
}
