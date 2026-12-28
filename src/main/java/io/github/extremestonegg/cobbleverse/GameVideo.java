package io.github.extremestonegg.cobbleverse;

import io.github.extremestonegg.cobbleverse.mixin.ImageAccess;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import org.lwjgl.system.MemoryUtil;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/** Reuse the buffers for each display until the profile changes. */
final class GameVideo {
    private final EngineSettings.Pacer pace=new EngineSettings.Pacer();
    private int[] source,output,prior,blended;
    private EngineSettings.Profile active;
    private NativeImageBackedTexture texture;
    private int w,h,tw,th,rows;
    private long start,duration,lastDraw;
    private boolean transitioning;

    void close(Identifier id){
        if(texture!=null)MinecraftClient.getInstance().getTextureManager().destroyTexture(id);
        texture=null;source=output=prior=blended=null;active=null;transitioning=false;start=0;
    }
    NativeImageBackedTexture upload(Identifier id,byte[] gba,short[] ds,EngineSettings.Profile p,int factor){
        boolean handheld=gba!=null;
        boolean ctr=ds!=null&&ds.length==CtrCore.PIXELS*factor*factor;
        int width=handheld?240:(ctr?400:256)*factor,height=handheld?160:(ctr?480:384)*factor;
        int scale=handheld?p.scale():100;
        if(texture==null || tw!=width*scale/100 || th!=height*scale/100){
            close(id);
            w=width;h=height;rows=handheld?160:h/2;tw=w*scale/100;th=h*scale/100;
            texture=new NativeImageBackedTexture(tw,th,false);
            MinecraftClient.getInstance().getTextureManager().registerTexture(id,texture);
            texture.setFilter(false,false);
        }
        boolean interpolate=p.frames()!=0;
        if(p!=active){
            source=new int[w*h];
            output=scale==100 && p.filter()==EngineSettings.Filter.PIXEL?null:new int[tw*th];
            prior=interpolate?new int[w*h]:null;
            blended=interpolate?new int[w*h]:null;
            active=p;start=lastDraw=0;transitioning=false;
        }
        int[] fresh=interpolate?blended:source;
        if(handheld)VideoPixels.decode(gba,fresh);
        else VideoPixels.decode(ds,fresh);
        if(!interpolate)show(source);
        else {
            long now=System.nanoTime();
            int[] old=prior;
            prior=source;source=fresh;blended=old;
            long elapsed=now-start;
            transitioning=start!=0 && elapsed<90_000_000L;
            duration=Math.clamp(elapsed,16_666_667L,33_333_333L);
            start=now;
            if(!transitioning)show(source);
            advance();
        }
        return texture;
    }
    void advance(){
        if(!transitioning)return;
        long now=System.nanoTime();
        int frames=active.frames();
        if(!pace.due(now,frames))return;
        pace.shown(now,frames);
        // A single additional presentation interval at most. Never send mixed pixels to the emulator.
        long lead=frames==-1?4_166_667L:1_000_000_000L/frames;
        int weight=(int)Math.clamp((now-start+lead)*256L/duration,0,256);
        boolean late=lastDraw!=0 && now-lastDraw>=duration;
        lastDraw=now;
        if(late || weight>=256){transitioning=false;show(source);return;}
        for(int i=0;i<source.length;i++)blended[i]=VideoPixels.blend(prior[i],source[i],weight);
        show(blended);
    }
    private void show(int[] pixels){
        if(output!=null){VideoPixels.convert(pixels,output,w,h,rows,active);pixels=output;}
        var image=texture.getImage();
        // Own RGBA texture, render thread only. Never keep a pointer across a resize or reload.
        if(image==null || image.getFormat()!=NativeImage.Format.RGBA || image.getWidth()!=tw
                || image.getHeight()!=th || pixels.length!=tw*th)throw new IllegalStateException("Vídeo incompatível");
        long address=((ImageAccess)(Object)image).cobblegames$pixels();
        if(address==0)throw new IllegalStateException("Tela fechada");
        MemoryUtil.memIntBuffer(address,pixels.length).put(pixels);
        texture.upload();
    }
}
