package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import static io.github.extremestonegg.cobbleverse.BagLedger.*;

/** Headless fault injection. No Minecraft bootstrap, ROM, or player save. */
public final class BagLedgerTest {
    private static final UUID PLAYER=UUID.randomUUID();
    private static final int BALL=4;
    private static void check(boolean ok,String phase){if(!ok)throw new AssertionError(phase);}
    private static final class Port implements BagPort {
        int count=20,writes;
        boolean offline,loseAck,commit=true;
        @Override public int[] counts()throws IOException{
            if(offline)throw new IOException("Simulated unavailable worker");
            int[] values=new int[LIMIT];
            values[BALL]=count;
            return values;
        }
        @Override public boolean change(int id,int expected,int delta)throws IOException{
            writes++;
            if(id!=BALL||count!=expected)return false;
            if(commit)count+=delta;
            if(loseAck)throw new IOException("Simulated lost acknowledgement");
            return commit;
        }
    }
    private static Transfer request(int delta){
        return new Transfer(BALL,20,delta,3,"cobblemon:poke_ball");
    }
    private static BagAccess open(Path root,Port mock){
        return new BagAccess(new BagLedger(root,PLAYER,GameProfile.BLACK),()->new BagAccess.Connection(){
            public BagPort port(){return mock;}
            public void close(){}
        });
    }
    private static void drain()throws Exception{
        BagAccess.IO.submit(()->{}).get(5,TimeUnit.SECONDS);
    }
    private static void lostReply(Path root,int delta,boolean commit)throws Exception{
        var port=new Port();
        port.commit=commit;port.loseAck=true;
        var t=request(delta);
        try(var session=open(root,port)){
            session.change(t).get(5,TimeUnit.SECONDS);
            check(port.writes==1&&port.count==(commit?20+delta:20),"no replay");
            check(t.decision==(commit?Decision.ACCEPTED:Decision.REFUSED),"resolve from totals");
            check(t.deliver()==(commit==(delta<0)),"payout");
            t.settled.set(true);
            session.settled(t);
            check(session.read().get(5,TimeUnit.SECONDS).transfer()==null,"receipt removed");
        }
    }
    private static void reconnect(Path root)throws Exception{
        var port=new Port();
        port.loseAck=true;port.offline=true;
        var first=request(-8);
        try(var session=open(root,port)){
            session.change(first).get(5,TimeUnit.SECONDS);
            check(first.decision==Decision.UNCONFIRMED,"no speculative award");
        }
        drain();
        var ledger=new BagLedger(root,PLAYER,GameProfile.BLACK);
        check(ledger.current()==first,"shared instance on rapid reopen");
        check(new BagLedger(root,PLAYER,GameProfile.WHITE).current()==null,"cartridge isolation");
        check(new BagLedger(root,UUID.randomUUID(),GameProfile.BLACK).current()==null,"player isolation");
        // A separate QA directory emulates a fresh JVM with only the disk receipt.
        Path relative=Path.of("saves",PLAYER.toString(),"bag-transfers","BLACK.pending");
        Path restart=Files.createTempDirectory(root,"restart-");
        Files.createDirectories(restart.resolve(relative).getParent());
        Files.copy(root.resolve(relative),restart.resolve(relative));
        port.offline=false;port.count=15;
        try(var session=open(restart,port)){
            var recovered=session.read().get(5,TimeUnit.SECONDS).transfer();
            check(recovered!=null&&recovered!=first&&recovered.decision==Decision.UNCONFIRMED,"ambiguous total");
            check(recovered.reservedCount==3&&recovered.item.equals(first.item),"preserved inventory reference");
            var blocked=request(1);
            session.change(blocked).get(5,TimeUnit.SECONDS);
            check(blocked.decision==Decision.REFUSED&&port.writes==1,"unresolved write blocks retry");
            port.count=12;
            var resolved=session.read().get(5,TimeUnit.SECONDS).transfer();
            check(resolved==recovered&&resolved.deliver(),"recover exact payout");
            check(resolved.settled.compareAndSet(false,true)&&!resolved.settled.compareAndSet(false,true),"one payout");
            session.settled(resolved);
            drain();
            check(!Files.exists(restart.resolve(relative)),"receipt cleared after grant");
        }
        drain();
        ledger.clear(first);
    }
    private static void checkpoint()throws Exception{
        var port=new Port();
        check(!BagWire.apply(port,BALL,21,-3,()->{throw new AssertionError();}),"stale expected");
        try{
            BagWire.apply(port,BALL,20,-3,()->{throw new IOException("checkpoint");});
            throw new AssertionError("lost checkpoint ignored");
        }catch(IOException expected){
            check(port.count==20,"failed checkpoint rolled back");
        }
        try{
            BagWire.apply(port,BALL,20,-3,()->{
                port.loseAck=true;
                throw new IOException("checkpoint");
            });
            throw new AssertionError("unverified rollback ignored");
        }catch(IllegalStateException expected){
            check(expected.getCause().getSuppressed().length==1,"rollback failure reaches worker");
        }
    }
    public static void main(String[] args)throws Exception{
        Path scratch=Path.of(".gradle","box","bag-check");
        Path root=Files.createTempDirectory(Files.createDirectories(scratch),"ledger-");
        for(int delta:new int[]{-8,8})for(boolean commit:new boolean[]{true,false})lostReply(root,delta,commit);
        reconnect(root);
        checkpoint();
        drain();
        System.out.println("PASS lost ACK before/after commit, reconnect, isolation, single payout, checkpoint rollback");
    }
}
