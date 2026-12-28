package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import static io.github.extremestonegg.cobbleverse.EmeraldAttributes.*;
import static io.github.extremestonegg.cobbleverse.EmeraldLive.*;

/** DS campaigns. The ledger stores a canonical record so unshared field data survives a round trip. */
final class BlackRoster {
    static final int BOX_COUNT=24,SLOTS=30*BOX_COUNT,PARTY=4+6*220,BOXES=SLOTS*136,TRAINER=40;
    private static final int BALL_OFFSET=131,TRAINER_GENDER_OFFSET=29;
    private static int u8(ByteBuffer b,int i){return b.get(i)&255;}
    private static int u16(ByteBuffer b,int i){return b.getShort(i)&65535;}
    private static final int[] CONDITIONS={0,64,1,32,16,8,128};
    private static String identity(ByteBuffer b){
        if(b.capacity()==480)return "ctr_"+Integer.toHexString(b.getInt(12))+"_"+Integer.toHexString(b.getInt(152))+"_"+Integer.toHexString(b.getInt(0));
        return (b.capacity()==456?"pk4_":"pk5_")+Integer.toHexString(b.getInt(12))+"_"+Integer.toHexString(b.getInt(0));
    }
    private static int level(int xp,int dex,EmeraldSave.Tables t){
        int[] curve=t.experience[t.growth[dex]];
        int n=1;
        while(n<100 && xp>=curve[n+1])n++;
        return n;
    }
    static CampaignPokemon decode(byte[] plain,boolean party,int pos,EmeraldSave.Tables t)throws IOException{
        var b=le(plain);
        int dex=u16(b,8),pid=b.getInt(0),ot=b.getInt(12),xp=b.getInt(16);
        int ivs=b.getInt(56),nature=u8(b,65),gender=(u8(b,64)>>1)&3;
        int state=party?u8(b,136):0;
        if(dex<1 || dex>=t.dex.length || (ivs&0x40000000)!=0 || u8(b,64)>=8 || gender>2 || nature>=25 ||
                state>=CONDITIONS.length || xp<0 || xp>t.experience[t.growth[dex]][100])
            throw new IOException("Forma, ovo ou dados do DS ainda incompatíveis. Sincronização em espera.");
        int ability=u8(b,21),index=-1;
        for(int i=0;i<3;i++)if(ability==t.abilities[dex][i]){index=i;break;}
        if((index<0 && (t.profile.ctr==null||u8(b,67)==0)) || ability==0 || t.profile.ctr!=null&&ability>=t.black.abilities.length)throw new IOException("Habilidade do DS incompatível.");
        int[] moves=new int[4],pp=new int[4];
        int ups=0;
        for(int i=0;i<4;i++){
            moves[i]=u16(b,40+i*2);pp[i]=u8(b,48+i);
            ups|=(u8(b,52+i)&3)<<(2*i);
            if(moves[i]>=t.pp.length)throw new IOException("Golpe do DS inválido.");
        }
        int max=party?u16(b,144):-1,hp=party?u16(b,142):-1,level=level(xp,dex,t);
        if(party && (hp>max || max<1 || u8(b,140)!=level))throw new IOException("Equipe do DS em transição.");
        StringBuilder name=new StringBuilder();
        if(ivs<0)for(int i=0;i<(t.profile.ctr==null?10:12);i++){
            char c=b.getChar(72+2*i);if(c==65535 || c==0)break;
            name.append(c);
        }
        int v=pid^ot;
        return new CampaignPokemon(identity(b),dex,level,xp,t.profile.ctr!=null?b.get(68)!=0:((v^(v>>>16))&65535)<8,nature,gender==2?-1:gender,
            u8(b,20),ivs&0x3fffffff,b.getLong(24)&0xffffffffffffL,party,pos,plain,moves,pp,name.toString(),
            hp,max,CONDITIONS[state],u16(b,10),ups,index,u8(b,BALL_OFFSET));
    }
    static CampaignPokemon create(EmeraldMember.Native in,byte[] trainer,EmeraldSave.Tables t,int cocoon)throws IOException{
        int dex=in.dex();
        if(dex<1 || dex>=t.dex.length)throw new IOException("Esta espécie não faz parte do DS.");
        int[] moves=CampaignMoves.adapt(t,dex,in.level(),in.moves(),null);
        if(Arrays.stream(moves).allMatch(m->m==0))throw new IOException("Não há golpes compatíveis no DS.");
        var b=le(new byte[t.black.recordBytes]);var owner=le(trainer);
        int tid=owner.getInt(16);
        int pid=EmeraldMember.personality(in,tid,t.gender[dex],cocoon);
        b.putInt(0,pid).putShort(8,(short)dex).putInt(12,tid).putInt(16,clampXp(t,dex,in.level(),in.xp()));
        b.put(20,(byte)in.friendship()).put(21,(byte)t.abilities[dex][0]).put(23,owner.get(26));
        for(int i=0;i<6;i++)b.put(24+i,(byte)(in.evs()>>>(8*i)));
        for(int i=0;i<4;i++)b.putShort(40+i*2,(short)moves[i]).put(48+i,(byte)t.pp[moves[i]]);
        b.putInt(56,in.ivs()&0x3fffffff).put(64,(byte)((in.gender()<0?2:in.gender())<<1)).put(65,(byte)in.nature());
        b.putShort(72,(short)-1).put(95,owner.get(27)).put(96,trainer,0,16);
        var day=LocalDate.now();
        b.put(BALL_OFFSET,(byte)4).put(132,(byte)(in.level()|((owner.get(TRAINER_GENDER_OFFSET)&1)<<7)));
        b.put(123,(byte)(day.getYear()%100)).put(124,(byte)day.getMonthValue()).put(125,(byte)day.getDayOfMonth());
        b.putShort(128,(short)30003);
        b.putShort(142,(short)FULL);
        if(t.profile.ctr!=null){
            int ec=in.uuid().hashCode();
            b.putInt(152,ec==0?1:ec).put(68,(byte)(in.shiny()?1:0));
            setRare(b,in.shiny());
        }
        return decode(b.array(),false,0,t);
    }
    private static void setRare(ByteBuffer b,boolean shiny){
        int v=b.getInt(0)^b.getInt(12);
        if((((v^(v>>>16))&65535)<16)!=shiny)b.putInt(0,b.getInt(0)^(shiny?((v^(v>>>16))&65535):16));
    }
    private static int clampXp(EmeraldSave.Tables t,int dex,int level,int xp)throws IOException{
        if(level<1 || level>100)throw new IOException("Nível incompatível.");
        var curve=t.experience[t.growth[dex]];
        return level==100?curve[100]:Math.clamp(xp,curve[level],curve[level+1]-1);
    }
    static Patch patch(CampaignPokemon p,EmeraldSave.Tables t,long[] v,String name,UUID uuid)throws IOException{
        var b=le(p.boxed().clone());
        int dex=(int)v[DEX];
        if(dex<1 || dex>=t.dex.length || v[NATURE]<0 || v[NATURE]>=25 || v[FRIEND]<0 || v[FRIEND]>255 || v[ITEM]<0)
            throw new IOException("Atributos incompatíveis com o DS.");
        if(v[GENDER]!=p.gender() || v[SHINY]!=(p.shiny()?1:0) || (t.profile.gen4() && v[NATURE]!=p.nature())){
            var data=new EmeraldMember.Native(uuid,dex,(int)v[LEVEL],(int)v[XP],(int)v[GENDER],v[SHINY]!=0,
                    (int)v[NATURE],(int)v[FRIEND],(int)v[IV],v[EV],new int[0],name);
            b.putInt(0,EmeraldMember.personality(data,b.getInt(12),t.gender[dex],dex==265?EmeraldMember.cocoon(b.getInt(0)):0));
        }
        b.putShort(8,(short)dex).putShort(10,(short)v[ITEM]).putInt(16,clampXp(t,dex,(int)v[LEVEL],(int)v[XP]));
        int ability=(int)v[ABILITY];
        int[] ab=t.abilities[dex];
        boolean hidden=ability==ab[2] && ability!=ab[0] && ability!=ab[1];
        if(t.profile.ctr!=null&&u8(b,67)!=0){
            if(ability!=u8(b,21))throw new IOException("Habilidade específica da forma preservada.");
        }else if(ability!=ab[0] && ability!=ab[1] && !hidden)ability=ab[0];
        b.put(20,(byte)v[FRIEND]).put(21,(byte)ability).put(22,(byte)v[MARKS]);
        if(!t.profile.gen4() && ability!=u8(le(p.boxed()),21))b.put(66,(byte)((b.get(66)&~1)|(hidden?1:0)));
        for(int i=0;i<6;i++)b.put(24+i,(byte)(v[EV]>>>(8*i)));
        var ids=new HashSet<Integer>();
        for(int i=0;i<4;i++){
            long m=v[MOVE+i];int id=id(m),bonus=ups(m);
            if(id>=t.pp.length || id!=0 && !ids.add(id))throw new IOException("Golpes incompatíveis com o DS.");
            b.putShort(40+2*i,(short)id).put(48+i,(byte)Math.min(pp(m),t.pp[id]*(5+bonus)/5)).put(52+i,(byte)bonus);
        }
        if(ids.isEmpty())throw new IOException("Mantenha um golpe compatível.");
        b.putInt(56,(int)v[IV]&0x3fffffff | (name.isEmpty()?0:0x80000000));
        b.put(64,(byte)((b.get(64)&~6)|((v[GENDER]<0?2:v[GENDER])<<1))).put(65,(byte)v[NATURE]);
        if(!name.equals(p.nickname()) || (p.dex()!=dex && name.isEmpty())){
            if(name.length()>10)throw new IOException("Apelido longo demais.");
            Arrays.fill(b.array(),72,94,(byte)0);
            b.put(72,name.getBytes(StandardCharsets.UTF_16LE)).putShort(72+2*name.length(),(short)-1);
        }
        if(t.profile.ctr!=null){
            if(b.get(67)!=0 && p.dex()!=dex)throw new IOException("Forma especial indisponível para evolução.");
            b.put(68,(byte)v[SHINY]);setRare(b,v[SHINY]!=0);
        }
        b.put(BALL_OFFSET,(byte)v[BALL]);
        if(v[STATUS]!=p.status())for(int j=0;j<CONDITIONS.length;j++)if(CONDITIONS[j]==v[STATUS])b.putInt(136,j);
        if(v[HP]>=0)b.putShort(142,(short)v[HP]);
        return new Patch(b.array(),identity(b),(int)v[HP],(int)v[STATUS]);
    }

