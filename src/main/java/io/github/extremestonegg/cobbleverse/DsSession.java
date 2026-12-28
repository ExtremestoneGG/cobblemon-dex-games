package io.github.extremestonegg.cobbleverse;

import com.sun.jna.Native;
import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static io.github.extremestonegg.cobbleverse.DsBridge.*;

/** One session, one private child JVM. The ROM and state never enter a packet. */
final class DsSession {
    private final Process process;
    private final Path file;
    final DsBridge bridge;
    private int serial,queued,held,pendingTouch=-1;
    private volatile boolean stopping;
    final GameProfile profile;
    final CtrGame ctr;
    String title(){return ctr==null?profile.title():ctr.title;}
    net.minecraft.item.Item device(){return ctr==null?Dexboy.DS:Dexboy.CTR;}
    DsSession(Path root,UUID owner,GameProfile profile,boolean hidden)throws Exception{
        this(root,owner,profile,null,hidden);
    }
    DsSession(Path root,UUID owner,GameProfile profile,CtrGame ctr,boolean hidden)throws Exception{
        this(root,owner,profile,ctr,hidden,false);
    }
    DsSession(Path root,UUID owner,GameProfile profile,CtrGame ctr,boolean hidden,boolean bagOnly)throws Exception{
        boolean gba=ctr==null&&!profile.ds();
        if(gba&&!bagOnly)throw new IllegalArgumentException("Sessão de GBA fora da mochila.");
        this.ctr=ctr;
        String name=ctr!=null?ctr.name():profile.name();
        this.profile=profile;
        root=root.toAbsolutePath().normalize();
        var dir=ctr!=null?ctr.folder(root,owner):profile.folder(root,owner);
        for(var p=dir;p!=null && !p.equals(root);p=p.getParent())
            if(Files.exists(p,LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Caminho de progresso inválido");
        Files.createDirectories(dir);
        var work=Files.createDirectories(root.resolve(ctr!=null?"3ds/runtime":"ds/runtime"));
        file=Files.createTempFile(work,"video-",".map");
        file.toFile().deleteOnExit();
        bridge=new DsBridge(file,true,ctr==null?profile:GameProfile.of(ctr));
        if(hidden)bridge.set(MODE,HIDDEN);
        if(bagOnly){bridge.set(BagWire.ONLY,1);bridge.set(SCALE,1);bridge.set(TARGET,1);}
        var sources=new ArrayList<String>();
        for(var path:FabricLoader.getInstance().getModContainer("cobblegames").orElseThrow().getOrigin().getPaths())
            sources.add(path.toAbsolutePath().toString());
        sources.add(Path.of(Native.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
        String javaExe=Path.of(System.getProperty("java.home"),"bin","javaw.exe").toString();
        var cmd=new ProcessBuilder(javaExe,"-Djava.awt.headless=true","-Xmx160m","-XX:ActiveProcessorCount=2",
                "-cp",String.join(File.pathSeparator,sources),(ctr!=null?CtrWorker.class:gba?BagGbaWorker.class:DsWorker.class).getName(),root.toString(),
                owner.toString(),Long.toString(ProcessHandle.current().pid()),file.toString(),name);
        if(ctr!=null)cmd.command().add(org.lwjgl.glfw.GLFW.getLibrary().getPath());
        process=cmd.directory(work.toFile()).redirectErrorStream(true).redirectOutput(work.resolve(name.toLowerCase(Locale.ROOT)+(bagOnly?"-bag.log":".log")).toFile()).start();
    }
    boolean exited(){return !process.isAlive();}
    boolean live(){return process.isAlive() && !stopping && bridge.get(STATE)>=0;}
    boolean ready(){return bridge.get(STATE)>0;}
    void mode(int mode){
        if(stopping)return;
        if(mode!=PLAY){pendingTouch=-1;held=queued=0;input(0,-1);}
        bridge.set(MODE,mode);
    }
    void input(int mask,int touch){
        if(stopping)return;
        if(bridge.get(ACK)==serial){queued=0;pendingTouch=-1;}
        if(touch>=0)pendingTouch=touch;
        queued=DirectionPad.queue(queued,held,mask);
        held=mask;
        int next=mask|queued;
        if(next==bridge.get(KEYS) && pendingTouch==bridge.get(TOUCH))return;
        bridge.set(KEYS,next);bridge.set(TOUCH,pendingTouch);bridge.set(COMMAND,++serial);
    }
    void stop(){
        stopping=true;
        bridge.set(MODE,STOP);
    }
    boolean shutdown(){
        stop();
        try{
            if(!process.waitFor(10,TimeUnit.SECONDS))return false;
            try{Files.deleteIfExists(file);}catch(IOException deferred){/* deleteOnExit */}
            return process.exitValue()==0 && bridge.get(STATE)==3;
        }catch(InterruptedException ex){Thread.currentThread().interrupt();return false;}
    }
}
