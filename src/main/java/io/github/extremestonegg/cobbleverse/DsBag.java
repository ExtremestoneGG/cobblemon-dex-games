package io.github.extremestonegg.cobbleverse;

import com.sun.jna.Pointer;
import java.io.IOException;
import java.util.Arrays;

/** Native Gen IV/V bag, used only on the DS worker between two frames. */
final class DsBag implements BagPort {
    private record Pocket(int start,int slots) {
        int end(){return start+slots*4;}
    }
    private record Snapshot(int address,byte[] data,int[] counts) {}

    private final DsCore core;
    private final GameProfile game;
    private final int fromDex,bytes;
    private final Pocket[] pockets;
    private final Pocket[] byItem=new Pocket[LIMIT];
    private final Pocket berries;

    DsBag(DsCore core,GameProfile profile) {
        this.core=core;
        this.game=profile;
        if(!profile.ds())throw new IllegalArgumentException("Perfil de mochila inválido.");
        // Inventory offsets relative to DexFlags.start() (the caught bitset), not
        // absolute RAM addresses. Platinum can relocate both blocks at startup.
        // Pocket layouts follow PKHeX.Core PlayerBag4Pt/4HGSS and PlayerBag5BW/5B2W2.
        boolean pt=profile==GameProfile.PLATINUM;
        boolean johto=profile==GameProfile.HEARTGOLD || profile==GameProfile.SOULSILVER;
        if(pt || johto){
            fromDex=pt?0xcfc:0xc78;
            var items=new Pocket(0,165);
            var medicine=new Pocket(pt?0x51c:0x520,40);
            berries=new Pocket(pt?0x5bc:0x5c0,64);
            var balls=new Pocket(pt?0x6bc:0x6c0,pt?15:24);
            var battle=new Pocket(pt?0x6f8:0x720,13);
            pockets=new Pocket[]{items,medicine,berries,balls,battle};
            bytes=battle.end();
            allow(balls,1,4,6,15);
            if(johto)allow(balls,492,498);
            allow(medicine,17,54);
            allow(battle,55,67);
            allow(items,68,112,135,136,213,327);
        }else{
            fromDex=profile==GameProfile.BLACK || profile==GameProfile.WHITE?0x9208:0x9008;
            var items=new Pocket(0,310);
            var medicine=new Pocket(0x7d8,48);
            berries=new Pocket(0x898,64);
            pockets=new Pocket[]{items,medicine,berries};
            bytes=berries.end();
            // Gen V stores balls with ordinary items. No Safari, Cherish, Dream
            // or Apricorn balls, mail, TMs, key items or unreleased scarves.
            allow(items,1,4,6,15,55,112,116,119,135,136,213,259,265,327,
                    537,564,571,573,575,575,577,577,580,590);
            allow(medicine,17,54,134,134,504,504,565,570,591,591);
        }
        allow(berries,149,212);
    }

    private void allow(Pocket pocket,int... ranges){
        for(int i=0;i<ranges.length;i+=2)Arrays.fill(byItem,ranges[i],ranges[i+1]+1,pocket);
    }

    private int address(Pointer ram){
        var dex=new BlackMemory(ram,game).dex();
        return dex==null?-1:dex.start()-fromDex;
    }

    private static int word(byte[] data,int pos){
        return (data[pos]&255) | ((data[pos+1]&255)<<8);
    }
    private static void word(byte[] data,int pos,int value){
        data[pos]=(byte)value;
        data[pos+1]=(byte)(value>>>8);
    }

    private Snapshot read(Pointer ram){
        int base=address(ram);
        if(base<0 || base>0x400000-bytes)return null;
        byte[] data=ram.getByteArray(base,bytes);
        int[] result=new int[LIMIT];
        for(int i=0;i<LIMIT;i++)if(byItem[i]==null)result[i]=-1;
        for(var pocket:pockets){
            boolean empty=false;
            for(int p=pocket.start();p<pocket.end();p+=4){
                int id=word(data,p),quantity=word(data,p+2);
                if(id==0 && quantity==0){empty=true;continue;}
                // A gap or duplicate can indicate an in-progress native reordering.
                if(empty || id<=0 || id>=LIMIT || quantity<1 || quantity>999)return null;
                if(byItem[id]==null)continue;
                if(byItem[id]!=pocket || result[id]!=0)return null;
                result[id]=quantity;
            }
        }
        return new Snapshot(base,data,result);
    }

    @Override public int[] counts()throws IOException{
        var snapshot=read(core.systemRam());
        return snapshot==null?null:snapshot.counts();
    }

    @Override public boolean change(int id,int expected,int delta)throws IOException{
        long next=(long)expected+delta;
        if(id<=0 || id>=LIMIT || byItem[id]==null || expected<0 || expected>999
                || delta==0 || next<0 || next>999)return false;
        var ram=core.systemRam();
        var before=read(ram);
        if(before==null || before.counts()[id]!=expected)return false;
        var pocket=byItem[id];
        byte[] data=before.data().clone();
        int pos=pocket.start();
        while(pos<pocket.end() && word(data,pos)!=0 && word(data,pos)!=id)pos+=4;
        if(pos==pocket.end())return false;
        int end=pos+4;
        if(next==0){
            while(end<pocket.end() && word(data,end)!=0)end+=4;
            System.arraycopy(data,pos+4,data,pos,end-pos-4);
            Arrays.fill(data,end-4,end,(byte)0);
        }else{
            // Berries are displayed in numerical order in the Gen IV bag.
            if(game.gen4() && pocket==berries && expected==0){
                while(pos>pocket.start() && word(data,pos-4)>id)pos-=4;
                System.arraycopy(data,pos,data,pos+4,end-pos-4);
            }
            word(data,pos,id);
            word(data,pos+2,(int)next);
        }
        int base=before.address();
        if(address(ram)!=base || !Arrays.equals(before.data(),ram.getByteArray(base,bytes)))return false;
        boolean verified=false;
        try{
            ram.write(base+pos,data,pos,end-pos);
            var after=read(ram);
            verified=after!=null && after.address()==base && after.counts()[id]==next
                    && Arrays.equals(data,after.data());
            return verified;
        }finally{
            if(!verified){
                ram.write(base+pos,before.data(),pos,end-pos);
                if(!Arrays.equals(before.data(),ram.getByteArray(base,bytes)))
                    throw new IOException("O DS não confirmou a restauração da mochila.");
            }
        }
    }
}
