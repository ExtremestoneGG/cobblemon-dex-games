package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;

/** SPSC channel independent of roster/scan traffic. Poll only between emulated frames. */
final class BagWire implements BagPort {
    static final int ONLY=DsBridge.OPTIONS+4,REQUEST=ONLY+4,ACK=REQUEST+4,RESULT=ACK+4,
        ITEM=RESULT+4,EXPECTED=ITEM+4,DELTA=EXPECTED+4,DATA=DELTA+4,END=DATA+4*LIMIT;
    private final DsBridge bridge;
    private final BooleanSupplier alive;

    BagWire(DsBridge bridge,BooleanSupplier alive){this.bridge=bridge;this.alive=alive;}
    static boolean requested(DsBridge b){return b.get(REQUEST)!=b.get(ACK);}
    static boolean writing(DsBridge b){return requested(b)&&b.get(ITEM)>0;}
    interface Commit { void save()throws IOException; }

    static boolean valid(int id,int expected,int delta){
        return id>0 && id<LIMIT && expected>=0 && expected<=999 && delta!=0 &&
                delta>=-64 && delta<=64 && expected+delta>=0 && expected+delta<=999;
    }
    static boolean apply(BagPort port,int id,int expected,int delta,Commit commit)throws IOException {
        if(!valid(id,expected,delta)||!port.change(id,expected,delta))return false;
        try{commit.save();return true;}
        catch(IOException|RuntimeException ex){
            boolean reverted=false;
            try{reverted=port.change(id,expected+delta,-delta);}
            catch(IOException|RuntimeException rollback){ex.addSuppressed(rollback);}
            if(!reverted)throw new IllegalStateException("O motor não confirmou a reversão da mochila.",ex);
            throw ex;
        }
    }
    static void poll(DsBridge bridge,BagPort bag,Commit save){
        int request=bridge.get(REQUEST);
        if(request==bridge.get(ACK))return;
        int result=0;
        try{
            int id=bridge.get(ITEM);
            if(bag==null)result=-1;
            else if(id==0){
                var counts=bag.counts();
                if(counts!=null&&counts.length==LIMIT){
                    for(int i=0;i<LIMIT;i++)bridge.set(DATA+4*i,counts[i]);
                    result=1;
                }
            }else if(apply(bag,id,bridge.get(EXPECTED),bridge.get(DELTA),save))result=1;
        }catch(IOException e){System.err.println("Mochila indisponível: "+e);result=-1;}
        // An unchecked rollback failure must stop the worker, not turn a
        // potentially invalid in-memory pocket into an acknowledged transfer.
        bridge.set(RESULT,result);bridge.set(ACK,request);
    }
    private boolean request(int id,int expected,int delta)throws IOException{
        if(!alive.getAsBoolean()||requested(bridge)){
            if(id>0)return false; // No write has been posted.
            throw new IOException("Sessão ocupada");
        }
        int seq=bridge.get(REQUEST)+1;
        bridge.set(ITEM,id);bridge.set(EXPECTED,expected);bridge.set(DELTA,delta);
        bridge.set(REQUEST,seq);
        long deadline=System.nanoTime()+10_000_000_000L;
        while(bridge.get(ACK)!=seq){
            if(!alive.getAsBoolean()||System.nanoTime()>deadline){
                if(bridge.get(ACK)==seq)break;
                // BagAccess keeps posted writes unresolved until it can reread this cartridge.
                throw new IOException("O jogo não confirmou a operação da mochila.");
            }
            LockSupport.parkNanos(3_000_000L);
        }
        if(bridge.get(RESULT)<0)throw new IOException("Confira o estado da partida.");
        return bridge.get(RESULT)==1;
    }
    public int[] counts()throws IOException{
        if(!request(0,0,0))return null;
        int[] out=new int[LIMIT];
        for(int i=0;i<LIMIT;i++)out[i]=bridge.get(DATA+4*i);
        return out;
    }
    public boolean change(int id,int expected,int delta)throws IOException{
        return valid(id,expected,delta)&&request(id,expected,delta);
    }
}
