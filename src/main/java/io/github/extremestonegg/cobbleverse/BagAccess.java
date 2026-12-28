package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.util.concurrent.*;
import static io.github.extremestonegg.cobbleverse.BagLedger.*;

/** Serialize open, read, commit and close. No native or filesystem wait on a render/server tick. */
final class BagAccess implements AutoCloseable {
    static final ExecutorService IO=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Dex Games - mochila").factory());
    interface Connection extends AutoCloseable {
        BagPort port();
        @Override void close();
    }
    private Connection connection;
    private boolean failed;
    private volatile boolean closed;
    private final BagLedger ledger;
    record Snapshot(int[] counts,Transfer transfer){}
    BagAccess(BagLedger ledger,Callable<Connection> start){
        this.ledger=ledger;
        IO.execute(()->{
            if(closed)return;
            try{connection=start.call();}
            catch(Exception|LinkageError ex){failed=true;log(ex);}
        });
    }
    private static void log(Throwable t){
        System.getLogger("DexGames").log(System.Logger.Level.WARNING,"Falha ao acessar a mochila",t);
    }
    CompletableFuture<Snapshot> read(){
        return CompletableFuture.supplyAsync(()->{
            if(closed||failed||connection==null)throw new CompletionException(new IOException("Sessão indisponível."));
            try{
                var t=ledger.current();
                if(t!=null&&t.settled.get()){ledger.clear(t);t=null;}
                var counts=connection.port().counts();
                if(t!=null)ledger.reconcile(t,counts);
                return new Snapshot(counts,t);
            }
            catch(IOException|RuntimeException ex){throw new CompletionException(ex);}
        },IO);
    }
    CompletableFuture<Void> change(Transfer t){
        return CompletableFuture.runAsync(()->{
            // Once queued, a reservation must be settled even if the menu closes.
            // The connection is released on this same serial executor after the write.
            if(failed||connection==null||!BagWire.valid(t.id,t.expected,t.delta)){
                t.decision=Decision.REFUSED;return;
            }
            try{ledger.begin(t);}
            catch(IOException|RuntimeException ex){t.decision=Decision.REFUSED;log(ex);return;}
            boolean accepted;
            try{accepted=connection.port().change(t.id,t.expected,t.delta);}
            catch(IOException|RuntimeException ex){
                log(ex);
                // An exception can follow a successful native save. A failed read
                // leaves the reservation in the profile for the next connection.
                try{ledger.reconcile(t,connection.port().counts());}
                catch(IOException|RuntimeException unavailable){log(unavailable);}
                return;
            }
            try{ledger.decide(t,accepted?Decision.ACCEPTED:Decision.REFUSED);}
            catch(IOException|RuntimeException ex){log(ex);}
        },IO);
    }
    void settled(Transfer t){
        IO.execute(()->{
            try{ledger.clear(t);}
            catch(IOException|RuntimeException ex){log(ex);}
        });
    }
    public void close(){
        closed=true;
        IO.execute(()->{if(connection!=null)connection.close();connection=null;});
    }
}
