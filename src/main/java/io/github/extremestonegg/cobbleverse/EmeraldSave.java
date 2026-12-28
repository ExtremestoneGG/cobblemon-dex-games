package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;

/**
 * Reads committed Flash sectors, never temporary battle teams. Only used after the
 * Emerald PT-BR ROM and GBAS v2 checkpoint have passed the runtime's profile checks.
 * Layout references: pret/pokeemerald include/{save,global,pokemon,pokemon_storage_system}.h.
 */
final class EmeraldSave {
    private static final int SECTOR = 4096, PAYLOAD = 0xf80, FLASH = 0x6af84;
    static final String[] ORDER = {
        "GAEM","GAME","GEAM","GEMA","GMAE","GMEA","AGEM","AGME","AEGM","AEMG","AMGE","AMEG",
        "EGAM","EGMA","EAGM","EAMG","EMGA","EMAG","MGAE","MGEA","MAGE","MAEG","MEGA","MEAG"
    };
    record Result(int generation, List<CampaignPokemon> members, int skipped) {}
    private record Bank(int generation, int[] offsets) {}

    // Read mapping tables from the verified local file. No ROM data is packaged in the mod.
    static final class Tables {
        final int[] dex,gender,growth,pp,species;
        final int[][] abilities,base,types,learnsets;
        final int[][] experience = new int[6][101];
        final byte[][] names;
        final GameProfile profile;
        final BlackCodec black;
        private Tables(BlackCodec black,GameProfile profile) {
            this.profile=profile;this.black=black;
            int n=black==null?412:profile.ctr!=null?profile.ctr.species+1:profile.gen4()?494:650;
            dex=new int[n];gender=new int[n];growth=new int[n];
            abilities=new int[n][black==null?2:3];base=new int[n][6];types=new int[n][2];
            names=new byte[n][10];pp=new int[black==null?355:profile.ctr!=null?switch(profile.ctr){case X,Y->618;case OMEGA,ALPHA->622;case MOON,SUN->720;default->729;}:profile.gen4()?468:560];
            species=new int[black==null?387:n];learnsets=new int[n][];
        }
        Tables(BlackCodec codec) throws IOException {
            this(GameProfile.BLACK,codec);
        }
        Tables(GameProfile game,BlackCodec codec) throws IOException {
            this(Objects.requireNonNull(codec),game);
            codec.catalog(this);
        }
        Tables(byte[] rom) throws IOException {this(rom,GameProfile.EMERALD);}
        Tables(byte[] rom,GameProfile profile) throws IOException {
            this((BlackCodec)null,profile);
            var layout=profile.layout();
            int baseAt=layout.stats(),learnAt=layout.learn(),national=layout.national();
            if(rom.length!=profile.size)throw new IOException("Tamanho do perfil inválido");
            ByteBuffer buf=little(rom);
            for (int i=1; i<412; i++) {
                if (i>251 && i<277) continue;
                dex[i] = u16(buf, national+2*i);
                if(dex[i]>0 && dex[i]<species.length)species[dex[i]]=i;
                buf.get(layout.names()+11*i,names[i]);
                int addr=buf.getInt(learnAt+i*4)-0x08000000;
                int count=0;
                if(addr>=0)while(count<64 && addr+2*count+1<rom.length && u16(buf,addr+2*count)!=65535)count++;
                learnsets[i]=new int[count];
                for(int j=0;j<count;j++)learnsets[i][j]=u16(buf,addr+2*j);
                gender[i] = u8(buf, baseAt+28*i+16);
                for(int n=0;n<2;n++)types[i][n]=u8(buf,baseAt+28*i+6+n);
                for(int n=0;n<2;n++)abilities[i][n]=u8(buf,baseAt+28*i+22+n);
                growth[i] = u8(buf, baseAt+28*i+19);
                for(int n=0;n<6;n++)base[i][n]=u8(buf,baseAt+28*i+n);
            }
            if(profile!=GameProfile.EMERALD){
                for(int i=1;i<species.length;i++){
                    int id=species[i];
                    if(id==0 || dex[id]!=i || growth[id]>5 || base[id][0]==0 || learnsets[id].length>=64)
                        throw new IOException("Tabela de espécies incompatível com "+profile.title()+".");
                }
            }
            for(int i=1;i<pp.length;i++)pp[i]=u8(buf,layout.moves()+12*i+4);
            for (int g=0; g<6; g++)
                for (int l=1; l<=100; l++) experience[g][l] = buf.getInt(layout.xp() + 4*(101*g+l));
        }
    }

