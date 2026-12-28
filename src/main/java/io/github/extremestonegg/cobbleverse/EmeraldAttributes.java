package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.util.*;

/** Values shared by the two games. Box records have neither live HP nor ailment timers. */
final class EmeraldAttributes {
    static final int DEX=0,XP=1,LEVEL=2,HP=3,STATUS=4,FRIEND=5,IV=6,EV=7,NATURE=8,
            GENDER=9,SHINY=10,ITEM=11,ABILITY=12,BALL=13,MARKS=14,MOVE=15,COUNT=MOVE+4;
    static final int FULL=65535;

    static int ailment(int bits) {
        return (bits&7)!=0?1:bits&0xf8;
    }
    static int health(int hp,int max){return hp>0 && hp==max?FULL:hp;}
    static int skill(int id,int pp,int ups){return id==0?0:id|(pp<<16)|(ups<<24);}
    static int id(long skill){return (int)skill&65535;}
    static int pp(long skill){return (int)(skill>>>16)&255;}
    static int ups(long skill){return (int)(skill>>>24)&3;}

    static long[] read(CampaignPokemon p,EmeraldSave.Tables tables){
        int[] ab=tables.abilities[tables.species[p.dex()]];
        long[] v=new long[COUNT];
        v[DEX]=p.dex();v[XP]=p.experience();v[LEVEL]=p.level();
        v[HP]=health(p.hp(),p.maxHp());v[STATUS]=ailment(p.status());
        v[FRIEND]=p.friendship();v[IV]=p.ivs();v[EV]=p.evs();
        v[NATURE]=p.nature();v[GENDER]=p.gender();v[SHINY]=p.shiny()?1:0;
        v[BALL]=p.ball();v[MARKS]=tables.black==null?p.boxed()[27]&15:p.boxed()[22]&63;
        v[ITEM]=p.held();v[ABILITY]=p.abilitySlot()<0?p.boxed()[21]&255:ab[p.abilitySlot()]==0?ab[0]:ab[p.abilitySlot()];
        for(int i=0;i<4;i++)v[MOVE+i]=skill(p.moves()[i],p.pp()[i],p.ppUps()>>>(2*i)&3);
        return v;
    }

    // Rebuild only the shared fields. Preserve original trainer, capture, ribbons, contest data,
    // unknown character codes, and other bytes a round trip through a native Pokémon would lose.
    record Patch(byte[] core,String source,int hp,int status){}
    static Patch patch(CampaignPokemon p,EmeraldSave.Tables tables,long[] v,String nickname,UUID uuid) throws IOException {
        if(tables.black!=null)return BlackRoster.patch(p,tables,v,nickname,uuid);
        var out=EmeraldLive.le(p.boxed().clone());
        int old=out.getInt(0),ot=out.getInt(4),pid=old;
        int dex=(int)v[DEX],species=dex>0 && dex<tables.species.length?tables.species[dex]:0;
        if(species==0 || v[NATURE]<0 || v[NATURE]>=25 || v[FRIEND]<0 || v[FRIEND]>255 || v[ITEM]<0)
            throw new IOException("Atributos incompatíveis com o Emerald.");
        if(v[NATURE]!=p.nature() || v[GENDER]!=EmeraldMember.gender(old,tables.gender[species]) || v[SHINY]!=(p.shiny()?1:0)){
            var target=new EmeraldMember.Native(uuid,dex,(int)v[LEVEL],(int)v[XP],(int)v[GENDER],v[SHINY]!=0,
                    (int)v[NATURE],(int)v[FRIEND],(int)v[IV],v[EV],new int[0],nickname);
            pid=EmeraldMember.personality(target,ot,tables.gender[species],dex==265?EmeraldMember.cocoon(old):0);
        }
        String from=EmeraldSave.ORDER[Integer.remainderUnsigned(old,24)];
        String to=EmeraldSave.ORDER[Integer.remainderUnsigned(pid,24)];
        var data=EmeraldLive.le(new byte[48]);
        for(int j=0;j<4;j++){
            int pos=32+from.indexOf(to.charAt(j))*12;
            for(int i=0;i<12;i+=4)data.putInt(j*12+i,out.getInt(pos+i)^old^ot);
        }
        int g=12*to.indexOf('G'),a=12*to.indexOf('A'),e=12*to.indexOf('E'),m=12*to.indexOf('M');
        if(!nickname.equals(p.nickname()) || (dex!=p.dex() && nickname.isEmpty() &&
                Arrays.equals(p.boxed(),8,18,tables.names[tables.species[p.dex()]],0,10)))
            EmeraldMember.name(out,tables,species,nickname);
        int level=(int)v[LEVEL];
        if(level<1 || level>100)throw new IOException("Nível inválido.");
        int[] curve=tables.experience[tables.growth[species]];
        int xp=level==100?curve[100]:Math.clamp(v[XP],curve[level],curve[level+1]-1);
        data.putShort(g,(short)species).putShort(g+2,(short)v[ITEM]).putInt(g+4,xp).put(g+9,(byte)v[FRIEND]);
        int bonuses=0;
        Set<Integer> seen=new HashSet<>();
        for(int i=0;i<4;i++){
            long move=v[MOVE+i];
            int id=id(move),ups=ups(move);
            if(id>=tables.pp.length || (id!=0 && (tables.pp[id]==0 || !seen.add(id))))
                throw new IOException("Golpe repetido ou incompatível com o Emerald.");
            int limit=tables.pp[id]*(5+ups)/5;
            bonuses|=ups<<(i*2);
            data.putShort(a+i*2,(short)id).put(a+8+i,(byte)Math.min(limit,pp(move)));
        }
        if(seen.isEmpty())throw new IOException("É preciso ao menos um golpe compatível.");
        data.put(g+8,(byte)bonuses);
        for(int i=0;i<6;i++){
            int ev=(int)(v[EV]>>>(8*i))&255;
            if(ev!=((p.evs()>>>(8*i))&255))data.put(e+i,(byte)ev);
        }
        int[] ab=tables.abilities[species];
        int slot=p.abilitySlot();
        if(ab[1]!=0 && ab[0]!=ab[1]){
            if(v[ABILITY]==ab[1])slot=1;
            else if(v[ABILITY]==ab[0])slot=0;
        }
        out.put(27,(byte)((out.get(27)&240)|(v[MARKS]&15)));
        if(v[BALL]>0 && v[BALL]<=12)
            data.putShort(m+2,(short)((data.getShort(m+2)&~0x7800)|(v[BALL]<<11)));
        data.putInt(m+4,(int)(v[IV]&0x3fffffff)|(slot<<31));
        out.putInt(0,pid);
        int sum=0;
        for(int i=0;i<48;i+=4){
            int word=data.getInt(i);
            sum+=(word&65535)+(word>>>16);
            out.putInt(32+i,word^pid^ot);
        }
        out.putShort(28,(short)sum);
        var check=EmeraldSave.decode(out,0,tables,false,0);
        if(check==null || check.dex()!=dex || check.level()!=level || check.nature()!=v[NATURE])
            throw new IOException("Conferência dos atributos falhou.");
        int status=(int)v[STATUS];
        if(status==ailment(p.status()))status=p.status();
        else if(status==1)status=3;
        return new Patch(out.array(),check.source(),(int)v[HP],status);
    }
}
