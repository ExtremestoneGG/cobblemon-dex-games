package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

/** Mailbox for the GBA worker in this JVM. Both sides can close without blocking a game tick. */
final class BagQueue implements BagPort {
    private record Request(int id,int expected,int delta,CompletableFuture<int[]> done){}
    private final AtomicReference<Request> message=new AtomicReference<>();
    private volatile boolean closed;
    int[] request(int id,int expected,int delta)throws IOException{
        var r=new Request(id,expected,delta,new CompletableFuture<>());
        if(!message.compareAndSet(null,r))throw new IOException("Mochila ocupada");
        if(closed)close();
        try{return r.done.join();}
        catch(CompletionException e){throw new IOException("Partida indisponível",e.getCause());}
    }
    public int[] counts()throws IOException{return request(0,0,0);}
    public boolean change(int id,int expected,int delta)throws IOException{
        return BagWire.valid(id,expected,delta)&&request(id,expected,delta)!=null;
    }
    void poll(BagPort bag){
        Request r=message.getAndSet(null);
        if(r==null)return;
        try{
            r.done.complete(r.id==0?bag.counts():bag.change(r.id,r.expected,r.delta)?new int[0]:null);
        }catch(Exception e){r.done.completeExceptionally(e);}
    }
    void close(){
        closed=true;
        Request r=message.getAndSet(null);
        if(r!=null)r.done.completeExceptionally(new IOException("Partida encerrada"));
    }
}
