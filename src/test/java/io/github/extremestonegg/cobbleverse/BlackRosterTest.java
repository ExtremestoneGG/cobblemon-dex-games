package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static io.github.extremestonegg.cobbleverse.EmeraldLive.*;
import static io.github.extremestonegg.cobbleverse.EmeraldAttributes.*;

/** Run via tools/test-black.ps1. No game, emulator, world or personal progress required. */
public final class BlackRosterTest {
    private static CampaignPokemon member(EmeraldSave.Tables t,byte[] trainer,int species)throws Exception{
        var id=new UUID(867,1000+species);
        return BlackRoster.create(new EmeraldMember.Native(id,species,5,135,0,false,14,70,777,0,
                new int[]{33,900},""),trainer,t,0);
    }
    private static void expect(boolean yes){if(!yes)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        Path root=Path.of(args[0]);
        Files.createDirectories(root.resolve("ds/runtime"));
        for(var game:GameProfile.DS)try(var c=new BlackCodec(root,game)){
            var t=new EmeraldSave.Tables(game,c);
            int last=game.boxCount()*30+5;
            int version=switch(game){case BLACK->21;case WHITE->20;case BLACK2->23;case WHITE2->22;
                case HEARTGOLD->7;case SOULSILVER->8;case PLATINUM->12;default->throw new AssertionError();};
            expect(t.base[1][0]==45 && t.base[1][4]==65 && t.types[1][0]==11 && t.types[1][1]==3);
            byte[] trainer=new byte[BlackRoster.TRAINER];
            le(trainer).putChar(0,'T').putShort(2,(short)-1).putInt(16,128864).put(26,(byte)2).put(27,(byte)version);
            var a=member(t,trainer,game.gen4()?1:495);
            var b=member(t,trainer,game.gen4()?7:501);
            var empty=new View(0,new byte[game.partyBytes()],new byte[game.pcBytes()],trainer);
            byte[] unused=c.convert(new byte[c.recordBytes],true,false);
            for(int i=0;i<last-5;i++)System.arraycopy(unused,0,empty.boxes(),i*136,136);
            var first=new Edit(a.source(),0,5,135,a.boxed());
            var second=new Edit(b.source(),1,5,135,b.boxed());
            var view=BlackRoster.plan(empty,t,List.of(first,second),List.of());
            var old=BlackRoster.read(view,t);
            var p=old.getFirst();
            expect(p.dex()==a.dex() && p.ball()==4 && p.level()==5 && p.hp()==p.maxHp());
            expect(p.moves()[1]>0 && p.moves()[1]<560);
            var v=EmeraldAttributes.read(p,t);
            v[LEVEL]=7;v[STATUS]=8;v[HP]=11;v[MOVE+2]=skill(22,9,0);
            var change=new Edit(p.source(),0,7,0,null,BlackRoster.patch(p,t,v,"Treino",new UUID(1,5)));
            var keep=new Edit(b.source(),1,5,135);
            var updated=BlackRoster.plan(view,t,List.of(change,keep),old);
            var current=BlackRoster.read(updated,t);
            var z=current.getFirst();
            expect(z.hp()==11 && z.status()==8 && z.level()==7 && z.nickname().equals("Treino") && z.moves()[2]==22);
            var move=new Edit(p.source(),last,7,z.experience());
            var boxed=BlackRoster.plan(updated,t,List.of(move,keep.at(0)),current);
            var after=BlackRoster.read(boxed,t);
            expect(after.size()==2 && after.get(1).slot()==last && after.get(0).dex()==b.dex());
            var back=BlackRoster.plan(boxed,t,List.of(move.at(1),keep.at(0)),after);
            expect(Arrays.equals(view.boxes(),back.boxes()));
            expect(BlackRoster.read(back,t).get(1).source().equals(p.source()));
            try{BlackRoster.plan(updated,t,List.of(change,keep.at(0)),current);throw new AssertionError();}
            catch(IOException expected){expect(expected.getMessage().contains("Conflito"));}
            try{BlackRoster.plan(updated,t,List.of(change.at(6),keep.at(7)),current);throw new AssertionError();}
            catch(IOException expected){expect(expected.getMessage().contains("integrante"));}
            System.out.println(game.title()+" OK | atributos, golpe adaptado, box "+game.boxCount()+", identidade e conflitos");
        }
    }
}
