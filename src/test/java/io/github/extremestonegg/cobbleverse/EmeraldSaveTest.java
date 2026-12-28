package io.github.extremestonegg.cobbleverse;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.UUID;
import java.io.IOException;
import static io.github.extremestonegg.cobbleverse.EmeraldAttributes.*;

/** Synthetic only. No trainer, save, ROM, or game assets needed in CI. */
public final class EmeraldSaveTest {
    private static ByteBuffer buffer(int size) {return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);}
    private static void check(boolean ok) {if(!ok)throw new AssertionError();}
    static void member(ByteBuffer data,int offset,int pid,boolean shiny) {
        int key=shiny?0:0x1234abcd;
        data.putInt(offset,pid).putInt(offset+4,pid^key).put(offset+19,(byte)2);
        var sub=buffer(48);
        // Synthetic records use G,A,E,M order (pid divisible by 24).
        sub.putShort(0,(short)25).putInt(4,125).put(9,(byte)70).put(24,(byte)30).putInt(40,1234567);
        int sum=0;
        for(int j=0;j<48;j+=2)sum+=Short.toUnsignedInt(sub.getShort(j));
        data.putShort(offset+28,(short)sum);
        for(int j=0;j<48;j+=4)data.putInt(offset+32+j,sub.getInt(j)^key);
    }
    private static void seal(ByteBuffer data,int base,int generation){
        for(int i=0;i<14;i++) {
            int s=base+i*4096;
            int sum=0;
            for(int j=0;j<0xf80;j+=4)sum+=data.getInt(s+j);
            data.putShort(s+0xff4,(short)i).putShort(s+0xff6,(short)(sum+(sum>>>16)))
                    .putInt(s+0xff8,0x08012025).putInt(s+0xffc,generation);
        }
    }
    static byte[] fixture() {
        var data=buffer(131072);
        data.put(4096+0x234,(byte)6);
        for(int j=0;j<6;j++){
            int offset=4096+0x238+j*100;
            member(data,offset,24*(j+1),j==1);
            data.put(offset+84,(byte)5);
        }
        // One boxed shiny spanning two sections. A second record duplicates the first party member.
        var storage=buffer(0x83d0);
        member(storage,4+49*80,24*7,true);
        member(storage,4+80,24,false);
        for(int i=0;i<9;i++)
            System.arraycopy(storage.array(),i*0xf80,data.array(),(5+i)*4096,Math.min(0xf80,storage.capacity()-i*0xf80));
        seal(data,0,10);
        return data.array();
    }
    public static void main(String[] args)throws Exception{
        var rom=buffer(16<<20);
        rom.putShort(0x31dc80+25*2,(short)25);
        rom.putShort(0x31dc80+2,(short)1);
        rom.put(0x3203cc+28+16,(byte)31);
        rom.put(0x31c898+12*33+4,(byte)35);
        for(int n=1;n<=100;n++)rom.putInt(0x31f72c+n*4,n*n*n);
        var tables=new EmeraldSave.Tables(rom.array());
        testLive(tables);
        testNative(tables);
        testChanges(tables);
        testAdapted(tables);
        byte[] bytes=fixture();
        byte[] original=bytes.clone();
        var first=EmeraldSave.read(bytes,tables);
        check(first.generation()==10 && first.members().size()==8 && first.skipped()==0);
        var members=first.members();
        UUID owner=UUID.randomUUID();
        check(members.get(0).identity("Emerald",owner).equals(members.get(6).identity("Emerald",owner)));
        check(!members.get(0).identity("Emerald",owner).equals(members.get(1).identity("Emerald",owner)));
        check(members.get(7).position()==49 && !members.get(7).party() && members.get(7).shiny());
        check(members.get(1).level()==5 && members.get(1).shiny() && !members.get(2).shiny());
        check(members.get(2).ivs()==1234567 && members.get(2).evs()==30 && Arrays.equals(bytes,original));
        var data=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        seal(data,14*4096,11);
        check(EmeraldSave.read(bytes,tables).members().isEmpty());
        data.put(14*4096,(byte)17);
        check(EmeraldSave.read(bytes,tables).generation()==10);
        data.put(4096+0x238+32,(byte)0);
        seal(data,0,12);
        check(EmeraldSave.read(bytes,tables).skipped()==1);
        bytes[0]=42;
        try{EmeraldSave.read(bytes,tables);throw new AssertionError();}catch(IOException expected){}
        System.out.println("Emerald: equipe, shiny, box, identidade, integridade e interrupção OK");
    }

    static EmeraldLive.View liveFixture() {
        var party=buffer(603);
        party.put(0,(byte)2);
        for(int i=0;i<2;i++){
            int o=3+i*100;
            member(party,o,24*(i+1),i==1);
            party.put(o+84,(byte)5).put(o+85,(byte)255).putShort(o+86,(short)15).putShort(o+88,(short)20);
        }
        var boxes=buffer(420*80);
        member(boxes,80,72,false);
        return new EmeraldLive.View(0x0202980c,party.array(),boxes.array());
    }

    static void testLive(EmeraldSave.Tables tables)throws Exception{
        var source=liveFixture();
        var a=EmeraldLive.read(source,tables);
        var saved=source.party().clone();
        var after=EmeraldLive.plan(source,tables,java.util.List.of(
                new EmeraldLive.Edit(a.get(0).source(),0,8,512),
                new EmeraldLive.Edit(a.get(1).source(),6,5,125),
                new EmeraldLive.Edit(a.get(2).source(),1,5,125)));
        var b=EmeraldLive.read(after,tables);
        check(b.get(0).level()==8 && b.get(0).experience()==512 && b.get(1).party() && b.get(2).shiny());
        check(b.get(1).source().equals(a.get(2).source()) && saved[0]==2 && Arrays.equals(source.party(),saved));
        try{EmeraldLive.plan(source,tables,java.util.List.of(
                new EmeraldLive.Edit(a.get(0).source(),0,5,125),
                new EmeraldLive.Edit(a.get(1).source(),0,5,125),
                new EmeraldLive.Edit(a.get(2).source(),1,5,125)));throw new AssertionError();}catch(IOException expected){}
    }

    static void testAdapted(EmeraldSave.Tables tables)throws Exception {
        tables.pp[45]=40;
        tables.pp[52]=25;
        tables.learnsets[1]=new int[]{512+33,512+45,3*512+52,34*512+73};
        int[] modern={450,33,550};
        var in=new EmeraldMember.Native(UUID.randomUUID(),1,5,125,1,false,1,70,100,0,modern,"");
        var out=EmeraldMember.encode(in,new byte[14],tables);
        check(Arrays.equals(modern,new int[]{450,33,550}));
        check(Arrays.equals(out.moves(),new int[]{52,33,45,0}));
        check(Arrays.equals(out.pp(),new int[]{25,35,40,0}));
        check(Arrays.equals(CampaignMoves.adapt(tables,1,5,modern,out.moves()),out.moves()));
        var old=out.boxed().clone();
        check(EmeraldMember.encode(in,new byte[14],tables).source().equals(out.source()));
        check(Arrays.equals(old,out.boxed()));
        tables.learnsets[1]=new int[]{10*512+33,12*512+52};
        check(Arrays.equals(CampaignMoves.adapt(tables,1,2,new int[]{450},null),new int[]{33,0,0,0}));
        System.out.println("Golpes modernos preservados e alternativas estáveis por nível OK");
    }

    static void testChanges(EmeraldSave.Tables tables)throws Exception{
        tables.pp[52]=25;
        tables.abilities[1]=new int[]{65,34};
        var uid=UUID.fromString("350a39e4-1ff8-47a6-8ba3-ff6015afdf6b");
        var nativeMon=new EmeraldMember.Native(uid,1,5,125,1,false,1,70,243,3,new int[]{33},"");
        var original=EmeraldMember.encode(nativeMon,new byte[14],tables);
        byte[] raw=original.boxed().clone();
        var values=read(original,tables);
        values[HP]=6;values[STATUS]=8;values[MOVE+1]=skill(52,21,2);
        values[ITEM]=139;values[MARKS]=5;values[BALL]=2;values[ABILITY]=34;
        values[FRIEND]=120;values[NATURE]=3;values[SHINY]=1;
        values[IV]=0x3fffffff;values[EV]=120;values[LEVEL]=6;values[XP]=216;
        var patch=patch(original,tables,values,"Teste",uid);
        check(!original.source().equals(patch.source()) && Arrays.equals(raw,original.boxed()));
        var base=liveFixture();
        var edits=new java.util.ArrayList<EmeraldLive.Edit>();
        for(var p:EmeraldLive.read(base,tables))edits.add(new EmeraldLive.Edit(p.source(),p.slot(),p.level(),p.experience()));
        edits.add(new EmeraldLive.Edit(original.source(),2,6,216,original.boxed(),patch));
        var withChanges=EmeraldLive.plan(base,tables,edits);
        var member=EmeraldLive.read(withChanges,tables).get(2);
        check(Arrays.equals(read(member,tables),values) && member.nickname().equals("Teste"));
        values[HP]=FULL;values[STATUS]=0;values[ITEM]=0;
        var healed=patch(member,tables,values,"Teste",uid);
        edits.set(3,new EmeraldLive.Edit(member.source(),2,6,216,null,healed));
        var restored=EmeraldLive.read(EmeraldLive.plan(withChanges,tables,edits),tables).get(2);
        check(restored.hp()==restored.maxHp() && restored.status()==0 && restored.held()==0);
        check(Arrays.equals(read(restored,tables),values) && restored.source().equals(member.source()));
        check(ailment(0x480)==128 && ailment(5)==1);
        values[MOVE]=skill(400,10,0);
        try{patch(restored,tables,values,"Teste",uid);throw new AssertionError();}catch(IOException expected){}
        System.out.println("Atributos, identidade, HP, veneno, golpes, PP, itens, bola, habilidade e marcações OK");
    }

    static void testNative(EmeraldSave.Tables tables)throws Exception{
        var view=liveFixture();
        var initial=EmeraldLive.read(view,tables);
        var edits=new java.util.ArrayList<EmeraldLive.Edit>();
        for(var p:initial)edits.add(new EmeraldLive.Edit(p.source(),p.slot(),p.level(),p.experience()));
        byte[] trainer=new byte[14];
        EmeraldLive.le(trainer).putInt(10,0x67451234);
        var uuid=UUID.fromString("1582da8e-8316-4000-8a64-024349e06b42");
        for(int n=0;n<25;n++){
            var nativeMon=new EmeraldMember.Native(uuid,1,5,125,n%2,n%3==0,n,80,2345,1,new int[]{33},"Teste");
            var p=EmeraldMember.encode(nativeMon,trainer,tables);
            check(p.nickname().equals("Teste") && p.moves()[0]==33 && p.pp()[0]==35);
            check(p.nature()==n && p.gender()==n%2 && p.shiny()==(n%3==0));
            check(EmeraldMember.encode(nativeMon,trainer,tables).source().equals(p.source()));
        }
        for(int branch:new int[]{266,268})for(boolean shiny:new boolean[]{false,true}){
            var worm=new EmeraldMember.Native(uuid,265,2,8,1,shiny,3,70,0,0,new int[]{33},"");
            int pid=EmeraldMember.personality(worm,0x67451234,127,branch);
            check(EmeraldMember.cocoon(pid)==branch && Integer.remainderUnsigned(pid,25)==3);
        }
        var deposited=initial.get(1);
        edits.set(1,new EmeraldLive.Edit(deposited.source(),-1,5,125));
        var parked=EmeraldLive.plan(view,tables,edits);
        check(EmeraldLive.read(parked,tables).size()==2);
        edits.set(1,new EmeraldLive.Edit(deposited.source(),1,6,216,deposited.boxed()));
        var back=EmeraldLive.read(EmeraldLive.plan(parked,tables,edits),tables).get(1);
        check(back.source().equals(deposited.source()) && back.shiny() && back.level()==6);
        try{
            EmeraldMember.encode(new EmeraldMember.Native(uuid,500,5,125,0,false,0,80,0,0,new int[]{33},""),trainer,tables);
            throw new AssertionError();
        }catch(IOException expected){}
        System.out.println("PC comum, volta pelo mesmo ID, gênero, naturezas, shiny e bloqueio de espécie OK");
    }
}
