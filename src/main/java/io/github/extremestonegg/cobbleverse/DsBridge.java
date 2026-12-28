package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.lang.invoke.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import static java.nio.file.StandardOpenOption.*;

/** Fixed-size, local, disposable mapping. Only the DS child writes pixels and frame times. */
final class DsBridge {
    static final int MODE=0,KEYS=4,TOUCH=8,STATE=12,SEQ=16,NUMBER=20,AUDIO=24,ACK=28,COMMAND=32;
    static final int CLOCK=64,RING=2048,IMAGE=CLOCK+4*RING,FIRST=IMAGE+CtrCore.PIXELS*2*9;
    static final int REQUEST=36,RESPONSE=40,RESULT=44,ACTION=48,VOLUME=52,SCALE=56,TARGET=60;
    static final int SECOND=FIRST+4+6*260+32*30*232+BlackRoster.TRAINER,
            DEX=SECOND+(SECOND-FIRST),OWNED=DEX+96,SPEED=OWNED+96,OPTIONS=SPEED+4,
            RENDERER=BagWire.END,SIZE=RENDERER+4;
    static final int OPENGL=1,VULKAN=2,ASYNC_SHADERS=4,ASYNC_PRESENT=8;
    static final int STOP=-1,HIDDEN=0,VIEW=1,PLAY=2;
    private static final VarHandle INT=MethodHandles.byteBufferViewVarHandle(int[].class,ByteOrder.LITTLE_ENDIAN);
    private final ByteBuffer map;
    private final ShortBuffer image;
    private final GameProfile game;
    DsBridge(Path file,boolean create)throws IOException{this(file,create,GameProfile.BLACK);}
    DsBridge(Path file,boolean create,GameProfile game)throws IOException{
        this.game=game;
        try(var c=FileChannel.open(file,READ,WRITE,LinkOption.NOFOLLOW_LINKS)){
            if(!create && c.size()!=SIZE)throw new IOException("Buffer do DS inválido");
            map=c.map(FileChannel.MapMode.READ_WRITE,0,SIZE).order(ByteOrder.LITTLE_ENDIAN);
        }
        image=map.slice(IMAGE,FIRST-IMAGE).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        if(create){set(SCALE,(game==null||game.ctr!=null)?1:Math.clamp(EngineSettings.ds.scale()/100,1,3));set(TARGET,(game==null||game.ctr!=null)?EngineSettings.ctr.stick():get(SCALE));set(VOLUME,((game==null||game.ctr!=null)?EngineSettings.ctr:EngineSettings.ds).volume());set(TOUCH,-1);set(MODE,PLAY);}
    }
    int get(int index){return (int)INT.getVolatile(map,index);}
    void set(int index,int value){INT.setVolatile(map,index,value);}
    void present(short[] frame,int scale){
        int s=get(SEQ);
        set(SEQ,s+1);image.put(0,frame);set(SCALE,scale);set(SEQ,s+2);
    }
    int read(short[] frame,int previous,int scale){
        int s=get(SEQ);
        if(s==previous || (s&1)!=0 || s==0 || get(SCALE)!=scale)return previous;
        image.get(0,frame);
        VarHandle.acquireFence();
        return s==get(SEQ)?s:previous;
    }
    void roster(int offset,EmeraldLive.View v){
        for(byte[] bytes:new byte[][]{v.party(),v.boxes(),v.trainer()}){
            map.put(offset,bytes);offset+=bytes.length;
        }
    }
    EmeraldLive.View roster(int offset){
        byte[] p=new byte[game.partyBytes()],b=new byte[game.pcBytes()],t=new byte[BlackRoster.TRAINER];
        map.get(offset,p);map.get(offset+p.length,b);map.get(offset+p.length+b.length,t);
        return new EmeraldLive.View(BlackMemory.PARTY,p,b,t);
    }
    void discoveries(DexFlags.Snapshot state){
        writeSet(DEX,state.known());writeSet(OWNED,state.owned());
    }
    private void writeSet(int offset,java.util.BitSet dex){
        byte[] b=dex.toByteArray();
        if(b.length>82)throw new IllegalArgumentException("Dex fora do perfil");
        map.put(offset+4,b,0,b.length);set(offset,b.length);
    }
    DexFlags.Snapshot discoveries(){
        return new DexFlags.Snapshot(readSet(DEX),readSet(OWNED));
    }
    private java.util.BitSet readSet(int offset){
        byte[] b=new byte[Math.clamp(get(offset),0,82)];
        map.get(offset+4,b);return java.util.BitSet.valueOf(b);
    }
    private final int[] window=new int[600];
    private int samples,lastMode=-1,peak,stalls,initialImage;
    private long elapsed;
    void timing(int n,int micros){
        set(CLOCK+4*(n&(RING-1)),micros);
        set(NUMBER,n);
        int mode=get(MODE);
        if(mode!=lastMode){
            samples=peak=stalls=0;elapsed=0;initialImage=get(SEQ);lastMode=mode;return;
        }
        if(mode==HIDDEN||micros<=0)return;
        window[samples++]=micros;
        peak=Math.max(peak,micros);
        if(micros>=50_000)stalls++;
        elapsed+=micros;
        if(samples==window.length){
            java.util.Arrays.sort(window);
            int image=get(SEQ);
            System.out.printf(java.util.Locale.ROOT,
                    "Video | %.1f ciclos/s | %.1f envios/s | p95 %.1f ms | pico %.1f ms | >=50ms %d%n",
                    samples*1e6/elapsed,(image-initialImage)*5e5/elapsed,window[569]/1e3,peak/1e3,stalls);
            initialImage=image;samples=peak=stalls=0;elapsed=0;
        }
    }
}
