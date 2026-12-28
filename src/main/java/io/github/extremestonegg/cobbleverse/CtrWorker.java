package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.file.*;
import java.nio.channels.FileChannel;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import javax.sound.sampled.*;
import static io.github.extremestonegg.cobbleverse.DsBridge.*;

public final class CtrWorker {
    private static SourceDataLine sound(){
        try{
            var fmt=new AudioFormat(32728,16,2,true,false);
            var line=AudioSystem.getSourceDataLine(fmt);
            line.open(fmt,32728*4/4);return line;
        }catch(Exception e){System.err.println("Sem áudio "+e);return null;}
    }
    public static void main(String[] args)throws Exception{
        Path root=Path.of(args[0]);
        var game=CtrGame.valueOf(args[4]);
        var folder=game.folder(root,UUID.fromString(args[1]));
        var parent=ProcessHandle.of(Long.parseLong(args[2])).orElseThrow();
        var bridge=new DsBridge(Path.of(args[3]),false,GameProfile.of(game));
        boolean bagOnly=bridge.get(BagWire.ONLY)!=0;
        try(var file=FileChannel.open(folder.resolve("session.lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
            var lock=file.tryLock()){
            if(lock==null)throw new IOException("3DS já em uso");
            try(var core=new CtrCore(root,folder,game,args[5]);
                var roster=core.supportsBags?new CtrRoster(root,game):null;
                var bag=core.supportsBags?new CtrBag(root,game):null;
                var audio=bagOnly?null:sound()){
                long due=System.nanoTime(),prev=0;
                int count=0,frames=0,underruns=0,last=-1,options=0;
                boolean playing=false,skipped=false,turbo=false;
                bridge.set(AUDIO,audio==null?0:1);
                bridge.set(RENDERER,core.renderer);
                while(true){
                    int mode=bridge.get(MODE);
                    if(mode==STOP || count%60==0 && !parent.isAlive())break;
                    // An inventory-only process needs a stable scene, not continuous
                    // video. Stop advancing once the first safe snapshot is available.
                    if(bagOnly&&frames>0&&(bag==null||bag.ready())){
                        if(!parent.isAlive())break;
                        if(BagWire.requested(bridge))BagWire.poll(bridge,bag,core::checkpoint);
                        LockSupport.parkNanos(12_000_000L);
                        continue;
                    }
                    long now=System.nanoTime();
                    boolean fast=mode==PLAY&&bridge.get(SPEED)==2;
                    if(turbo!=fast){
                        turbo=fast;due=now;
                        if(audio!=null){audio.stop();audio.flush();playing=false;}
                    }
                    if(now<due){LockSupport.parkNanos(due-now);continue;}
                    if(mode!=PLAY&&last==PLAY&&audio!=null){audio.stop();audio.flush();playing=false;}
                    boolean wake=last==HIDDEN&&mode!=HIDDEN;
                    last=mode;
                    int serial=bridge.get(COMMAND);
                    int revision=bridge.get(OPTIONS);
                    if(revision!=options){core.configure(root);options=revision;}
                    core.stick=Math.clamp(bridge.get(TARGET),35,100);
                    // Under load omit at most one GPU readback, never an emulation or audio tick.
                    boolean present=frames==0||mode!=HIDDEN&&(wake||skipped||!turbo&&now-due<16_666_667L);
                    skipped=!present;
                    core.step(mode==PLAY?bridge.get(KEYS):0,mode==PLAY?bridge.get(TOUCH):-1,present);
                    bridge.set(ACK,serial);
                    if(roster!=null)roster.poll(bridge);
                    if(BagWire.requested(bridge))BagWire.poll(bridge,bag,core::checkpoint);
                    if(core.rendered){
                        bridge.present(core.pixels,core.scale);
                        if(++frames==1){
                            System.out.println(game.title+" | vídeo "+400*core.scale+"x"+240*core.scale+" + "+320*core.scale+"x"+240*core.scale+" | 32728 Hz");
                            bridge.set(STATE,1);
                        }
                    }
                    now=System.nanoTime();
                    bridge.timing(++count,prev==0?0:(int)Math.clamp((now-prev)/1000,0,10000000));
                    prev=now;
                    long correction=0;
                    if(!turbo&&mode==PLAY&&audio!=null&&core.bytes>0){
                        int queued=audio.getBufferSize()-audio.available();
                        if(playing&&queued==0){audio.stop();playing=false;underruns++;}
                        EngineSettings.gain(core.pcm,core.bytes,Math.clamp(bridge.get(VOLUME),0,100));
                        audio.write(core.pcm,0,core.bytes);
                        int target=Math.min(audio.getBufferSize()/2,12000+underruns*1500);
                        if(!playing&&queued+core.bytes>=target){audio.start();playing=true;}
                        if(playing)correction=Math.clamp((queued-target)*80L,-400_000L,400_000L);
                    }
                    due+=(turbo?8333333:16666667)+correction;
                    if(now-due>50_000_000L)due=now;
                }
                if(frames>0&&!bagOnly)core.checkpoint();
                System.out.println(game.title+" | quadros "+count+" | imagens "+frames+" | recuperações de áudio "+underruns);
            }
            bridge.set(STATE,3);
        }catch(Throwable error){bridge.set(STATE,-1);throw error;}
    }
}
