package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

final class BagSessions {
    static boolean started(Path root,UUID player,GameProfile game){
        if(CobbleverseClient.bagPort(game)!=null)return true;
        try{
            if(game.ctr!=null){
                if(!game.ctr.hasLink(root)||!game.ctr.installed(root))return false;
                var folder=game.ctr.folder(root,player);
                return Files.isRegularFile(folder.resolve("updated.cv"),NOFOLLOW_LINKS);
            }
            var folder=game.folder(root,player);
            return Files.isRegularFile(root.resolve("roms").resolve(game.fileName),NOFOLLOW_LINKS)
                    &&Files.isRegularFile(folder.resolve("current.cv"),NOFOLLOW_LINKS);
        }catch(IOException|InvalidPathException ex){return false;}
    }
    static BagAccess open(Path root,UUID player,GameProfile game){
        if(CobbleverseClient.switching||!started(root,player,game))return null;
        return new BagAccess(new BagLedger(root,player,game),()->{
            var current=CobbleverseClient.bagPort(game);
            if(current!=null)return connection(current,null);
            // This private worker never selects a campaign, changes the team or touches the camera.
            var ds=new DsSession(root,player,game,game.ctr,true,true);
            try{
                long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(100);
                while(ds.live()&&!ds.ready()&&System.nanoTime()<end)Thread.sleep(30);
                if(!ds.live()||!ds.ready())throw new IOException("A partida não pôde ser retomada.");
                return connection(new BagWire(ds.bridge,ds::live),ds);
            }catch(Exception e){ds.shutdown();throw e;}
        });
    }
    private static BagAccess.Connection connection(BagPort access,DsSession own){
        return new BagAccess.Connection(){
            public BagPort port(){return access;}
            public void close(){if(own!=null)own.shutdown();}
        };
    }
}
