package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;
import static java.nio.file.StandardCopyOption.*;

/** Display and sound preferences never enter a save, a server packet or the emulation clock. */
final class EngineSettings {
    enum Filter { PIXEL, SOFT, LCD, WARM, GRAY }
    record Profile(int frames,int volume,int scale,Filter filter,int stick) {
        Profile(int frames,int volume,int scale,Filter filter){this(frames,volume,scale,filter,100);}
        Profile {
            if(frames!=60 && frames!=90 && frames!=120 && frames!=144 && frames!=-1)frames=0;
            if(stick!=35 && stick!=60 && stick!=80)stick=100;
            volume=Math.clamp(volume,0,100);
            if(scale!=100 && scale!=200 && scale!=300)scale=100;
            if(filter==null)filter=Filter.PIXEL;
        }
    }
    static final Profile DEFAULT=new Profile(0,100,100,Filter.PIXEL);
    static volatile Profile gba=DEFAULT,ds=DEFAULT,ctr=DEFAULT;
    private static Path file;
    static void load(Path root) {
        file=root.resolve("motores.properties");
        var p=new Properties();
        if(Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)){
            try(var in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){p.load(in);}
            catch(IOException | IllegalArgumentException invalid){p.clear();}
        }
        gba=read(p,"gba.");
        if(gba.scale()==300)gba=new Profile(gba.frames(),gba.volume(),100,gba.filter());
        ds=read(p,"ds.");
        ctr=read(p,"ctr.");
    }
    private static Profile read(Properties p,String k){
        try{
            return new Profile(Integer.parseInt(p.getProperty(k+"frames","0")),
                    Integer.parseInt(p.getProperty(k+"volume","100")),
                    Integer.parseInt(p.getProperty(k+"scale","100")),
                    Filter.valueOf(p.getProperty(k+"filter","PIXEL")),Integer.parseInt(p.getProperty(k+"stick","100")));
        }catch(IllegalArgumentException bad){return DEFAULT;}
    }
    private static void write(Properties p,String k,Profile v){
        p.setProperty(k+"frames",String.valueOf(v.frames));
        p.setProperty(k+"stick",String.valueOf(v.stick));
        p.setProperty(k+"volume",String.valueOf(v.volume));
        p.setProperty(k+"scale",String.valueOf(v.scale));
        p.setProperty(k+"filter",v.filter.name());
    }
    static void save()throws IOException{apply(gba,ds);}
    static void apply(Profile gameBoy,Profile dualScreen)throws IOException{apply(gameBoy,dualScreen,ctr);}
    static void apply(Profile gameBoy,Profile dualScreen,Profile three)throws IOException{
        Files.createDirectories(file.getParent());
        var p=new Properties();
        write(p,"gba.",gameBoy);write(p,"ds.",dualScreen);write(p,"ctr.",three);
        Path tmp=Files.createTempFile(file.getParent(),"mot-",".tmp");
        try{
            try(var out=Files.newOutputStream(tmp)){p.store(out,"Dex Games");}
            Files.move(tmp,file,ATOMIC_MOVE,REPLACE_EXISTING);
            gba=gameBoy;ds=dualScreen;ctr=three;
        }finally{Files.deleteIfExists(tmp);}
    }
    static void gain(byte[] pcm,int bytes,int percent){
        if(percent==100)return;
        for(int i=0;i+1<bytes;i+=2){
            int sample=((pcm[i]&255)|(pcm[i+1]<<8))*percent/100;
            pcm[i]=(byte)sample;pcm[i+1]=(byte)(sample>>8);
        }
    }
    static final class Pacer {
        private long next;
        boolean due(long now,int frames){
            if(frames<=0){next=0;return true;}
            return next==0 || now>=next;
        }
        void shown(long now,int frames){
            if(frames<=0){next=0;return;}
            long step=1_000_000_000L/frames;
            next=next==0 || now-next>step?now+step:next+step;
        }
    }
}
