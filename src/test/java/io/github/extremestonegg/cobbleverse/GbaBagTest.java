package io.github.extremestonegg.cobbleverse;

import java.nio.file.*;
import java.util.*;

/** Layout checks need no ROM. Native runs must use an explicitly marked disposable QA profile. */
public final class GbaBagTest {
    private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    private static void layout(GameProfile game)throws Exception{
        int shift=game.english()?0:0x7c;
        int storage=game.english()?0x300a0:game.kanto()?0x29330:0x29808;
        var v=new EmeraldLive.View(0x02000004+storage+shift,new byte[603],new byte[33600]);
        var snapshot=GbaBag.capture(game,v,(at,n)->new byte[n]);
        check(snapshot!=null,"shifted profile");
        check(snapshot.items().length==(game.kanto()?168:game.english()?80:120),"items");
        check(snapshot.balls().length==(game.kanto()?52:64),"balls");
        check(snapshot.itemsAt()+snapshot.items().length<=snapshot.ballsAt(),"isolated pockets");
        check(snapshot.ballsAt()+snapshot.balls().length<storage,"isolated boxes");
        var changed=snapshot.balls().clone();changed[0]=1;
        check(!snapshot.same(snapshot.changed(true,changed)),"stale");
        var moved=new EmeraldLive.View(v.address()+1,v.party(),v.boxes());
        check(GbaBag.capture(game,moved,(at,n)->{throw new AssertionError("bad shift");})==null,"bad ptr");
        check(GbaBag.capture(game,null,(at,n)->{throw new AssertionError("map busy");})==null,"busy");
    }
    private static GameRuntime open(Path root,UUID owner,GameProfile game)throws Exception{
        return game.legacy(root,owner)?Gen3Runtime.open(root,owner):MgbaRuntime.open(root,owner,game);
    }
    public static void main(String[] args)throws Exception{
        for(var g:GameProfile.GBA)layout(g);
        if(args.length==0){System.out.println("GBA bag layouts OK");return;}
        var root=Path.of(args[0]).toRealPath();
        if(!Files.isRegularFile(root.resolve(".disposable-gba-bag-test")))throw new IllegalArgumentException("QA copies only");
        var owner=UUID.fromString(args[1]);
        var game=GameProfile.valueOf(args[2]);
        int[] initial;
        EmeraldLive.View team;
        try(var core=open(root,owner,game);var bag=new GbaBag(core,game)){
            initial=bag.counts();team=core.roster();
            if(initial==null)throw new AssertionError("no bag, free field="+(team!=null)+" frame="+core.frame());
            check(initial.length==1024&&initial[5]<0&&initial[0]<0&&initial[68]>=0,"ID whitelist");
            check(!bag.change(5,0,1)&&!bag.change(4,initial[4]+1,1),"rejected stale or special");
            check(!bag.change(4,initial[4],-initial[4]-1)&&!bag.change(4,initial[4],Integer.MAX_VALUE),"range");
            int ceiling=game.kanto()?999:99;
            int[] held=initial.clone();
            for(int id:new int[]{4,68,13,22}){
                int add=initial[id]>=ceiling?-1:1;
                check(bag.change(id,held[id],add),"add "+id);
                check(!bag.change(id,held[id],add),"replay "+id);
                held[id]+=add;
                check(Arrays.equals(held,bag.counts()),"count "+id);
            }
            check(team.same(core.roster()),"team");
            System.out.printf("%s %s %d -> %d / %d -> %d%n",game,core.getClass().getSimpleName(),initial[4],held[4],initial[68],held[68]);
        }
        try(var core=open(root,owner,game);var bag=new GbaBag(core,game)){
            var held=bag.counts();
            for(int id:new int[]{4,68,13,22}){
                check(Math.abs(held[id]-initial[id])==1,"resume");
                check(bag.change(id,held[id],initial[id]-held[id]),"remove "+id);
            }
            check(Arrays.equals(initial,bag.counts())&&team.same(core.roster()),"restored counts and team");
            System.out.println("PASS "+game+" round trip, resume, stale count, team and PC");
        }
    }
}
