package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.util.*;
import com.sun.jna.Pointer;

/** Small, monotone Pokédex edits between frames. No changes to party, PC or story flags. */
final class DexFlags {
    record Scan(int species,boolean female,boolean shiny){
        int variant(){return (female?1:0)+(shiny?2:0);}
    }
    final GameProfile game;
    private final int caught,seen,copy1,copy2;
    private final int limit;
    private DexFlags(GameProfile game,int caught,int seen,int copy1,int copy2){
        this.game=game;this.caught=caught;this.seen=seen;this.copy1=copy1;this.copy2=copy2;
        limit=game.gen4()?493:game.ds()?649:386;
    }
    static DexFlags gba(GameProfile game,EmeraldLive.View view){
        int pc=view.address()-0x02000004;
        int trainer,world,one,two;
        switch(game){
            case EMERALD->{int shift=pc-0x29808;trainer=0x24a54+shift;world=0x25a00+shift;one=0x988;two=0x3b24;}
            case RUBY,SAPPHIRE->{trainer=0x24ea4;world=0x25734;one=0x938;two=0x3a8c;}
            case FIRERED,LEAFGREEN->{int shift=pc-0x29330;trainer=0x245a0+shift;world=0x25544+shift;one=0x5f8;two=0x3a18;}
            default->throw new IllegalArgumentException();
        }
        return new DexFlags(game,trainer+0x28,trainer+0x5c,world+one,world+two);
    }
    static DexFlags ds(GameProfile game,int owner,Pointer ram){
        int base=owner+switch(game){
            case HEARTGOLD,SOULSILVER->0x1254;case PLATINUM->0x12c0;
            case BLACK,WHITE->0x81fc;case BLACK2,WHITE2->0x7ffc;
            default->throw new IllegalArgumentException();
        };
        if(ram.getInt(base)!=0xbeefcafe)return null;
        return new DexFlags(game,base+(game.gen4()?4:8),base+(game.gen4()?0x44:0x5c),0,0);
    }
    int start(){return caught;}
    int length(){return seen-caught+(game.gen4()?64:game.ds()?4*84:49);}
    record Snapshot(BitSet known,BitSet owned){}
    Snapshot read(byte[] block){
        var result=new BitSet();
        var owned=new BitSet();
        for(int i=0;i<limit;i++){
            int at=i>>>3,mask=1<<(i&7);
            if((block[at]&mask)!=0){result.set(i+1);owned.set(i+1);}
            for(int n=0;n<(game.ds()&&!game.gen4()?4:1);n++){
                if((block[seen-caught+n*84+at]&mask)!=0)result.set(i+1);
            }
        }
        return new Snapshot(result,owned);
    }
    /** A scan records a sighting. Only the game may change capture flags.
     * Preserve the variant currently on display if one was already chosen. */
    Patch plan(Scan scan,Pointer ram)throws IOException{
        int id=scan.species();
        if(id<1||id>limit)throw new IOException("Espécie fora da Pokédex.");
        int byteNo=(id-1)>>>3,mask=1<<((id-1)&7);
        var patch=new Patch(ram);
        if(!game.ds()){
            patch.mark(seen+byteNo,mask);patch.mark(copy1+byteNo,mask);patch.mark(copy2+byteNo,mask);
        }else if(game.gen4()){
            if(scan.female() && (ram.getByte(seen+byteNo)&mask)==0){
                patch.mark(seen+64+byteNo,mask);patch.mark(seen+128+byteNo,mask);
            }
            patch.mark(seen+byteNo,mask);
        }else{
            patch.mark(seen+84*scan.variant()+byteNo,mask);
            int show=seen+84*4+byteNo;
            boolean shown=false;
            for(int n=0;n<4;n++)shown|=(ram.getByte(show+n*84)&mask)!=0;
            if(!shown)patch.mark(show+84*scan.variant(),mask);
        }
        return patch;
    }
    static final class Patch {
        final Pointer ram;
        final int[] at=new int[4];
        final byte[] old=new byte[4],value=new byte[4];
        int count;
        Patch(Pointer ram){this.ram=ram;}
        private void mark(int addr,int mask){
            byte prev=ram.getByte(addr);
            if((prev&mask)!=0)return;
            at[count]=addr;old[count]=prev;value[count++]=(byte)(prev|mask);
        }
        void verify()throws IOException{
            for(int i=0;i<count;i++)if(ram.getByte(at[i])!=value[i])throw new IOException("Pokédex não confirmada.");
        }
        void apply()throws IOException{
            for(int i=0;i<count;i++)if(ram.getByte(at[i])!=old[i])throw new IOException("Pokédex mudou.");
            for(int i=0;i<count;i++)ram.setByte(at[i],value[i]);
            verify();
        }
        void revert(){for(int i=0;i<count;i++)ram.setByte(at[i],old[i]);}
    }
}
