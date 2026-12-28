package io.github.extremestonegg.cobbleverse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;

/** Optional, one headless process per DS game. Uses only private copies of QA data. */
public final class DsBagLiveTest {
    private static void check(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
    }

    private static void verify(Path root,Path dir,GameProfile game)throws Exception{
        try(var core=new DsCore(root,dir,1,game)){
            var bag=new DsBag(core,game);
            var progress=new DsProgress(dir,game);
            check(bag.counts()==null && !bag.change(4,0,1),"Accepted title screen");
            progress.load(core);
            core.step(0,-1,false);
            var initial=bag.counts();
            check(initial!=null && initial.length==1024,"Need a free-map QA checkpoint");
            boolean johto=game==GameProfile.HEARTGOLD || game==GameProfile.SOULSILVER;
            check(initial[0]==-1 && initial[5]==-1 && initial[16]==-1 && initial[437]==-1 &&
                    initial[576]==-1 && (initial[492]>=0)==johto,"Incompatible item catalog");
            var ram=core.systemRam();
            byte[] original=ram.getByteArray(0,4<<20);
            check(!bag.change(-1,0,1) && !bag.change(1024,0,1) && !bag.change(437,0,1)
                    && !bag.change(4,initial[4],Integer.MAX_VALUE) && !bag.change(4,initial[4],Integer.MIN_VALUE)
                    && !bag.change(4,initial[4],-initial[4]-1),"Invalid edit accepted");
            for(int id:new int[]{4,50,1,17,55,80,149,212,213,johto?498:15}){
                int count=initial[id];
                check(count>=0 && count<999,"Expected a non-full item stack");
                check(bag.change(id,count,999-count) && bag.counts()[id]==999,"Insert "+id);
                check(!bag.change(id,count,1) && !bag.change(id,999,1),"Stale or overflowing stack "+id);
                check(bag.change(id,999,count-999) && Arrays.equals(initial,bag.counts()),"Remove "+id);
            }
            // Exercise all common medicines together. Removing the middle stack must
            // compact its pocket without changing the adjacent quantities or IDs.
            int[] medicines=initial.clone();
            for(int id=17;id<=54;id++){
                int delta=id-15;
                check(bag.change(id,initial[id],delta),"Medicine insert "+id);
                medicines[id]+=delta;
            }
            check(Arrays.equals(medicines,bag.counts()),"Medicine pocket mismatch");
            check(initial[26]==0 && bag.change(26,medicines[26],-medicines[26]),"Remove Super Potion");
            medicines[26]=0;
            check(Arrays.equals(medicines,bag.counts()),"Compaction changed other medicines");
            for(int id=17;id<=54;id++)if(id!=26)
                check(bag.change(id,medicines[id],initial[id]-medicines[id]),"Medicine return "+id);
            check(Arrays.equals(original,ram.getByteArray(0,4<<20)),"Round trip touched unrelated memory");
            check(initial[4]<=992 && initial[50]<=996,"Expected spare space for balls and candy");
            check(bag.change(4,initial[4],7) && bag.change(50,initial[50],3),"Add test supplies");
            int[] expected=initial.clone();
            expected[4]+=7;
            expected[50]+=3;
            for(int i=0;i<12;i++)core.step(0,-1,false);
            check(Arrays.equals(expected,bag.counts()),"Lost edits after advancing emulation");
            progress.save(core);
            check(bag.change(4,expected[4],-7) && bag.change(50,expected[50],-3),"Remove test supplies");
            check(Arrays.equals(initial,bag.counts()),"Wrong quantities after removal");
            progress.load(core);
            core.step(0,-1,false);
            check(Arrays.equals(expected,bag.counts()),"Lost items after restoring checkpoint");
            System.out.println("PASS "+game+" medicines=38 balls="+expected[4]+" candy="+expected[50]+
                    " available="+Arrays.stream(initial).filter(n->n>=0).count());
        }
    }

    public static void main(String[] args)throws Exception{
        if(args.length!=3)throw new IllegalArgumentException("Expected QA root, player UUID and DS game");
        Path fixtures=Path.of(args[0]);
        UUID player=UUID.fromString(args[1]);
        var game=GameProfile.valueOf(args[2]);
        var base=Files.createDirectories(Path.of(".gradle","box","ds-bag"));
        var root=Files.createTempDirectory(base,game.name()+"-");
        var dir=Files.createDirectory(root.resolve("state"));
        var source=DsCore.directory(fixtures,player,game);
        Files.copy(source.resolve("current.cv"),dir.resolve("current.cv"));
        var rom=Files.createDirectories(root.resolve("roms")).resolve(game.fileName);
        try{
            Files.copy(fixtures.resolve("roms").resolve(game.fileName),rom);
            verify(root,dir,game);
        }finally{
            Files.deleteIfExists(rom);
        }
    }
}
