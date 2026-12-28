package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.util.concurrent.locks.LockSupport;
import static io.github.extremestonegg.cobbleverse.DsBridge.*;
import static io.github.extremestonegg.cobbleverse.EmeraldLive.View;

/** Exactly one outstanding operation. No client tick waits for a DS frame. */
final class BlackPort implements RosterPort {
    private final DsSession session;
    private final DsBridge bridge;
    BlackPort(DsSession session){this.session=session;bridge=session.bridge;}
    public long frame(){return bridge.get(NUMBER);}
    private boolean exchange(int action)throws IOException{
        int n=bridge.get(REQUEST)+1;
        bridge.set(ACTION,action);bridge.set(REQUEST,n);
        return await(bridge,n,session::live);
    }
    // A shader compilation, an OS pause or a bag checkpoint can block retro_run for
    // several seconds. Only the link thread waits here. Keep the slot reserved until
    // its own acknowledgement, especially for a write that might already have landed.
    static boolean await(DsBridge bridge,int n,java.util.function.BooleanSupplier live)throws IOException{
        long slow=System.nanoTime()+250_000_000L;
        while(bridge.get(RESPONSE)!=n){
            if(!live.getAsBoolean()||Thread.currentThread().isInterrupted())return false;
            LockSupport.parkNanos(System.nanoTime()>=slow?20_000_000L:2_000_000L);
        }
        if(bridge.get(RESULT)<0)throw new IOException("O motor não confirmou a alteração da equipe.");
        return bridge.get(RESULT)==1;
    }
    public DexFlags.Snapshot dex(View at){return bridge.discoveries();}
    public boolean register(View at,DexFlags.Scan scan)throws IOException{
        if(!session.live())return false;
        bridge.roster(FIRST,at);
        bridge.set(DEX,scan.species() | scan.variant()<<16);
        return exchange(3);
    }
    public View roster()throws IOException{
        return session.ready() && exchange(1)?bridge.roster(FIRST):null;
    }
    public boolean applyRoster(View before,View after)throws IOException{
        if(!session.live())return false;
        bridge.roster(FIRST,before);bridge.roster(SECOND,after);
        return exchange(2);
    }
}
