package io.github.extremestonegg.cobbleverse;

import com.sun.jna.Pointer;
import java.io.IOException;
import java.util.Arrays;
import java.util.BitSet;
import static io.github.extremestonegg.cobbleverse.EmeraldLive.View;

/** Per-edition addresses for verified ROMs. Access only between frames on the worker. */
final class BlackMemory {
    static final int PARTY=0x2349b0; // Stable logical identifier on the bridge, never an address supplied by a client.
    private record Map(int party,int pc,int owner,int version,int mode,int task,int script){}
    private final Map initial;
    private Map m;
    private final Pointer ram;
    private final GameProfile game;
    BlackMemory(Pointer ram,GameProfile game){
        this.ram=ram;this.game=game;
        initial=m=switch(game){
            case BLACK->new Map(PARTY,0x21bfac,0x234fb0,21,0x216360,0x216418,0x24f764);
            case WHITE->new Map(0x2349d0,0x21bfcc,0x234fd0,20,0x216380,0x216438,0x24f784);
            case BLACK2->new Map(0x21e3e8,0x2059e4,0x21e9e8,23,0x1ffd54,0x1ffe0c,0x23b298);
            case WHITE2->new Map(0x21e428,0x205a24,0x21ea28,22,0x1ffd94,0x1ffe4c,0x23b2d8);
            case HEARTGOLD->new Map(0x27c288,0x28b8f4,0x27c258,7,0x2a01d8,0x2a01dc,0x26ede8);
            case SOULSILVER->new Map(0x27c318,0x28b984,0x27c2e8,8,0x2a0268,0x2a026c,0x26ee78);
            case PLATINUM->new Map(0x27e1c0,0x28b054,0x27e18c,12,0x29f8f8,0x29f8fc,0);
            default->throw new IllegalArgumentException("Perfil de memória indisponível");
        };
    }
    private boolean field(){
        if(ram==null)return false;
        if(game==GameProfile.PLATINUM && ram.getInt(m.mode)!=0x02000000+m.owner-0x7c){
            // SaveData and FieldSystem can move together at boot, including after a new game.
            // Accept only a complete matching self-pointer, edition and Pokédex signature.
            Map match=null;
            for(int d=-0x80;d<=0x80;d+=4){
                int owner=initial.owner+d,mode=initial.mode+d;
                if(ram.getInt(mode)!=0x02000000+owner-0x7c || ram.getByte(owner+28)!=initial.version
                        || ram.getByte(owner+25)!=2 || ram.getInt(owner+0x12c0)!=0xbeefcafe)continue;
                if(match!=null)return false;
                match=new Map(initial.party+d,initial.pc+d,owner,initial.version,mode,initial.task+d,0);
            }
            if(match==null)return false;
            m=match;
        }
        if(ram.getInt(m.task)!=0 || (m.script!=0 && ram.getInt(m.script)!=0)
                || ram.getInt(m.party-4)!=6 || ram.getInt(m.party)<1 || ram.getInt(m.party)>6
                || ram.getShort(m.owner)==0 || ram.getShort(m.owner)==-1)return false;
        if(game.gen4()){
            int base=m.owner-(game==GameProfile.PLATINUM?0x7c:0x74);
            return (game!=GameProfile.PLATINUM || ram.getInt(m.owner+0x12c0)==0xbeefcafe)
                    && ram.getInt(m.mode)==0x02000000+base && ram.getInt(m.mode-8)!=0
                    && ram.getByte(m.owner+28)==m.version && ram.getByte(m.owner+25)==2;
        }
        return ram.getInt(m.mode)==2 && ram.getInt(m.mode+4)==0x02000000+m.mode-4
                && ram.getByte(m.owner+27)==m.version && ram.getByte(m.owner+26)==2;
    }
    private int box(int page){return m.pc+page*(game==GameProfile.PLATINUM?4080:4096);}
    DexFlags dex(){return field()?DexFlags.ds(game,m.owner,ram):null;}
    DexFlags.Patch scan(DexFlags.Scan scan)throws IOException{
        var dex=dex();
        if(dex==null)throw new IOException("Pokédex indisponível.");
        return dex.plan(scan,ram);
    }
    DexFlags.Snapshot discovered(){
        var flags=dex();
        return flags==null?new DexFlags.Snapshot(new BitSet(),new BitSet()):flags.read(ram.getByteArray(flags.start(),flags.length()));
    }
    View sample(){
        if(!field())return null;
        // During in-place Gen IV party updates the game marks records as open.
        // Wait for a completed frame before asking the adapter to read them.
        if(game.gen4())for(int i=0;i<ram.getInt(m.party);i++)
            if(ram.getShort(m.party+8L+game.memberBytes()*i)!=0)return null;
        byte[] boxes=new byte[game.pcBytes()];
        for(int n=0;n<game.boxCount();n++)ram.read(box(n),boxes,n*4080,4080);
        // Only OT, ID, language, edition and gender belong to the link. The surrounding
        // bytes include play time (e.g. +37 on SoulSilver), which can change between
        // a read and a commit even on an idle map. Never write the trainer block.
        var trainer=new byte[BlackRoster.TRAINER];
        ram.read(m.owner,trainer,0,20);
        trainer[26]=ram.getByte(m.owner+(game.gen4()?25:26));
        trainer[27]=(byte)m.version;
        trainer[29]=ram.getByte(m.owner+(game.gen4()?24:29));
        return new View(PARTY,ram.getByteArray(m.party,game.partyBytes()),boxes,trainer);
    }
    void commit(View before,View after)throws IOException{
        if(!before.same(sample()) || !Arrays.equals(before.trainer(),after.trainer())
                || after.party().length!=game.partyBytes() || after.boxes().length!=game.pcBytes()
                || EmeraldLive.le(after.party()).getInt()<1 || EmeraldLive.le(after.party()).getInt()>6)
            throw new IOException("A equipe do DS mudou.");
        restore(after);
        if(!after.same(sample()))throw new IOException("O DS não confirmou a alteração.");
    }
    void restore(View v){
        // Platinum packs pages together. Leave all page trailers intact.
        for(int n=0;n<game.boxCount();n++)ram.write(box(n),v.boxes(),n*4080,4080);
        ram.write(m.party,v.party(),0,game.partyBytes());
    }
}