    private static byte[] slot(View view,int n){
        int size=(view.party().length-4)/6;
        int box=size==260?232:136;
        int at=n<6?4+n*size:(n-6)*box;
        return Arrays.copyOfRange(n<6?view.party():view.boxes(),at,at+(n<6?size:box));
    }
    static List<CampaignPokemon> read(View view,EmeraldSave.Tables t)throws IOException{
        if(view.party().length!=t.profile.partyBytes() || view.boxes().length!=t.profile.pcBytes())
            throw new IOException("Formato de equipe incompatível com a edição.");
        int count=le(view.party()).getInt();
        if(count<1 || count>6)throw new IOException("Equipe do DS vazia ou em transição.");
        var result=new ArrayList<CampaignPokemon>();
        var seen=new HashSet<String>();
        var boxes=le(view.boxes());
        var reserved=new HashMap<Integer,byte[]>();
        var repeated=new HashSet<String>();
        for(int i=0;i<6+30*t.profile.boxCount();i++){
            if(i<6 && i>=count)continue;
            if(i>=6 && boxes.getLong((i-6)*t.profile.storedBytes())==0)continue;
            if(i>=6 && t.profile.ctr!=null && t.black.empty(view.boxes(),(i-6)*232))continue;
            var raw=slot(view,i);
            byte[] record=t.black.convert(raw,false,i<6);
            if(i>=6 && t.profile.ctr!=null && u16(le(record),8)==0)continue;
            var member=decode(record,i<6,i<6?i:i-6,t);
            if(i>=6 && t.profile.ctr!=null && Arrays.equals(raw,t.black.reservedCopies.get(i))){
                reserved.put(i,raw);
                repeated.add(member.source());
                continue;
            }
            if(!seen.add(member.source())){
                // Duplicated legacy PC records stay untouched. Never create two Cobblemon for one identity.
                if(i>=6&&t.profile.ctr!=null){
                    reserved.put(i,raw);
                    repeated.add(member.source());
                    continue;
                }
                throw new IOException("Identidade repetida na equipe.");
            }
            result.add(member);
        }
        if(t.profile.ctr!=null){
            if(!seen.containsAll(repeated))throw new IOException("O jogo alterou um registro duplicado. Equipe preservada.");
            t.black.stagedParty.clear();
            int staged=view.trainer()[30]&255;
            for(int i=count;i<staged&&staged<=6;i++){
                try{
                    var candidate=decode(t.black.convert(slot(view,i),false,true),true,i,t);
                    if(!seen.contains(candidate.source()))t.black.stagedParty.put(candidate.source(),candidate);
                }catch(java.io.EOFException e){throw e;}
                catch(IOException ignored){/* A stale save-buffer slot is never authoritative. */}
            }
            t.black.reservedCopies.clear();t.black.reservedCopies.putAll(reserved);
            t.black.repeated.clear();t.black.repeated.addAll(repeated);
        }
        return List.copyOf(result);
    }
    static View plan(View view,EmeraldSave.Tables t,List<Edit> changes,List<CampaignPokemon> previous)throws IOException{
        var old=new HashMap<String,CampaignPokemon>();
        for(var p:previous)old.put(p.source(),p);
        var out=new View(view.address(),view.party().clone(),view.boxes().clone(),view.trainer());
        var used=new HashSet<Integer>();var identities=new HashMap<String,Integer>();
        int count=0;
        var protectedSlots=new BitSet();
        if(t.profile.ctr!=null){
            var boxes=le(view.boxes());
            for(int i=0;i<t.profile.boxCount()*30;i++)if(boxes.getLong(i*232)!=0 && !t.black.empty(view.boxes(),i*232))protectedSlots.set(i+6);
            for(var p:previous)protectedSlots.clear(p.slot());
        }
        for(var edit:changes){
            int dest=edit.slot();
            var member=old.remove(edit.source());
            if(t.profile.ctr!=null && t.black.repeated.contains(edit.source())
                    && (dest<0 || !edit.source().equals(edit.resultSource())))
                throw new IOException("Há uma cópia deste Pokémon no jogo. Remova a duplicata antes de transferir.");
            if(member==null && edit.insert()==null)throw new IOException("Integrante do DS ausente.");
            if(dest==-1)continue;
            if(dest>=0&&protectedSlots.get(dest))throw new IOException("Posição reservada no PC do jogo.");
            if(dest<0 || dest>=6+30*t.profile.boxCount() || !used.add(dest) || identities.putIfAbsent(edit.resultSource(),dest)!=null)
                throw new IOException("Conflito de posição ou identidade no DS.");
            if(dest<6)count++;
            if(member!=null && member.slot()==dest && edit.patch()==null)continue;
            var core=edit.patch()!=null?edit.patch().core():member!=null?member.boxed():edit.insert();
            if(core.length!=t.black.recordBytes || !identity(le(core)).equals(edit.resultSource()))throw new IOException("Origem do DS inconsistente.");
            if(dest<6 && (member==null || !member.party()) && (edit.patch()==null || edit.patch().hp()<0)){
                core=core.clone();le(core).putShort(142,(short)FULL).putInt(136,0);
            }
            byte[] data=t.black.convert(core,true,dest<6);
            System.arraycopy(data,0,dest<6?out.party():out.boxes(),dest<6?4+t.profile.memberBytes()*dest:t.profile.storedBytes()*(dest-6),data.length);
        }
        if(!old.isEmpty() || count==0)throw new IOException("A equipe do DS precisa de um integrante.");
        for(int i=0;i<count;i++)if(!used.contains(i))throw new IOException("Equipe do DS incompleta.");
        le(out.party()).putInt(count);
        for(var p:previous)if(!used.contains(p.slot())){
            var empty=t.black.convert(new byte[t.black.recordBytes],true,p.party());
            System.arraycopy(empty,0,p.party()?out.party():out.boxes(),p.party()?4+t.profile.memberBytes()*p.position():t.profile.storedBytes()*p.position(),empty.length);
        }
        var verified=read(out,t);
        if(verified.size()!=identities.size())throw new IOException("Verificação incompleta do DS.");
        for(var p:verified)if(!identities.remove(p.source(),p.slot()) || !used.remove(p.slot()))throw new IOException("Posição inválida no DS.");
        return out;
    }
}
