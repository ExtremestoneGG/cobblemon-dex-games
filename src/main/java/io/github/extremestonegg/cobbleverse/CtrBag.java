package io.github.extremestonegg.cobbleverse;

import com.sun.jna.*;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Version-checked Azahar extension, called only by the emulation thread between frames.
 * The native endpoint accepts one stack delta. Java never supplies a guest address,
 * replacement inventory or save path. The caller owns durable checkpoints.
 */
final class CtrBag implements BagPort, AutoCloseable {
    interface Api extends Library {
        int dex_bag(long title,Pointer snapshot,int size,Pointer before,int id,int expected,int delta);
    }
    private static final int SIZE=6144, COUNTS=4096, HEADER=64;
    private static final long STABLE_US=120_000;
    private final long title;
    private final Api api;
    private Memory latest=new Memory(SIZE), scratch=new Memory(SIZE);
    private long since=-1;
    private boolean ready,closed;
    boolean ready(){return ready&&!closed;}

    CtrBag(Path root,CtrGame game){
        this(Native.load(CtrGame.linkLibrary(root).toString(),Api.class),game);
    }
    CtrBag(Api api,CtrGame game){
        this.api=api;
        title=0x0004000000000000L|Long.parseLong(game.titleId,16);
    }
    private void swap(){
        var prior=latest;
        latest=scratch;
        scratch=prior;
    }
    private boolean sameScene(){
        // Owner, map/position, lead Pokémon and party count, excluding the time stamp.
        for(int i=8;i<HEADER;i+=8)if(latest.getLong(i)!=scratch.getLong(i))return false;
        return true;
    }
    @Override public int[] counts() throws IOException {
        ready=false;
        if(closed)return null;
        if(api.dex_bag(title,scratch,SIZE,null,0,0,0)!=1){
            since=-1;
            return null;
        }
        long now=scratch.getLong(0);
        if(since<0 || now<latest.getLong(0) || !sameScene())since=now;
        swap();
        if(now-since<STABLE_US)return null;
        short[] nativeCounts=latest.getShortArray(COUNTS,LIMIT);
        int[] result=new int[LIMIT];
        for(int i=0;i<result.length;i++){
            if(nativeCounts[i]<-1 || nativeCounts[i]>999)throw new IOException("Contagem inválida na mochila do 3DS.");
            result[i]=nativeCounts[i];
        }
        ready=true;
        return result;
    }
    @Override public boolean change(int id,int expected,int delta) throws IOException {
        if(!ready || closed || !BagWire.valid(id,expected,delta) || latest.getShort(COUNTS+id*2L)!=expected)
            return false;
        int result=api.dex_bag(title,scratch,SIZE,latest,id,expected,delta);
        if(result==1){
            // Keep the verified result for an immediate inverse if the checkpoint fails.
            swap();
            return true;
        }
        ready=false;
        if(result==-2)throw new IllegalStateException("O 3DS não confirmou a reversão da mochila.");
        if(result<0)throw new IOException("A mochila do 3DS não confirmou a mudança. Alteração revertida.");
        return false;
    }
    @Override public void close(){
        if(closed)return;
        closed=true;
        latest.close();
        scratch.close();
    }
}