    private static ByteBuffer little(byte[] bytes) { return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); }
    private static int u16(ByteBuffer b,int i) {return Short.toUnsignedInt(b.getShort(i));}
    private static int u8(ByteBuffer b,int i) {return Byte.toUnsignedInt(b.get(i));}

    static byte[] flash(byte[] state) throws IOException {
        if (state.length!=684496) throw new IOException("Tamanho inesperado do estado Emerald");
        return Arrays.copyOfRange(state,FLASH,FLASH+131072);
    }

    private static Bank bank(ByteBuffer data,int offset) {
        int generation=data.getInt(offset+0xffc);
        int[] offsets = new int[14];
        Arrays.fill(offsets,-1);
        for(int n=0;n<14;n++,offset+=SECTOR) {
            int id=u16(data,offset+0xff4);
            if (id>=14 || offsets[id]!=-1 || data.getInt(offset+0xff8)!=0x08012025 ||
                    data.getInt(offset+0xffc)!=generation) return null;
            int length=switch(id){case 0 -> 0xf2c; case 4 -> 0xf08; case 13 -> 0x7d0; default -> PAYLOAD;};
            int sum=0;
            for(int j=0; j<length; j+=4) sum+=data.getInt(offset+j);
            if (((sum+(sum>>>16))&65535)!=u16(data,offset+0xff6)) return null;
            offsets[id]=offset;
        }
        return new Bank(generation,offsets);
    }

    static Result read(byte[] flash, Tables tables) throws IOException {
        if (flash.length!=131072) throw new IOException("Flash de tamanho inválido");
        ByteBuffer data=little(flash);
        Bank a=bank(data,0), b=bank(data,14*SECTOR);
        // Signed difference handles the wrap of the unsigned save counter.
        Bank latest = a==null || (b!=null && b.generation-a.generation>0) ? b : a;
        if(latest==null) throw new IOException("Use SALVAR no menu do Emerald e aguarde o fim da gravação.");
        int start=latest.offsets[1];
        int count=u8(data,start+0x234);
        if (count>6) throw new IOException("Equipe Emerald inconsistente");
        var members=new ArrayList<CampaignPokemon>();
        int skipped=0;
        for(int i=0;i<count;i++) {
            var p=decode(data,start+0x238+100*i,tables,true,i);
            if (p!=null) members.add(p); else skipped++;
        }
        byte[] boxes=new byte[0x83d0];
        for(int i=0;i<9;i++) System.arraycopy(flash,latest.offsets[5+i],boxes,i*PAYLOAD,Math.min(PAYLOAD,boxes.length-i*PAYLOAD));
        ByteBuffer pc=little(boxes);
        if (u8(pc,0)>=14) throw new IOException("Box Emerald inválida");
        for(int i=0;i<420;i++) {
            int at=4+80*i;
            if((u8(pc,at+19)&2)==0) continue;
            var p=decode(pc,at,tables,false,i);
            if(p!=null) members.add(p); else skipped++;
        }
        return new Result(latest.generation,List.copyOf(members),skipped);
    }

    static CampaignPokemon decode(ByteBuffer raw, int at, Tables table, boolean party, int index) {
        if ((u8(raw,at+19)&7)!=2) return null; // empty, Egg or Bad Egg
        int pid=raw.getInt(at), ot=raw.getInt(at+4), key=pid^ot;
        var clear=little(new byte[48]);
        int check=0;
        for(int i=0;i<48;i+=4) {
            int word=raw.getInt(at+32+i)^key;
            clear.putInt(i,word);
            check+=(word&65535)+(word>>>16);
        }
        if ((check&65535)!=u16(raw,at+28)) return null;
        String order=ORDER[Integer.remainderUnsigned(pid,24)];
        int g=12*order.indexOf('G'), e=12*order.indexOf('E'), m=12*order.indexOf('M');
        int id=u16(clear,g), xp=clear.getInt(g+4), ivs=clear.getInt(m+4);
        if (id==0 || id>=table.dex.length || table.dex[id]<1 || table.dex[id]>386 ||
                table.growth[id]>=6 || (ivs&0x40000000)!=0) return null;
        int[] curve=table.experience[table.growth[id]];
        if (xp<0 || xp>curve[100]) return null;
        int level=1;
        while (level<100 && xp>=curve[level+1]) level++;
        if (party && level!=u8(raw,at+84)) return null;
        int ratio=table.gender[id];
        int gender=ratio==255?-1:(ratio==254 || (pid&255)<ratio ? 1 : 0);
        boolean shiny=(((key>>>16)^key)&65535)<8;
        long evs=0;
        int total=0;
        for(int i=0;i<6;i++){
            int v=u8(clear,e+i);
            total+=v;
            evs|=(long)Math.min(v,252)<<(8*i);
        }
        if(total>510) return null;
        int[] moves=new int[4],pp=new int[4];
        int a=12*order.indexOf('A');
        for(int i=0;i<4;i++){
            moves[i]=u16(clear,a+2*i);
            pp[i]=u8(clear,a+8+i);
        }
        byte[] boxed=new byte[80];
        raw.get(at,boxed);
        return new CampaignPokemon(Integer.toHexString(ot)+"-"+Integer.toHexString(pid),table.dex[id],level,xp,
                shiny,Integer.remainderUnsigned(pid,25),gender,u8(clear,g+9),ivs&0x3fffffff,evs,party,index,
                boxed,moves,pp,nickname(boxed,table.names[id]),party?u16(raw,at+86):-1,
                party?u16(raw,at+88):-1,party?raw.getInt(at+80):0,u16(clear,g+2),u8(clear,g+8),ivs>>>31,(u16(clear,m+2)>>>11)&15);
    }

    private static String nickname(byte[] boxed,byte[] species) {
        StringBuilder name=new StringBuilder();
        boolean custom=false;
        for(int i=0;i<10;i++){
            int v=boxed[8+i]&255;
            custom|=v!=(species[i]&255);
            if(v==255)break;
            if(v>=187 && v<=238)name.append((char)(v<213?v-122:v-116));
            else if(v>=161 && v<=170)name.append((char)(v-161+'0'));
            else if(v==0)name.append(' ');
            else return "";
        }
        return custom?name.toString().strip():"";
    }
}
