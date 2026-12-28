package io.github.extremestonegg.cobbleverse;

import java.nio.file.*;
import static io.github.extremestonegg.cobbleverse.DsBridge.*;

/** Regression for a slow first field load after the Moon introduction. No native game data. */
final class CtrLinkDelayProbe {
    public static void main(String[] args)throws Exception{
        Path file=Files.createTempFile("dexgames-delay-", ".tmp");
        file.toFile().deleteOnExit();
        var bridge=new DsBridge(file,true,GameProfile.CTR_MOON);
        bridge.set(REQUEST,1);
        var worker=Thread.ofPlatform().start(()->{
            try{Thread.sleep(5300);}catch(InterruptedException interrupted){return;}
            bridge.set(RESULT,1);
            bridge.set(RESPONSE,1);
        });
        if(!BlackPort.await(bridge,1,()->true)||bridge.get(REQUEST)!=1)throw new AssertionError("slow read");
        worker.join();
        bridge.set(REQUEST,2);
        bridge.set(RESPONSE,2);
        if(!BlackPort.await(bridge,2,()->true))throw new AssertionError("next request");
        bridge.set(REQUEST,3);
        if(BlackPort.await(bridge,3,()->false))throw new AssertionError("closed session");
        System.out.println("PASS slow acknowledgement, next request and shutdown");
    }
}
