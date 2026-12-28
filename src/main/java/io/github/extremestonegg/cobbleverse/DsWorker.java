package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.locks.LockSupport;
import javax.sound.sampled.*;
import static io.github.extremestonegg.cobbleverse.DsBridge.*;

/** Isolated headless DS process. No server, network sockets or Minecraft dependencies. */
public final class DsWorker {
    private static SourceDataLine sound(){
        try{
            var fmt=new AudioFormat(44100,16,2,true,false);
            var line=AudioSystem.getSourceDataLine(fmt);
            line.open(fmt,44100*4/5);
            return line;
        }catch(Exception error){System.err.println("Sem áudio "+error);return null;}
    }
    public static void main(String[] args)throws Exception{
        var root=Path.of(args[0]).toAbsolutePath().normalize();
        var game=GameProfile.valueOf(args[4]);
        var folder=DsCore.directory(root,UUID.fromString(args[1]),game);
        var title=game.title();
        var parent=ProcessHandle.of(Long.parseLong(args[2])).orElseThrow();
        var bridge=new DsBridge(Path.of(args[3]),false,game);
        boolean bagOnly=bridge.get(BagWire.ONLY)!=0;
        boolean fallback=args.length==6 && args[5].equals("backup");
        boolean firstFrameFailed=false;
        try(var file=FileChannel.open(folder.resolve("session.lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
            var lock=file.tryLock()){
            if(lock==null)throw new IOException("DS já está em uso");
            try(var core=new DsCore(root,folder,bridge.get(SCALE),game);var audio=bagOnly?null:sound();
                var writer=Executors.newSingleThreadExecutor()){
                Future<?> pending=null;
                boolean playing=false;
                var save=new DsProgress(folder,game);
                var memory=game.linked()?new BlackMemory(core.systemRam(),game):null;
                var bag=new DsBag(core,game);
                boolean recovery=save.load(core,fallback);
                // A valid digest does not guarantee the native core can run the restored scene.
                // Test before attaching the party, accepting input or writing a checkpoint.
                if(core.frame>0 && bridge.get(MODE)!=STOP){
                    try{core.step(0,-1,true);}
                    catch(Error error){
                        firstFrameFailed=!fallback && !recovery && error.getClass()==Error.class
                                && "Invalid memory access".equals(error.getMessage());
                        throw error;
                    }
                    if(core.changed)bridge.present(core.pixels,core.scale);
                }
                System.out.println(title+" | quadro inicial "+core.frame+" | backup "+recovery);
                bridge.set(AUDIO,audio==null?0:1);
                bridge.set(STATE,recovery?2:1);
                long period=Math.round(1e9/core.fps);
                long due=System.nanoTime(),previous=0,checkpoint=due;
                int n=0,last=HIDDEN,recoveries=0,lateFrames=0,uploads=0,options=0;
                long refillUntil=0;
                boolean turbo=false;
                while(true){
                    int mode=bridge.get(MODE);
                    if(mode==STOP || (n%60==0 && !parent.isAlive()))break;
                    if(bagOnly){
                        BagWire.poll(bridge,bag,()->save.save(core));
                        LockSupport.parkNanos(12_000_000L);
                        continue;
                    }
                    boolean fast=mode==PLAY&&bridge.get(SPEED)==2;
                    if(fast!=turbo){
                        turbo=fast;due=System.nanoTime();refillUntil=0;
                        if(audio!=null){audio.stop();audio.flush();playing=false;}
                    }
                    if(mode!=PLAY && last==PLAY && audio!=null){audio.stop();audio.flush();playing=false;last=mode;}
                    long wait=due-System.nanoTime();
                    if(wait>0){LockSupport.parkNanos(wait);continue;}
                    int request=bridge.get(REQUEST);
                    boolean requested=request!=bridge.get(RESPONSE);
                    boolean writing=requested && bridge.get(ACTION)!=1 || BagWire.writing(bridge);
                    // Never advance a frame between the compare and the write. If native
                    // frameskip was active, finish normal frames before taking the sample.
                    if(requested && (!writing || core.checkpointReady())){
                        int result=0;
                        var view=memory==null?null:memory.sample();
                        if(view!=null && bridge.get(ACTION)==1){
                            bridge.roster(FIRST,view);bridge.discoveries(memory.discovered());result=1;
                        }else if(view!=null && bridge.get(ACTION)==3 && view.same(bridge.roster(FIRST)) && memory.dex()!=null){
                            if(pending!=null){pending.get();pending=null;}
                            int code=bridge.get(DEX);
                            var patch=memory.scan(new DexFlags.Scan(code&65535,(code&65536)!=0,(code&131072)!=0));
                            try{
                                if(patch.count>0){
                                    save.save(core);recovery=false;
                                    Files.copy(folder.resolve("current.cv"),folder.resolve("pre-scan.cv"),StandardCopyOption.REPLACE_EXISTING);
                                    patch.apply();
                                    if(!view.same(memory.sample()))throw new IOException("Equipe alterada durante a leitura.");
                                    save.save(core);checkpoint=System.nanoTime();
                                }
                                result=1;
                            }catch(IOException|RuntimeException error){
                                patch.revert();result=-1;System.err.println(title+" | scanner "+error);
                            }
                        }else if(view!=null && bridge.get(ACTION)==2 && view.same(bridge.roster(FIRST))){
                            var after=bridge.roster(SECOND);
                            if(pending!=null){pending.get();pending=null;}
                            try{
                                if(!Files.isRegularFile(folder.resolve("current.cv")) || recovery){save.save(core);recovery=false;}
                                Files.copy(folder.resolve("current.cv"),folder.resolve("pre-link.cv"),StandardCopyOption.REPLACE_EXISTING);
                                memory.commit(view,after);
                                var state=core.capture();
                                long frame=core.frame;
                                pending=writer.submit(()->{save.write(state,frame);return null;});
                                checkpoint=System.nanoTime();
                                result=1;
                            }catch(IOException | RuntimeException error){
                                memory.restore(view);
                                System.err.println(title+" | alteração recusada "+error);
                                result=-1;
                            }
                        }
                        bridge.set(RESULT,result);bridge.set(RESPONSE,request);
                    }
                    if(BagWire.requested(bridge)&&(!BagWire.writing(bridge)||core.checkpointReady())){
                        if(BagWire.writing(bridge)&&pending!=null){pending.get();pending=null;}
                        BagWire.poll(bridge,bag,()->save.save(core));
                    }
                    int serial=bridge.get(COMMAND);
                    int keys=bridge.get(KEYS),touch=bridge.get(TOUCH);
                    int revision=bridge.get(OPTIONS);
                    if(revision!=options){core.configure(root,true);options=revision;}
                    core.resolution(bridge.get(TARGET));
                    boolean resetting=core.scale!=bridge.get(SCALE);
                    long rendered=core.rendered;
                    long lag=System.nanoTime()-due;
                    if(mode==PLAY && due<refillUntil)lag=Math.max(lag,period+1);
                    boolean checkpointDue=System.nanoTime()-checkpoint>=60_000_000_000L;
                    core.scheduleVideo(mode==HIDDEN,resetting || writing || checkpointDue,lag,turbo?period/2:period);
                    core.step(mode==PLAY?keys:0,mode==PLAY?touch:-1,mode!=HIDDEN && (!turbo || n%2==0) || resetting);
                    bridge.set(ACK,serial);
                    if(mode!=HIDDEN && core.rendered==rendered)lateFrames++;
                    if(core.changed){
                        uploads++;
                        bridge.present(core.pixels,core.scale);
                        if(resetting)System.out.println(title+" | vídeo "+core.scale+"x no quadro "+core.frame);
                    }
                    long now=System.nanoTime();
                    bridge.timing(++n,previous==0?0:(int)Math.clamp(now/1000-previous/1000,0,10000000));
                    previous=now;
                    long correction=0;
                    if(!turbo && mode==PLAY && audio!=null && core.bytes>0){
                        int queued=audio.getBufferSize()-audio.available();
                        if(playing && queued<6000)refillUntil=now+250_000_000L;
                        if(playing && queued==0){
                            audio.stop();audio.flush();playing=false;recoveries++;
                            if(recoveries<=10)System.out.println(title+" | fila vazia no quadro "+n);
                        }
                        EngineSettings.gain(core.pcm,core.bytes,Math.clamp(bridge.get(VOLUME),0,100));
                        audio.write(core.pcm,0,core.bytes);
                        if(!playing && queued+core.bytes>=17640){audio.start();playing=true;}
                        if(playing)correction=Math.clamp((queued-17640)*64L,-400000L,400000L);
                    }
                    last=mode;
                    if(!bagOnly&&now-checkpoint>=60_000_000_000L && core.checkpointReady()){
                        // Only the emulator thread may capture. Compression and disk I/O can overlap play.
                        if(pending!=null)pending.get();
                        byte[] snapshot=core.capture();
                        long frame=core.frame;
                        pending=writer.submit(()->{save.write(snapshot,frame);return null;});
                        checkpoint=System.nanoTime();
                    }
                    due+=(turbo?period/2:period)+correction;
                    if(now-due>period*3)due=now;
                }
                if(pending!=null)pending.get();
                if(!core.checkpointReady()){
                    core.scheduleVideo(false,true,0,period);
                    while(!core.checkpointReady())core.step(0,-1,false);
                }
                if(!bagOnly)save.save(core);
                System.out.println(title+" | enviados "+uploads+" | atrasados "+lateFrames+" | ciclos "+n);
                System.out.println(title+" | quadro final "+core.frame+" | recuperações "+recoveries);
            }
            bridge.set(STATE,3);
        }catch(Throwable e){
            if(firstFrameFailed && bridge.get(MODE)!=STOP && parent.isAlive()
                    && Files.isRegularFile(folder.resolve("backup.cv"),LinkOption.NOFOLLOW_LINKS)){
                System.err.println(title+" | Falha no primeiro quadro. Retomando a cópia anterior em um novo processo.");
                e.printStackTrace();
                // Never use the failed native process again. The new worker owns the same
                // file lock and watches the original Minecraft parent for a clean exit.
                var cmd=new java.util.ArrayList<>(java.util.List.of(
                    Path.of(System.getProperty("java.home"),"bin","javaw.exe").toString(),
                    "-Djava.awt.headless=true","-Xmx160m","-XX:ActiveProcessorCount=2","-cp",
                    System.getProperty("java.class.path"),DsWorker.class.getName()));
                java.util.Collections.addAll(cmd,args);
                cmd.add("backup");
                var retry=new ProcessBuilder(cmd).inheritIO().start();
                if(retry.waitFor()==0 && bridge.get(STATE)==3)return;
            }
            bridge.set(STATE,-1);
            throw e;
        }
    }
}
