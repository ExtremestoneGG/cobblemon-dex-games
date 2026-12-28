package io.github.extremestonegg.cobbleverse;

import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import static io.github.extremestonegg.cobbleverse.DsBridge.*;

/** An inactive cartridge gets its own mGBA instance. Never open a second writer for the same save. */
public final class BagGbaWorker {
    public static void main(String[] args)throws Exception{
        Path root=Path.of(args[0]);
        var player=UUID.fromString(args[1]);
        var parent=ProcessHandle.of(Long.parseLong(args[2])).orElseThrow();
        var game=GameProfile.valueOf(args[4]);
        var bridge=new DsBridge(Path.of(args[3]),false,game);
        try(var core=game.legacy(root,player)?Gen3Runtime.open(root,player):MgbaRuntime.open(root,player,game);
            var bag=new GbaBag(core,game)){
            bridge.set(STATE,1);
            while(bridge.get(MODE)!=STOP && parent.isAlive()){
                BagWire.poll(bridge,bag,()->{});
                LockSupport.parkNanos(12_000_000L);
            }
        }catch(Throwable e){bridge.set(STATE,-1);throw e;}
        bridge.set(STATE,3);
    }
}
