package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.UUID;

/** Creates a record only for a compatible new member. Returning members retain the original 80 bytes. */
final class EmeraldMember {
    record Native(UUID uuid,int dex,int level,int xp,int gender,boolean shiny,int nature,int friendship,
                  int ivs,long evs,int[] moves,String nickname) {}

    static int gender(int pid,int threshold) {
        return threshold==255?-1:threshold==254 || (pid&255)<threshold?1:0;
    }

    // Preserve nature, sex and shiny status simultaneously. Only 8 possible high halves per low half for shiny.
    static int cocoon(int pid){return (pid>>>16)%10<5?266:268;}

    static int personality(Native member,int trainer,int ratio,int cocoon) throws IOException {
        int start=member.uuid.hashCode();
        for(int n=0;n<65536;n++){
            int low=(start+n)&65535;
            if(gender(low,ratio)!=member.gender) continue;
            int shinyHigh=(trainer^(trainer>>>16)^low)&65535;
            for(int i=0;i<(member.shiny?8:50);i++){
                int high=member.shiny?shinyHigh^i:((start>>>16)+i)&65535;
                if(!member.shiny && (high^shinyHigh)<8)continue;
                int pid=(high<<16)|low;
                if(Integer.remainderUnsigned(pid,25)==member.nature && (cocoon==0 || cocoon(pid)==cocoon))return pid;
            }
        }
        throw new IOException("Forma, gênero ou natureza incompatível com o Emerald.");
    }

    static void name(ByteBuffer data, EmeraldSave.Tables table,int id,String nickname) throws IOException {
        data.put(8,table.names[id]);
        if(!nickname.isEmpty()) {
            if(nickname.length()>10)throw new IOException("Apelido longo demais para o Emerald.");
            Arrays.fill(data.array(),8,18,(byte)255);
            for(int j=0;j<nickname.length();j++){
                char c=nickname.charAt(j);
                int v=c>='A' && c<='Z'?c+122:c>='a' && c<='z'?c+116:c>='0' && c<='9'?161+c-'0':c==' '?0:-1;
                if(v<0)throw new IOException("O apelido contém caracteres incompatíveis com o Emerald.");
                data.put(8+j,(byte)v);
            }
        }
    }

    static CampaignPokemon encode(Native in, byte[] trainer, EmeraldSave.Tables table) throws IOException {
        return encode(in,trainer,table,0);
    }

    static CampaignPokemon encode(Native in,byte[] trainer,EmeraldSave.Tables table,int cocoon) throws IOException {
        if(in.dex<=0 || in.dex>=table.species.length || table.species[in.dex]==0 || in.level<1 || in.level>100 ||
                in.nature<0 || in.nature>=25 || trainer.length<14 || in.moves.length>4)
            throw new IOException("Este Pokémon não faz parte deste jogo.");
        int id=table.species[in.dex];
        var data=EmeraldLive.le(new byte[80]);
        var ot=EmeraldLive.le(trainer);
        int trainerId=ot.getInt(10);
        int pid=personality(in,trainerId,table.gender[id],cocoon);
        data.putInt(0,pid).putInt(4,trainerId);
        name(data,table,id,in.nickname);

        data.put(18,(byte)2).put(19,(byte)2);
        data.put(20,trainer,0,7);
        var clear=EmeraldLive.le(new byte[48]);
        String order=EmeraldSave.ORDER[Integer.remainderUnsigned(pid,24)];
        int g=12*order.indexOf('G'),a=12*order.indexOf('A'),e=12*order.indexOf('E'),m=12*order.indexOf('M');
        int[] curve=table.experience[table.growth[id]];
        int xp=in.level==100?curve[100]:Math.clamp(in.xp,curve[in.level],curve[in.level+1]-1);
        clear.putShort(g,(short)id).putInt(g+4,xp).put(g+9,(byte)in.friendship);
        int valid=0;
        for(int move:CampaignMoves.adapt(table,id,in.level,in.moves,null)){
            if(move==0)continue;
            clear.putShort(a+2*valid,(short)move).put(a+8+valid,(byte)table.pp[move]);
            valid++;
        }
        if(valid==0)throw new IOException("Não há golpes disponíveis para essa espécie.");
        for(int i=0;i<6;i++)clear.put(e+i,(byte)(in.evs>>>(8*i)));
        clear.put(m+1,(byte)254); // in-game trade
        clear.putShort(m+2,(short)(in.level|(table.profile.gameId()<<7)|(4<<11)|((trainer[8]&1)<<15)));
        clear.putInt(m+4,in.ivs&0x3fffffff);
        int sum=0;
        for(int i=0;i<48;i+=4){
            int value=clear.getInt(i);
            sum+=(value&65535)+(value>>>16);
            data.putInt(32+i,value^pid^trainerId);
        }
        data.putShort(28,(short)sum);
        var member=EmeraldSave.decode(data,0,table,false,0);
        if(member==null || member.dex()!=in.dex || member.level()!=in.level || member.shiny()!=in.shiny ||
                member.gender()!=in.gender || member.nature()!=in.nature)
            throw new IOException("Dados incompatíveis com o Emerald.");
        return member;
    }
}
