package io.github.extremestonegg.cobbleverse;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokemon.Natures;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import com.cobblemon.mod.common.api.storage.pc.PCPosition;
import com.cobblemon.mod.common.api.storage.pc.PCStore;
import com.cobblemon.mod.common.api.storage.pc.link.PCLinkManager;
import com.cobblemon.mod.common.pokemon.Gender;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.PersistentState;

import java.util.*;

/** Integrated server only. One ledger per world, campaign and owner. No client packets granting Pokémon. */
final class CampaignStorage extends PersistentState {
    private static final Type<CampaignStorage> TYPE = new Type<>(CampaignStorage::new,
            (tag,registry) -> new CampaignStorage(tag.getCompound("Campaigns")), null);
    static final Stats[] STATS = {Stats.HP, Stats.ATTACK, Stats.DEFENCE, Stats.SPEED,
            Stats.SPECIAL_ATTACK, Stats.SPECIAL_DEFENCE};
    static final String[] NATURES = ("hardy lonely brave adamant naughty bold docile relaxed impish lax " +
            "timid hasty serious jolly naive modest mild quiet bashful rash calm gentle sassy careful quirky").split(" ");
    private final NbtCompound campaigns;
    private CampaignStorage(){ this(new NbtCompound()); }
    private CampaignStorage(NbtCompound campaigns){this.campaigns=campaigns;}
    @Override public NbtCompound writeNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registry) {
        tag.put("Campaigns",campaigns.copy());
        return tag;
    }

    record Update(int box, Set<Integer> pages, int added, int moved, int updated, List<EmeraldLive.Edit> edits, String notice) {}
    private record Pair(CampaignPokemon entry, Pokemon mon, int localSlot) {}
    private static final int NEW=-2, PARKED=-1;

    // A deposit can be followed by a move to the common PC before the native
    // party shift has been acknowledged. Never undo either player's reordering.
    private static boolean compactAfterDeposit(List<Pair> pairs){
        boolean deposited=false;
        int previous=-1,expected=0;
        for(var p:pairs){
            if(p.localSlot==PARKED && !p.entry.party()){deposited=true;continue;}
            if(p.localSlot<0)return false;
            if(p.entry.party()){
                if(p.localSlot>=6 || p.localSlot<=previous || p.entry.slot()!=expected++)return false;
                previous=p.localSlot;
            }else if(p.entry.slot()!=p.localSlot)return false;
        }
        return deposited && expected>0;
    }

    private static CampaignStorage world(ServerPlayerEntity player){
        var server=player.getServer();
        if(server==null || !server.isOnThread() || !server.isSingleplayer() || !server.isHost(player.getGameProfile()))
            throw new IllegalStateException("A integração exige o dono do mundo local.");
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE,"cobblegames_imports");
    }
    static GameProfile selected(ServerPlayerEntity player){
        var name=world(player).campaigns.getString(player.getUuid()+"/active");
        for(var game:GameProfile.values())if(game.title().equals(name))return game;
        return GameProfile.EMERALD;
    }

    /** Server-thread snapshot. Only pages owned by this PC are eligible for a theme. */
    static Map<Integer,GameProfile> themes(ServerPlayerEntity player,UUID pc){
        var ledger=world(player).campaigns;
        var result=new HashMap<Integer,GameProfile>();
        for(var game:GameProfile.values()){
            var book=ledger.getCompound(player.getUuid()+"/"+game.title());
            if(!book.containsUuid("pc") || !pc.equals(book.getUuid("pc")))continue;
            for(int i=0;i<32;i++)if(book.contains("box_"+i))
                result.put(book.getInt("box_"+i),game);
        }
        return Map.copyOf(result);
    }

    private static void unique(Set<UUID> seen,Pokemon mon){
        if(mon==null)return;
        String marker=mon.getPersistentData().getString("cobblegames_id");
        if(!seen.add(mon.getUuid()) || (!marker.isEmpty() && !marker.equals(mon.getUuid().toString())))
            throw new IllegalStateException("Identidade repetida. O vínculo foi pausado para proteger a equipe.");
    }
    static void checkIdentity(com.cobblemon.mod.common.api.storage.party.PlayerPartyStore party,PCStore pc){
        Set<UUID> seen=new HashSet<>();
        for(int i=0;i<6;i++)unique(seen,party.get(i));
        for(var box:pc.getBoxes())for(int i=0;i<30;i++)unique(seen,box.get(i));
        for(var mon:pc.getBackupStore())unique(seen,mon);
    }
    static void checkSwitch(ServerPlayerEntity player,GameProfile target){
        if(selected(player)==target)return;
        if(PCLinkManager.INSTANCE.getLink(player.getUuid())!=null ||
                com.cobblemon.mod.common.battles.BattleRegistry.getBattleByParticipatingPlayer(player)!=null)
            throw new IllegalStateException("Feche o PC ou termine a batalha antes de trocar.");
    }

    // The only live instance of each inactive party member stays in the real PC.
    // Remember UUIDs only, never serialized clones of a Pokémon.
    static void select(ServerPlayerEntity player,GameProfile target){
        var state=world(player);
        String prefix=player.getUuid()+"/";
        var current=selected(player);
        if(current==target)return;
        checkSwitch(player,target);
        var stores=Cobblemon.INSTANCE.getStorage();
        var pc=stores.getPC(player);
        var party=stores.getParty(player);
        checkIdentity(party,pc);
        var reserved=new HashSet<Integer>();
        for(var profile:GameProfile.values()){
            var ledger=state.campaigns.getCompound(prefix+profile.title());
            if(ledger.containsUuid("pc") && !ledger.getUuid("pc").equals(pc.getUuid()))
                throw new IllegalStateException("PC diferente do vinculado à campanha.");
            for(int i=0;i<32;i++)if(ledger.contains("box_"+i))reserved.add(ledger.getInt("box_"+i));
        }
        var prev=new NbtCompound();
        var next=state.campaigns.getCompound(prefix+"rest/"+target.title());
        var old=new LinkedHashMap<Integer,Pokemon>();
        var ready=new LinkedHashMap<Integer,Pokemon>();
        var places=new HashMap<UUID,PCPosition>();
        var free=new ArrayDeque<PCPosition>();
        for(int i=0;i<pc.getBoxes().size();i++)if(!reserved.contains(i)){
            var box=pc.getBoxes().get(i);
            for(int j=0;j<30;j++){
                var mon=box.get(j);
                if(mon==null){if(free.size()<6)free.add(new PCPosition(i,j));}
                else places.put(mon.getUuid(),new PCPosition(i,j));
            }
        }
        for(int i=0;i<6;i++){
            var mon=party.get(i);
            if(mon==null)continue;
            if(free.isEmpty())throw new IllegalStateException("Libere espaço no PC comum para trocar de jogo.");
            prev.putUuid("s"+i,mon.getUuid());
            old.put(i,mon);
            places.put(mon.getUuid(),free.remove());
        }
        Set<UUID> requested=new HashSet<>();
        for(int i=0;i<6;i++)if(next.containsUuid("s"+i)){
            UUID id=next.getUuid("s"+i);
            if(!requested.add(id))throw new IllegalStateException("Equipe arquivada inválida.");
            var place=places.get(id);
            if(place==null)continue; // Released or already in a campaign box. Never recreate.
            var mon=pc.get(place);
            if(mon==null)mon=old.values().stream().filter(p->p.getUuid().equals(id)).findFirst().orElseThrow();
            ready.put(i,mon);
        }
        try{
            for(var m:old.values()){
                m.recall();party.remove(m);
                if(party.get(m.getUuid())!=null)throw new IllegalStateException("A equipe mudou.");
                pc.set(places.get(m.getUuid()),m);
                if(pc.get(m.getUuid())!=m)throw new IllegalStateException("O PC recusou a equipe.");
            }
            for(var pair:ready.entrySet()){
                var m=pair.getValue();
                pc.remove(m);
                if(pc.get(m.getUuid())!=null)throw new IllegalStateException("O PC mudou.");
                party.set(pair.getKey(),m);
                if(party.get(pair.getKey())!=m)throw new IllegalStateException("A equipe recusou a troca.");
            }
            checkIdentity(party,pc);
        }catch(RuntimeException failure){
            for(var m:ready.values()){
                if(party.get(m.getUuid())==m)party.remove(m);
                if(!old.containsValue(m) && pc.get(m.getUuid())==null)pc.set(places.get(m.getUuid()),m);
            }
            old.forEach((index,m)->{
                if(pc.get(m.getUuid())==m)pc.remove(m);
                if(party.get(m.getUuid())==null && pc.get(m.getUuid())==null)party.set(index,m);
            });
            throw failure;
        }
        state.campaigns.put(prefix+"rest/"+current.title(),prev);
        state.campaigns.putString(prefix+"active",target.title());
        state.markDirty();
    }

    static Update sync(ServerPlayerEntity player,String game,List<CampaignPokemon> members,
                       EmeraldSave.Tables tables,byte[] trainer) {
        var server=player.getServer();
        if(server==null || !server.isOnThread() || !server.isSingleplayer() || !server.isHost(player.getGameProfile()))
            throw new IllegalStateException("A integração exige o dono do mundo local.");
        var state=world(player);
        if(!selected(player).title().equals(game))return null;
        var stores=Cobblemon.INSTANCE.getStorage();
        var pc=stores.getPC(player);
        var party=stores.getParty(player);
        checkIdentity(party,pc);
        String key=player.getUuid()+"/"+game;
        if(!state.campaigns.contains(key)){
            state.campaigns.put(key,new NbtCompound());
            state.markDirty();
        }
        var ledger=state.campaigns.getCompound(key);
        boolean open=PCLinkManager.INSTANCE.getLink(player.getUuid())!=null;
        if(open && !ledger.contains("box_0"))return null;
        int box=state.ensureBox(pc,game,ledger,0);
        if(members.isEmpty())return new Update(box+1,Set.of(box),0,0,0,List.of(),"");
        if(com.cobblemon.mod.common.battles.BattleRegistry.getBattleByParticipatingPlayer(player)!=null)return null;
        var pages=new TreeMap<Integer,Integer>();
        pages.put(0,box);
        for(int i=1;i<32;i++)if(ledger.contains("box_"+i))pages.put(i,state.ensureBox(pc,game,ledger,i));
        for(var p:members)if(!p.party()){
            int page=p.position()/30;
            if(open && !pages.containsKey(page))return null;
            pages.computeIfAbsent(page,n->state.ensureBox(pc,game,ledger,n));
        }
        var campaignBoxes=new HashSet<>(pages.values());
        for(var other:GameProfile.values()){
            var stored=state.campaigns.getCompound(player.getUuid()+"/"+other.title());
            for(int i=0;i<32;i++)if(stored.contains("box_"+i))campaignBoxes.add(stored.getInt("box_"+i));
        }
        class Slots {
            PCPosition pos(int slot){return new PCPosition(pages.get((slot-6)/30),(slot-6)%30);}
            Pokemon get(int slot){return slot<6?party.get(slot):pc.get(pos(slot));}
            void set(int slot,Pokemon mon){
                if(get(slot)!=null)throw new IllegalStateException("Destino ocupado. Alteração cancelada.");
                if(slot<6)party.set(slot,mon);else pc.set(pos(slot),mon);
                if(get(slot)!=mon)throw new IllegalStateException("O PC recusou a mudança.");
            }
            void remove(int slot,Pokemon mon){
                if(get(slot)!=mon)throw new IllegalStateException("A equipe mudou.");
                mon.recall();
                if(slot<6)party.remove(mon);else pc.remove(mon);
                if(get(slot)==mon)throw new IllegalStateException("A movimentação foi recusada.");
            }
            void park(int slot,Pokemon mon) {
                PCPosition free=null;
                for(int i=0;i<pc.getBoxes().size();i++)if(!campaignBoxes.contains(i)){
                    free=pc.getBoxes().get(i).getFirstAvailablePosition();
                    if(free!=null)break;
                }
                if(free==null || pc.get(free)!=null)throw new IllegalStateException("Libere uma vaga no PC comum.");
                remove(slot,mon);
                try {
                    pc.set(free,mon);
                    if(pc.get(free)!=mon)throw new IllegalStateException("O PC não confirmou o depósito.");
                }catch(RuntimeException ex){
                    if(pc.get(mon.getUuid())==null && get(slot)==null)set(slot,mon);
                    throw ex;
                }
                var text=mon.getSpecies().getName()+" guardado na box comum "+(free.getBox()+1)+".";
                CobbleverseClient.LOG.info(game+" | {}",text);
            }
        }
        Slots slots=new Slots();
        var positions=new HashMap<UUID,Integer>();
        for(int i=0;i<6;i++)if(party.get(i)!=null)positions.put(party.get(i).getUuid(),i);
        for(var page:pages.entrySet()){
            var b=pc.getBoxes().get(page.getValue());
            for(int i=0;i<30;i++)if(b.get(i)!=null)positions.put(b.get(i).getUuid(),6+page.getKey()*30+i);
        }
        int added=0,moved=0,updated=0;
        boolean gameMoved=false,localMoved=false;
        String notice="";
        var pairs=new ArrayList<Pair>();
        var linked=new HashSet<UUID>();
        for(var data:members){
            String origin="origin_"+data.source();
            UUID id=ledger.containsUuid(origin)?ledger.getUuid(origin):data.identity(game,player.getUuid());
            if(!linked.add(id))throw new IllegalStateException("Há duas entradas para o mesmo Pokémon.");
            String name="slot_"+id;
            Integer location=positions.get(id);
            Pokemon mon;
            if(location==null){
                mon=pc.get(id);
                if(mon!=null && ledger.contains(name)){
                    location=PARKED;
                }else{
                    if(ledger.contains(name) || mon!=null || pc.getBackupStore().get(id)!=null){
                        if(open)return null;
                        throw new IllegalStateException("Pokémon vinculado fora do PC. Sincronização em espera.");
                    }
                    mon=create(data,game,id,player);
                    if(mon==null){
                        notice="Espécie "+data.dex()+" indisponível no Cobblemon. Os outros continuam vinculados.";
                        continue;
                    }
                    location=NEW;
                    added++;
                }
            }else mon=slots.get(location);
            if(!ledger.containsUuid(origin)){
                ledger.putUuid(origin,id);
                state.markDirty();
            }
            if(ledger.contains(name)){
                int old=ledger.getInt(name);
                // A confirmed deposit can coexist with Emerald compacting the remaining party.
                if(location!=data.slot()){
                    gameMoved|=data.slot()!=old;
                    localMoved|=location!=old;
                }
            }else if(location!=NEW && location!=data.slot()){
                // A native capture can occupy a gap. The engine acknowledges it in compact party order.
                if(location>=6 || !data.party())
                    throw new IllegalStateException("Posição anterior não confirmada.");
                gameMoved=true;
            }
            pairs.add(new Pair(data,mon,location));
        }
        if(gameMoved && localMoved && !compactAfterDeposit(pairs))
            throw new IllegalStateException("As duas equipes mudaram. Alinhe as posições para retomar.");
        var relocating=new ArrayList<Pair>();
        var reserved=new HashSet<Integer>();
        for(var pair:pairs) {
            int dest=localMoved && pair.localSlot!=NEW ? pair.localSlot : pair.entry.slot();
            if(dest!=PARKED && !reserved.add(dest))throw new IllegalStateException("Duas alterações disputam a mesma posição.");
            if(pair.localSlot!=dest)relocating.add(pair);
        }
        // The first roster takes priority over the vanilla starter, which stays recoverable in a normal box.
        if(open && !relocating.isEmpty())return null;
        var starter=Cobblemon.INSTANCE.getPlayerDataManager().getGenericData(player).getStarterUUID();
        if(!ledger.getBoolean("started") && starter!=null && positions.getOrDefault(starter,6)<6 && !linked.contains(starter)){
            int index=positions.get(starter);
            slots.park(index,slots.get(index));
            positions.remove(starter);
        }
        for(var p:relocating){
            var occupant=slots.get(p.entry.slot());
            if(occupant!=null && relocating.stream().noneMatch(q->q.mon==occupant)){
                if(linked.contains(occupant.getUuid()))throw new IllegalStateException("Posição ocupada por outro integrante.");
                slots.park(p.entry.slot(),occupant);
                positions.remove(occupant.getUuid());
            }
        }
        try {
            for(var p:relocating)if(p.localSlot>=0){slots.remove(p.localSlot,p.mon);moved++;}
            for(var p:relocating)slots.set(p.entry.slot(),p.mon);
        }catch(RuntimeException ex){
            for(var p:relocating)if(slots.get(p.entry.slot())==p.mon)slots.remove(p.entry.slot(),p.mon);
            for(var p:relocating)if(p.localSlot>=0 && slots.get(p.localSlot)==null)slots.set(p.localSlot,p.mon);
            throw ex;
        }
        if(!ledger.getBoolean("started")){ledger.putBoolean("started",true);state.markDirty();}
        var edits=new ArrayList<EmeraldLive.Edit>();
        boolean write=false;
        for(var p:pairs){
            var data=p.entry;
            var mon=p.mon;
            int dest=localMoved && p.localSlot!=NEW?p.localSlot:data.slot();
            String name="slot_"+mon.getUuid();
            if(dest==data.slot() && mon.getPersistentData().getString("cobblegames_id").isEmpty())
                mon.getPersistentData().putString("cobblegames_id",mon.getUuid().toString());
            if(dest==data.slot() && (!ledger.contains(name) || ledger.getInt(name)!=dest)){
                ledger.putInt(name,dest);
                state.markDirty();
            }
            if(tables!=null&&tables.profile.ctr!=null&&!ledger.getBoolean("field_"+mon.getUuid())){
                ledger.putBoolean("field_"+mon.getUuid(),true);
                state.markDirty();
            }
            if(dest==PARKED){
                ledger.putByteArray("record_"+mon.getUuid(),data.boxed());
                state.markDirty();
                edits.add(new EmeraldLive.Edit(data.source(),dest,data.level(),data.experience()));
                write=true;
                continue;
            }
            try{
                var mirror=CampaignMirror.reconcile(ledger,data,mon,tables,dest,p.localSlot==NEW,false);
                if(mirror.dirty())state.markDirty();
                if(mirror.incoming())updated++;
                if(!mirror.notice().isEmpty())notice=mon.getSpecies().getName()+" • "+mirror.notice();
                write|=dest!=data.slot() || mirror.edit().patch()!=null;
                edits.add(mirror.edit());
            }catch(java.io.IOException ex){
                notice=mon.getSpecies().getName()+" • "+ex.getMessage();
                edits.add(new EmeraldLive.Edit(data.source(),dest,data.level(),data.experience()));
                write|=dest!=data.slot();
            }
        }
        boolean newOrigin=false;
        if(tables!=null && trainer!=null && pairs.size()==members.size()) {
            var sources=new HashSet<String>();
            members.forEach(p->sources.add(p.source()));
            for(var place:positions.entrySet()){
                var id=place.getKey();
                if(linked.contains(id))continue;
                int dest=place.getValue();
                var mon=slots.get(dest);
                if(mon==null || !mon.getUuid().equals(id) || reserved.contains(dest))continue;
                try{
                    var original=ledger.getByteArray("record_"+id);
                    CampaignPokemon entry;
                    if(tables.black!=null){
                        if(original.length==tables.black.recordBytes)entry=BlackRoster.decode(original,false,0,tables);
                        else if(!ledger.contains("slot_"+id))entry=BlackRoster.create(nativeData(mon),trainer,tables,CampaignMirror.cocoon(mon));
                        else if(tables.profile.ctr!=null&&dest<6&&!ledger.getBoolean("field_"+id)){
                            // Recover .23 captures once. A stale buffer alone must never recreate
                            // a Pokémon. Require its actual Cobblemon UUID and recorded origin too.
                            entry=null;
                            for(var candidate:tables.black.stagedParty.values()){
                                String origin="origin_"+candidate.source();
                                if(ledger.containsUuid(origin)&&id.equals(ledger.getUuid(origin))&&
                                        ledger.getInt("slot_"+id)==candidate.position()){
                                    entry=candidate;break;
                                }
                            }
                            if(entry==null)throw new java.io.IOException("A origem do integrante ainda não foi confirmada.");
                        }
                        else throw new java.io.IOException("O integrante saiu da partida do DS.");
                        if(!CampaignMirror.descendant(mon.getSpecies(),entry.dex()))throw new java.io.IOException("Espécie incompatível com este jogo.");
                    }else if(original.length==80){
                        entry=EmeraldSave.decode(EmeraldLive.le(original),0,tables,false,0);
                        if(entry==null || !CampaignMirror.descendant(mon.getSpecies(),entry.dex()))
                            throw new java.io.IOException("A forma ou a espécie mudou fora de "+game+".");
                    }else if(!ledger.contains("slot_"+id)){
                        entry=EmeraldMember.encode(nativeData(mon),trainer,tables,CampaignMirror.cocoon(mon));
                    }else{
                        throw new java.io.IOException("Este integrante não consta mais na partida de "+game+".");
                    }
                    String keyOrigin="origin_"+entry.source();
                    if(!sources.add(entry.source()) || (ledger.containsUuid(keyOrigin) && !ledger.getUuid(keyOrigin).equals(id)))
                        throw new java.io.IOException("Identidade já vinculada.");
                    var mirror=CampaignMirror.reconcile(ledger,entry,mon,tables,dest,false,true);
                    if(!ledger.containsUuid(keyOrigin)){
                        ledger.putUuid(keyOrigin,id);
                        mon.getPersistentData().putString("cobblegames_id",id.toString());
                        state.markDirty();
                        newOrigin=true;
                    }
                    if(!mirror.notice().isEmpty())notice=mon.getSpecies().getName()+" • "+mirror.notice();
                    state.markDirty();
                    reserved.add(dest);
                    edits.add(mirror.edit());
                    write=true;
                }catch(java.io.IOException ex){
                    notice=mon.getSpecies().getName()+" • "+ex.getMessage();
                }
            }
        }
        // Persist the whole batch of new origins before sending records to the game.
        if(newOrigin)server.getOverworld().getPersistentStateManager().save();
        int n=0;
        for(var e:edits)if(e.slot()>=0 && e.slot()<6)n++;
        if(n==0){notice="Deixe um Pokémon na equipe enquanto "+game+" estiver ativo.";write=false;}
        for(int i=0;i<n;i++)if(!reserved.contains(i)){
            // A Cobblemon party can have gaps. Emerald party records cannot.
            var compact=edits.stream().filter(e->e.slot()>=0 && e.slot()<6)
                    .sorted(Comparator.comparingInt(EmeraldLive.Edit::slot)).toList();
            for(int slot=0;slot<compact.size();slot++){
                var e=compact.get(slot);
                edits.set(edits.indexOf(e),e.at(slot));
            }
            break;
        }
        // Never construct a partial write when an unrecognized record is present.
        return new Update(box+1,Set.copyOf(pages.values()),added,moved,updated,write && pairs.size()==members.size()?List.copyOf(edits):List.of(),notice);
    }

    private static EmeraldMember.Native nativeData(Pokemon mon) throws java.io.IOException {
        if(mon.getForm()!=mon.getSpecies().getStandardForm() || mon.isBattleClone())
            throw new java.io.IOException("Forma incompatível com este jogo.");
        int ivs=0;
        long evs=0;
        for(int i=0;i<6;i++){
            Integer iv=mon.getIvs().get(STATS[i]),ev=mon.getEvs().get(STATS[i]);
            if(iv!=null)ivs|=(iv&31)<<(5*i);
            if(ev!=null)evs|=(long)(ev&255)<<(8*i);
        }
        int nature=Arrays.asList(NATURES).indexOf(mon.getNature().getName().getPath());
        int gender=mon.getGender()==Gender.GENDERLESS?-1:mon.getGender()==Gender.FEMALE?1:0;
        int[] moves=mon.getMoveSet().getMoves().stream().mapToInt(m->m.getTemplate().getNum()).toArray();
        return new EmeraldMember.Native(mon.getUuid(),mon.getSpecies().getNationalPokedexNumber(),mon.getLevel(),
                mon.getExperience(),gender,mon.getShiny(),nature,mon.getFriendship(),ivs,evs,moves,
                mon.getNickname()==null?"":mon.getNickname().getString());
    }

    private int ensureBox(PCStore pc,String game,NbtCompound ledger,int page) {
        String key="box_"+page;
        var boxes=pc.getBoxes();
        if(ledger.contains(key)){
            int index=ledger.getInt(key);
            if(index<0 || index>=boxes.size() || !pc.getUuid().equals(ledger.getUuid("pc")))
                throw new IllegalStateException("O PC mudou. Confira as boxes antes de importar.");
            return index;
        }
        int index=boxes.size();
        if(index>=255 || pc.getBackupStore().iterator().hasNext())
            throw new IllegalStateException("O PC tem limite ou Pokémon em recuperação.");
        String label=page==0?game:game+" "+(page+1);
        if(boxes.stream().anyMatch(b->label.equalsIgnoreCase(b.getName())))
            throw new IllegalStateException("Já existe uma box chamada "+label+". Renomeie-a para liberar esse nome.");
        // Growing by one cannot evict anything. Keep the new capacity across world reloads.
        pc.resize(index+1,true,p->{throw new IllegalStateException("Redução de PC inesperada");});
        var extra=boxes.get(index);
        extra.initialize();
        extra.setName(label);
        ledger.putInt(key,index);
        ledger.putUuid("pc",pc.getUuid());
        markDirty();
        for(var observer:pc.getObservingPlayers())pc.sendTo(observer);
        return index;
    }

    private static Pokemon create(CampaignPokemon record,String game,UUID id,ServerPlayerEntity player) {
        var species=PokemonSpecies.getByPokedexNumber(record.dex(),"cobblemon");
        // A species can have battle data before it has a 3D model, e.g. Wurmple.
        if(species==null)return null;
        var mon=species.create(record.level());
        mon.setUuid(id);
        mon.setOriginalTrainer(player.getUuid());
        mon.setShiny(record.shiny());
        mon.setGender(record.gender()<0?Gender.GENDERLESS:record.gender()==1?Gender.FEMALE:Gender.MALE);
        var nature=Natures.getNature(NATURES[record.nature()]);
        if(nature!=null)mon.setNature(nature);
        for(int i=0;i<STATS.length;i++){
            mon.setIV(STATS[i],(record.ivs()>>>(5*i))&31);
            mon.setEV(STATS[i],(int)(record.evs()>>>(8*i))&255);
        }
        mon.setExperienceAndUpdateLevel(record.experience());
        if(mon.getLevel()!=record.level())mon.setLevel(record.level());
        mon.setFriendship(record.friendship(),true);
        if(!record.nickname().isEmpty())mon.setNickname(net.minecraft.text.Text.literal(record.nickname()));
        mon.heal();
        var set=mon.getMoveSet();
        boolean cleared=false;
        for(int i=0;i<4;i++){
            if(record.moves()[i]==0)continue;
            var template=com.cobblemon.mod.common.api.moves.Moves.getByNumericalId(record.moves()[i]);
            if(template==null)continue;
            if(!cleared){set.clear();cleared=true;}
            var move=template.create();
            move.setCurrentPp(Math.min(template.getPp(),record.pp()[i]));
            set.setMove(i,move);
        }
        if(record.hp()>=0)mon.setCurrentHealth(Math.min(record.hp(),mon.getMaxHealth()));
        mon.getPersistentData().putString("cobblegames_origin",game);
        mon.getPersistentData().putString("cobblegames_id",id.toString());
        return mon;
    }
}
