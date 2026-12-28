package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;

/** Emerald BPEE PT-BR only. Access runs between frame requests on the engine thread. */
final class EmeraldLive {
    static final int PARTY=0x020244e9;
    private static final int PC=0x02029808;
    private static final int COUNT=420;
    record View(int address, byte[] party, byte[] boxes,byte[] trainer) {
        View(int address,byte[] party,byte[] boxes){this(address,party,boxes,new byte[14]);}
        boolean same(View other) {
            return other!=null && address==other.address && Arrays.equals(trainer,other.trainer) && Arrays.equals(party,other.party) && Arrays.equals(boxes,other.boxes);
        }
    }
    record Edit(String source,int slot,int level,int xp,byte[] insert,EmeraldAttributes.Patch patch) {
        Edit(String source,int slot,int level,int xp,byte[] insert){this(source,slot,level,xp,insert,null);}
        Edit at(int dest){return new Edit(source,dest,level,xp,insert,patch);}
        String resultSource(){return patch==null?source:patch.source();}
        Edit(String source,int slot,int level,int xp){this(source,slot,level,xp,null);}
    }
    static ByteBuffer le(byte[] a) {return ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN);}

    static View sample(Gen3Protocol port) throws IOException {
        // CB2_Overworld, free field controls. Exclude battles, scripts, PC menus and title/demo teams.
        if ((le(port.readRam(0x030022c4,4)).getInt()&~1)!=0x08085e5c ||
                port.readRam(0x03000f2c,1)[0]!=0)return null;
        var ptr=le(port.readRam(0x03005d8c,12));
        int save1=ptr.getInt(),save2=ptr.getInt(),storage=ptr.getInt();
        int shift=storage-PC;
        if (shift<0 || shift>0x7c || (shift&3)!=0 || save1!=0x02025a00+shift || save2!=0x02024a54+shift)return null;
        byte[] party=port.readRam(PARTY,603);
        if(party[0]<1 || party[0]>6)return null;
        return new View(storage+4,party,port.readRam(storage+4,COUNT*80),port.readRam(save2,14));
    }

    static View checkpoint(byte[] state) {
        if(state.length!=684496)return null;
        int ew=0xfc,iw=ew+0x40000;
        var b=le(state);
        int storage=b.getInt(iw+0x5d94),delta=storage-PC;
        if(delta<0 || delta>0x7c || (delta&3)!=0 || b.getInt(iw+0x5d8c)!=0x02025a00+delta ||
                b.getInt(iw+0x5d90)!=0x02024a54+delta || (b.getInt(iw+0x22c4)&~1)!=0x08085e5c ||
                state[iw+0xf2c]!=0)return null;
        int at=ew+0x244e9,pc=ew+0x2980c+delta,ot=ew+0x24a54+delta;
        if(state[at]<1 || state[at]>6)return null;
        return new View(storage+4,Arrays.copyOfRange(state,at,at+603),
                Arrays.copyOfRange(state,pc,pc+COUNT*80),Arrays.copyOfRange(state,ot,ot+14));
    }

    static List<CampaignPokemon> read(View view,EmeraldSave.Tables tables) throws IOException {
        List<CampaignPokemon> team=new ArrayList<>();
        Set<String> identities=new HashSet<>();
        for(int slot=0;slot<COUNT+6;slot++) {
            boolean active=slot<6;
            int at=active?3+slot*100:(slot-6)*80;
            byte[] block=active?view.party:view.boxes;
            if(active && slot>=view.party[0])continue;
            if(!active && (block[at+19]&2)==0)continue;
            var p=EmeraldSave.decode(le(block),at,tables,active,active?slot:slot-6);
            if(p==null || !identities.add(p.source()))
                throw new IOException("Há ovo, identidade repetida ou dados incompatíveis. Sincronização pausada.");
            team.add(p);
        }
        return List.copyOf(team);
    }

    static View plan(View view, EmeraldSave.Tables tables, List<Edit> edits) throws IOException {
        var team=new ArrayList<>(read(view,tables));
        Map<String,Edit> destinations=new HashMap<>();
        for (Edit e:edits) {
            if(destinations.put(e.source,e)!=null)throw new IOException("Identidade duplicada.");
            if(e.insert!=null){
                if(e.insert.length!=80 || e.slot<0)throw new IOException("Registro de entrada inválido.");
                var incoming=EmeraldSave.decode(le(e.insert),0,tables,false,0);
                if(incoming==null || !incoming.source().equals(e.source))throw new IOException("Origem incompatível.");
                team.add(incoming);
            }
        }
        if (team.size()!=edits.size())throw new IOException("Quantidade de Pokémon mudou.");
        byte[] party=view.party.clone(), boxes=view.boxes.clone();
        Arrays.fill(party,3,603,(byte)0);
        for(var p:team) if(!p.party() && destinations.containsKey(p.source()) && destinations.get(p.source()).insert==null)
            Arrays.fill(boxes,p.position()*80,p.position()*80+80,(byte)0);
        Set<Integer> used=new HashSet<>();
        int count=0;
        for(var p:team) {
            var e=destinations.get(p.source());
            if(e!=null && e.slot==-1){
                if(p.party() && (view.party[3+p.position()*100+85]&255)!=255)
                    throw new IOException("Retire a carta no Emerald antes de guardar.");
                continue;
            }
            if(e==null || !used.add(e.slot) || e.slot<0 || e.slot>=426 || e.level<p.level() || e.level>100)
                throw new IOException("Posição ou nível inválido.");
            int start=p.party()?3+p.position()*100:p.position()*80;
            byte[] bytes=new byte[100];
            if(e.insert!=null)System.arraycopy(e.insert,0,bytes,0,80);
            else System.arraycopy(p.party()?view.party:view.boxes,start,bytes,0,p.party()?100:80);
            if(e.patch!=null){
                if(e.patch.core().length!=80)throw new IOException("Registro incompleto.");
                System.arraycopy(e.patch.core(),0,bytes,0,80);
                var changed=EmeraldSave.decode(le(bytes),0,tables,false,0);
                if(changed==null || changed.level()!=e.level || !changed.source().equals(e.resultSource()))
                    throw new IOException("Alteração inválida.");
                if(e.slot<6){
                    if(!p.party())bytes[85]=(byte)255;
                    update(bytes,changed,e,tables);
                    var raw=le(bytes);
                    int max=Short.toUnsignedInt(raw.getShort(88)),hp=e.patch.hp();
                    if(hp>=0)raw.putShort(86,(short)Math.min(hp,max));
                    raw.putInt(80,e.patch.status());
                }
            }else if(e.level!=p.level() || e.xp>p.experience() || (!p.party() && e.slot<6))update(bytes,p,e,tables);
            if(e.slot<6) {
                count++;
                System.arraycopy(bytes,0,party,3+e.slot*100,100);
            } else {
                if(p.party() && (bytes[85]&255)!=255)throw new IOException("Retire a carta no Emerald antes de guardar.");
                System.arraycopy(bytes,0,boxes,(e.slot-6)*80,80);
            }
        }
        if(count==0)throw new IOException("Mantenha um Pokémon na equipe enquanto o Emerald estiver ativo.");
        for(int i=0;i<count;i++)if(!used.contains(i))throw new IOException("Equipe não contígua.");
        party[0]=(byte)count;
        boolean healthy=false;
        for(int i=0;i<count;i++)if(le(party).getShort(3+i*100+86)>0)healthy=true;
        if(!healthy)throw new IOException("O Emerald precisa de um Pokémon em condições de batalha.");
        var output=new View(view.address,party,boxes,view.trainer);
        var checked=read(output,tables);
        if (checked.size()!=used.size())throw new IOException("Verificação da equipe falhou.");
        var expected=new HashMap<String,Edit>();
        for(var e:edits)if(e.slot>=0)expected.put(e.resultSource(),e);
        for(var p:checked){
            var target=expected.get(p.source());
            if(target==null || target.level!=p.level() || target.slot!=(p.party()?0:6)+p.position())
                throw new IOException("Equipe projetada divergente.");
        }
        return output;
    }

    private static void update(byte[] bytes,CampaignPokemon p,Edit e,EmeraldSave.Tables tables) throws IOException {
        ByteBuffer mon=le(bytes);
        int pid=mon.getInt(0), key=pid^mon.getInt(4);
        int g=32+12*EmeraldSave.ORDER[Integer.remainderUnsigned(pid,24)].indexOf('G');
        int id=(mon.getInt(g)^key)&65535;
        int[] curve=tables.experience[tables.growth[id]];
        int max=e.level==100?curve[100]:curve[e.level+1]-1;
        int xp=Math.max(p.experience(),Math.max(curve[e.level],Math.min(e.xp,max)));
        mon.putInt(g+4,xp^key);
        int sum=0;
        for(int i=32;i<80;i+=4) {
            int w=mon.getInt(i)^key;
            sum+=(w&65535)+(w>>>16);
        }
        mon.putShort(28,(short)sum);
        if(e.slot>=6)return;
        int hp=Short.toUnsignedInt(mon.getShort(86)), oldMax=Short.toUnsignedInt(mon.getShort(88));
        bytes[84]=(byte)e.level;
        if(!p.party())bytes[85]=(byte)255;
        for(int n=0;n<6;n++){
            int value=(2*tables.base[id][n]+((p.ivs()>>>(n*5))&31)+(int)((p.evs()>>>(8*n))&255)/4)*e.level/100;
            if(n==0){
                value=p.dex()==292?1:value+e.level+10;
                if(value<1 || value>1000)throw new IOException("HP inválido.");
                mon.putShort(86,(short)(p.party()?hp==0?0:Math.min(value,Math.max(1,hp+value-oldMax)):value));
            } else {
                value+=5;
                int up=p.nature()/5,down=p.nature()%5;
                if(up!=down)value=value*(up==n-1?110:down==n-1?90:100)/100;
            }
            mon.putShort(88+2*n,(short)value);
        }
    }

    // The pinned engine restores GBAS v2 between frame requests. Keep the complete previous
    // state, verify the two ranges against live RAM and change only the roster in the copy.
    static boolean apply(Gen3Runtime game,View from,View to) throws IOException {
        if(from.same(to))return true;
        if(!from.same(sample(game.linkPort())))return false;
        byte[] previous=game.protectRoster();
        int start=0xfc+0x244e9,box=0xfc+(from.address-0x02000000);
        if(previous.length!=684496 || to.address!=from.address || from.address<PC+4 || from.address>PC+0x80 ||
                to.party.length!=603 || to.boxes.length!=COUNT*80 ||
                !Arrays.equals(previous,start,start+603,from.party,0,603) ||
                !Arrays.equals(previous,box,box+COUNT*80,from.boxes,0,COUNT*80))
            throw new IOException("O estado atual difere da equipe em memória.");
        byte[] updated=previous.clone();
        System.arraycopy(to.party,0,updated,start,603);
        System.arraycopy(to.boxes,0,updated,box,COUNT*80);
        try {
            game.restoreRoster(updated);
            if(!to.same(sample(game.linkPort())))throw new IOException("Falha ao conferir a equipe.");
            game.checkpoint();
            return true;
        } catch(IOException error){
            game.restoreRoster(previous);
            if(!from.same(sample(game.linkPort())))throw new IOException("Restauração não confirmada.",error);
            throw error;
        }
    }
}
