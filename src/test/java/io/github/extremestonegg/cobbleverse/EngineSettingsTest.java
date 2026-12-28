package io.github.extremestonegg.cobbleverse;

import java.nio.file.*;
import java.util.Arrays;
import static io.github.extremestonegg.cobbleverse.EngineSettings.*;

public final class EngineSettingsTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("dexgames-prefs");
        var file=dir.resolve("motores.properties");
        try{
            load(dir);
            check(ds.equals(DEFAULT) && gba.equals(DEFAULT));
            var high=new Profile(120,90,200,Filter.PIXEL);
            apply(new Profile(60,70,100,Filter.SOFT),high);
            check(ds.equals(high) && gba.volume()==70);
            ds=DEFAULT;gba=DEFAULT;load(dir);
            check(ds.equals(high) && gba.frames()==60 && gba.volume()==70 && gba.filter()==Filter.SOFT);
            var three=new Profile(90,40,100,Filter.WARM,60);
            apply(gba,ds,three);
            ctr=DEFAULT;
            load(dir);
            check(ctr.equals(three)&&ds.equals(high)&&gba.volume()==70);
            check(new Profile(90,50,100,Filter.GRAY,9999).stick()==100);
            int gray=VideoPixels.filter(0,0,0,0,0xff0000ff,Filter.GRAY,0);
            check((gray&255)==(gray>>>8&255)&&(gray&255)==(gray>>>16&255));
            // A failed write must not change any active device.
            Files.delete(file);Files.createDirectory(file);
            try{apply(DEFAULT,DEFAULT);throw new AssertionError("Substituiu um diretório");}
            catch(java.io.IOException expected){check(ds.equals(high) && gba.volume()==70 && ctr.equals(three));}
            Files.delete(file);
            int red=0xff0000ff,blue=0xffff0000;
            short[] codes=new short[65536];
            for(int i=0;i<codes.length;i++)codes[i]=(short)i;
            int[] colors=new int[codes.length];
            VideoPixels.decode(codes,colors);
            for(int i=0;i<codes.length;i++)
                check(colors[i]==(0xff000000|((i&31)*255/31<<16)|(((i>>>5)&63)*255/63<<8)|((i>>>11)*255/31)));
            int[] pair=new int[2];
            VideoPixels.decode(new byte[]{-1,0,0,0,0,-1},pair);
            check(pair[0]==red && pair[1]==blue);
            for(int scale=1;scale<=3;scale++){
                var pixels=new int[DsCore.PIXELS*scale*scale];
                Arrays.fill(pixels,0,pixels.length/2,red);
                Arrays.fill(pixels,pixels.length/2,pixels.length,blue);
                var result=new int[pixels.length];
                VideoPixels.convert(pixels,result,256*scale,384*scale,192*scale,new Profile(0,100,scale*100,Filter.SOFT));
                check(Arrays.equals(pixels,result));
            }
            check(VideoPixels.blend(red,blue,128)==0xff7f007f);
            check(VideoPixels.blend(red,blue,0)==red && VideoPixels.blend(red,blue,256)==blue);
            int[] src=new int[240*160],dst=new int[480*320];
            Arrays.fill(src,blue);
            VideoPixels.convert(src,dst,240,160,160,high);
            for(int v:dst)check(v==blue);
            var sound=new byte[]{0,64,0,-64};
            gain(sound,4,50);check(sound[1]==32 && sound[3]==-32);
            gain(sound,4,0);check(Arrays.equals(sound,new byte[4]));
            Files.writeString(file,"ds.volume=oops\ngba.frames=20\ngba.scale=50");
            load(dir);check(ds.equals(DEFAULT) && gba.equals(DEFAULT));
            var pacer=new Pacer();
            check(pacer.due(1,120));pacer.shown(1,120);
            check(!pacer.due(7_000_000,120) && pacer.due(8_400_000,120));
            check(pacer.due(1,-1));
            var bridgeFile=Files.createTempFile("dexgames-ds",".map");
            bridgeFile.toFile().deleteOnExit();
            var bridge=new DsBridge(bridgeFile,true);
            short[] lcd=new short[DsCore.PIXELS],large=new short[4*DsCore.PIXELS];
            bridge.present(lcd,1);
            int first=bridge.read(lcd,0,1);
            check(first!=0);
            bridge.set(DsBridge.TARGET,2);
            check(bridge.get(DsBridge.SCALE)==1);
            large[large.length-1]=42;
            bridge.present(large,2);
            check(bridge.read(lcd,first,1)==first);
            var result=new short[large.length];
            check(bridge.read(result,first,2)!=first && Arrays.equals(large,result));
            for(int scale:new int[]{1,2,3,1}){
                var ctrPixels=new short[CtrCore.PIXELS*scale*scale];
                ctrPixels[ctrPixels.length/2-1]=12;
                ctrPixels[ctrPixels.length-1]=93;
                bridge.set(DsBridge.FIRST,77);
                bridge.present(ctrPixels,scale);
                var read=new short[ctrPixels.length];
                check(bridge.read(read,0,scale)>0&&Arrays.equals(ctrPixels,read));
                check(bridge.get(DsBridge.FIRST)==77);
            }
            for(var engine:CoreOptions.Engine.values()){
                var options=CoreOptions.load(dir,engine);
                for(int i=0;i<options.size();i++)options.next(i,1);
                options.write(dir);
                var saved=CoreOptions.load(dir,engine);
                check(!saved.differs(options));
                check(saved.variables().size()==saved.size());
                for(var entry:saved.variables(true).entrySet())
                    check(entry.getKey().startsWith(engine.prefix));
                saved.reset();
                check(saved.differs(options)&&saved.needsRestart(options));
                var prefs=dir.resolve(engine.file);
                Files.writeString(prefs,"resolution_factor=999\ncpu_mode=broken\ncolor_correction=bad\nbackend=other");
                check(!CoreOptions.load(dir,engine).differs(saved));
                Files.delete(prefs);Files.delete(prefs.getParent());
            }
            var id=java.util.UUID.randomUUID();
            check(!GameProfile.EMERALD.legacy(dir,id));
            var gen3=GameProfile.EMERALD.folder(dir,id).resolveSibling("gen3-v2");
            Files.createDirectories(gen3);
            check(GameProfile.EMERALD.legacy(dir,id));
            for(Path p=gen3;!p.equals(dir);p=p.getParent())Files.delete(p);
        }finally{Files.deleteIfExists(file);Files.delete(dir);}
        System.out.println("Motores OK | opções independentes, volume, vídeo, interpolação, separação das telas, saves antigos");
    }
}
