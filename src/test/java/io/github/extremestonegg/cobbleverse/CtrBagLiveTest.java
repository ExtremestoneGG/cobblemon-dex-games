package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Explicit opt-in only. Use a disposable local profile, never an installed game directory. */
public final class CtrBagLiveTest {
    private static void check(boolean condition,String phase){
        if(!condition)throw new AssertionError(phase);
    }
    private static void step(CtrCore core,int n){
        for(int i=0;i<n;i++)core.step(0,-1,false);
    }
    public static void main(String[] args)throws Exception{
        Path root=Path.of(args[0]).toRealPath();
        CtrGame game=CtrGame.valueOf(args[1]);
        if(!Files.isRegularFile(root.resolve(".dexgames-disposable"),LinkOption.NOFOLLOW_LINKS)||
                Files.exists(root.resolve("3ds/profiles.path")))throw new IOException("Perfil de teste isolado obrigatório.");
        Path folder=root.resolve(game.name());
        Path file=CtrGame.nativeFile(folder,game);
        byte[] saved=Files.readAllBytes(file);
        try(var core=new CtrCore(root,folder,game,args[2]);var bag=new CtrBag(root,game);
            var other=new CtrBag(root,game);var party=new CtrRoster(root,game)){
            check(bag.counts()==null&&!bag.change(4,0,1),"cold start");
            int frames=args.length>3?Integer.parseInt(args[3]):1551;
            for(int i=0;i<frames;i++)core.step(i>210&&i%63<7?1:0,-1,false);
            int[] initial=null;
            for(int i=0;i<10&&initial==null;i++){
                step(core,18);initial=bag.counts();other.counts();
            }
            check(initial!=null&&initial.length==1024,"stable scene");
            var team=Objects.requireNonNull(party.read());
            check(initial[0]==-1 && initial[5]==-1 && initial[16]==-1 && !bag.change(5,0,1),"unavailable");
            check((initial[851]>=0)==(game.species>721),"generation");
            for(int item:new int[]{4,50,17,149}){
                int old=initial[item], delta=old==999?-1:1;
                check(old>=0&&old<=999 && !bag.change(item,old,0) && !bag.change(item,old,65),"limits");
                check(!bag.change(item,old+1,delta),"stale count");
                check(bag.change(item,old,delta),"write "+item+" from "+old);
                check(!other.change(item,old,delta),"stale snapshot");
                check(!bag.change(item,old,delta),"stale update");
                step(core,4);
                var changed=bag.counts();
                check(changed!=null&&changed[item]==old+delta,"read "+item);
                changed[item]=old;
                check(Arrays.equals(initial,changed),"unrelated stack");
                check(bag.change(item,old+delta,-delta),"undo "+item);
                check(Arrays.equals(initial,bag.counts()),"restored "+item);
                other.counts();
            }
            int ball=initial[4];
            try{
                BagWire.apply(bag,4,ball,ball==999?-1:1,()->{throw new IOException("simulated checkpoint failure");});
                throw new AssertionError("simulated failure ignored");
            }catch(IOException expected){check(expected.getMessage().startsWith("simulated"),"unexpected exception");}
            check(Arrays.equals(initial,bag.counts()),"checkpoint compensation");
            check(team.same(party.read()),"unexpected party/PC change");
            System.out.printf("PASS %s nativeBall=%d candy=%d potion=%d berry=%d supported=%d%n",
                    game,ball,initial[50],initial[17],initial[149],Arrays.stream(initial).filter(v->v>=0).count());
        }
        check(Arrays.equals(saved,Files.readAllBytes(file)),"unexpected save file change");
    }
}
