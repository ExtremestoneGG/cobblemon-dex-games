package io.github.extremestonegg.cobbleverse;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.pokeball.PokeBalls;
import com.cobblemon.mod.common.pokeball.PokeBall;
import com.cobblemon.mod.common.api.abilities.Abilities;
import com.cobblemon.mod.common.api.moves.Moves;
import com.cobblemon.mod.common.api.pokemon.Natures;
import com.cobblemon.mod.common.api.pokemon.feature.StringSpeciesFeature;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.pokemon.status.Statuses;
import com.cobblemon.mod.common.pokemon.Gender;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

import java.io.IOException;
import java.util.*;

import static io.github.extremestonegg.cobbleverse.EmeraldAttributes.*;
import static io.github.extremestonegg.cobbleverse.CampaignStorage.*;

/** Runs on the integrated server. Each field tracks its own two last observations.
 * An outbound change stays pending until the real engine is observed with the new value. */
final class CampaignMirror {
    record Result(EmeraldLive.Edit edit,boolean dirty,boolean incoming,String notice){}
    // In Emerald the square precedes the triangle. Star, diamond and marking colors are local.
    private static final int[] MARK_ORDER={0,2,1,3};
    private static final int[] DS_MARK_ORDER={0,1,2,3,4,5};
    private static PokeBall ball(int index){
        return switch(index){
            case 1->PokeBalls.getMasterBall();case 2->PokeBalls.getUltraBall();
            case 3->PokeBalls.getGreatBall();case 4->PokeBalls.getPokeBall();
            case 5->PokeBalls.getSafariBall();case 6->PokeBalls.getNetBall();
            case 7->PokeBalls.getDiveBall();case 8->PokeBalls.getNestBall();
            case 9->PokeBalls.getRepeatBall();case 10->PokeBalls.getTimerBall();
            case 11->PokeBalls.getLuxuryBall();case 12->PokeBalls.getPremierBall();
            case 13->PokeBalls.getDuskBall();case 14->PokeBalls.getHealBall();
            case 15->PokeBalls.getQuickBall();case 16->PokeBalls.getCherishBall();
            case 17->PokeBalls.getFastBall();case 18->PokeBalls.getLevelBall();
            case 19->PokeBalls.getLureBall();case 20->PokeBalls.getHeavyBall();
            case 21->PokeBalls.getLoveBall();case 22->PokeBalls.getFriendBall();
            case 23->PokeBalls.getMoonBall();case 24->PokeBalls.getSportBall();
            case 25->PokeBalls.getParkBall();case 26->PokeBalls.getDreamBall();
            default->null;
        };
    }
    static int cocoon(Pokemon mon){
        if(mon.getSpecies().getNationalPokedexNumber()!=265)return 0;
        StringSpeciesFeature choice=mon.getFeature("cocoon_species");
        return choice==null?0:switch(choice.getValue()){
            case "silcoon"->266;
            case "cascoon"->268;
            default->0;
        };
    }
    private static int status(Pokemon mon){
        var s=mon.getStatus();
        if(s==null)return 0;
        var type=s.getStatus();
        return type==Statuses.SLEEP?1:type==Statuses.POISON?8:type==Statuses.BURN?16:
                type==Statuses.FROZEN?32:type==Statuses.PARALYSIS?64:type==Statuses.POISON_BADLY?128:-1;
    }

    private static long[] local(Pokemon mon,BlackCodec black){
        int[] order=black==null?MARK_ORDER:DS_MARK_ORDER;
        long[] v=new long[COUNT];
        v[DEX]=mon.getSpecies().getNationalPokedexNumber();
        v[XP]=mon.getExperience();v[LEVEL]=mon.getLevel();
        v[HP]=health(mon.getCurrentHealth(),mon.getMaxHealth());v[STATUS]=status(mon);
        v[FRIEND]=mon.getFriendship();
        for(int i=0;i<6;i++){
            Integer iv=mon.getIvs().get(STATS[i]),ev=mon.getEvs().get(STATS[i]);
            if(iv!=null)v[IV]|=(long)(iv&31)<<(5*i);
            if(ev!=null)v[EV]|=(long)(ev&255)<<(8*i);
        }
        v[NATURE]=Arrays.asList(NATURES).indexOf(mon.getNature().getName().getPath());
        v[GENDER]=mon.getGender()==Gender.GENDERLESS?-1:mon.getGender()==Gender.FEMALE?1:0;
        v[SHINY]=mon.getShiny()?1:0;
        for(int i=1;i<=(black==null?12:26);i++)if(mon.getCaughtBall()==ball(i)){v[BALL]=i;break;}
        var marks=mon.getMarkings();
        for(int i=0;i<order.length;i++)if(marks.size()>order[i] && marks.get(order[i])!=0)v[MARKS]|=1<<i;
        v[ITEM]=EmeraldCatalog.item(mon.heldItemNoCopy$common(),black);
        v[ABILITY]=EmeraldCatalog.ability(mon.getAbility().getName(),black);
        for(int i=0;i<4;i++){
            var m=mon.getMoveSet().get(i);
            if(m!=null)v[MOVE+i]=skill(m.getTemplate().getNum(),m.getCurrentPp(),m.getRaisedPpStages());
        }
        return v;
    }

    static boolean descendant(Species after,int before){
        for(int i=0;i<3 && after!=null;i++){
            if(after.getNationalPokedexNumber()==before)return true;
            var prev=after.getPreEvolution();
            after=prev==null?null:prev.getSpecies();
        }
        return false;
    }

    private static String name(Pokemon mon){return mon.getNickname()==null?"":mon.getNickname().getString();}

    static Result reconcile(NbtCompound ledger,CampaignPokemon p,Pokemon mon,EmeraldSave.Tables tables,
                            int dest,boolean fresh,boolean insert) throws IOException {
        String key="mirror_"+mon.getUuid();
        var old=ledger.getCompound(key);
        long[] lastGame=old.getLongArray("game"),lastLocal=old.getLongArray("local");
        boolean first=lastGame.length!=COUNT || lastLocal.length!=COUNT;
        var g=read(p,tables);
        var c=local(mon,tables.black);
        long[] target=g.clone(),desired=c.clone();
        String notice="";
        boolean evolved=c[DEX]!=g[DEX];
        boolean localEvolution=evolved && descendant(mon.getSpecies(),p.dex());
        if(evolved && !localEvolution && !descendant(PokemonSpecies.getByPokedexNumber(p.dex(),"cobblemon"),(int)c[DEX]))
            throw new IOException("As espécies divergiram. Confira a evolução.");
        int dex=(int)(localEvolution?c[DEX]:g[DEX]);
        if(dex<=0 || dex>=tables.species.length || tables.species[dex]==0 || mon.getForm()!=mon.getSpecies().getStandardForm())
            throw new IOException("Forma ou evolução indisponível no Emerald.");
        boolean localTraining=c[LEVEL]>g[LEVEL] || (c[LEVEL]==g[LEVEL] && c[XP]>g[XP]);
        boolean[] pending=new boolean[COUNT];
        int[] moves=new int[4];
        for(int i=0;i<4;i++)moves[i]=id(c[MOVE+i]);
        int[] adapted=CampaignMoves.adapt(tables,tables.species[dex],mon.getLevel(),moves,p.moves());
        for(int i=0;i<COUNT;i++){
            if((i==HP || i==STATUS) && (!p.party() || dest>=6) && !(dest<6 && dest>=0 && (!p.party() || insert)))continue;
            if(i>=MOVE && id(c[i])!=0 && !CampaignMoves.supported(tables,id(c[i]))){
                int replacement=adapted[i-MOVE];
                if(id(g[i])!=replacement)target[i]=skill(replacement,tables.pp[replacement],0);
                continue;
            }
            if(c[i]==g[i])continue;
            boolean gameChanged=!first && g[i]!=lastGame[i];
            boolean localChanged=!first && c[i]!=lastLocal[i];
            // Upgrade from 0.0.10: prefer healed HP and PP in Emerald but keep moves replaced by the player.
            boolean migrate=(i>=MOVE && id(c[i])!=id(g[i]) && id(c[i])!=0) || (i==ITEM && g[i]==0 && c[i]>0);
            boolean outbound=insert || (!fresh && (first?migrate:localChanged && !gameChanged));
            if(i==DEX)outbound=localEvolution;
            if(i==XP || i==LEVEL)outbound=localTraining;
            if(i==HP && !p.party())outbound=true;
            if(i==STATUS && !p.party())outbound=true;
            if(evolved && (i==ABILITY || i==GENDER || i==HP))outbound=localEvolution;
            if(i==BALL && ball((int)(outbound?c[i]:g[i]))==null){
                notice="Poké Bola sem equivalente. A original permanece no jogo de origem.";
                continue;
            }
            if(i==ITEM && (c[i]<0 || EmeraldCatalog.stack((int)g[i],tables.black)==null ||
                    (gameChanged && localChanged) || (first && g[i]!=0 && c[i]!=0 && !insert))){
                notice="Item sem equivalente ou em conflito. Mantido nos dois lados.";
                if(insert)throw new IOException("Retire o item incompatível antes de enviar.");
                continue;
            }
            if(i==ABILITY && outbound){
                int[] ab=tables.abilities[tables.species[dex]];
                if(c[i]!=ab[0] && c[i]!=ab[1] && (ab.length<3 || c[i]!=ab[2])){
                    continue;
                }
            }
            if(i==STATUS && c[i]<0)continue;
            if(i>=MOVE){
                int move=id(outbound?c[i]:g[i]);
                if(move!=0 && (move>=tables.pp.length || tables.pp[move]==0 || Moves.getByNumericalId(move)==null)){
                    continue;
                }
            }
            if(!outbound && !first && !gameChanged && !localChanged && !evolved)continue;
            if(outbound){
                target[i]=c[i];
                pending[i]=true;
            }else desired[i]=g[i];
        }

        String nick=name(mon),toGame=p.nickname(),toLocal=nick;
        if(!toGame.equals(nick)){
            if(insert || (!fresh && (first?!nick.isEmpty():!nick.equals(old.getString("nickname")) &&
                    toGame.equals(old.getString("original"))))){
                if(nick.matches("[a-zA-Z0-9 ]{0,10}"))toGame=nick;
                else notice="Apelido incompatível com o Emerald.";
            }else if(first || !toGame.equals(old.getString("original")))toLocal=toGame;
        }
        boolean write=!Arrays.equals(target,g) || !toGame.equals(p.nickname());
        Patch patch=null;
        boolean dirty=false;
        if(write && dest>=0){
            patch=patch(p,tables,target,toGame,mon.getUuid());
            String origin="origin_"+patch.source();
            if(!patch.source().equals(p.source())){
                if(ledger.containsUuid(origin) && !ledger.getUuid(origin).equals(mon.getUuid()))
                    throw new IOException("Já existe outro Pokémon com essa identidade.");
                if(!ledger.containsUuid(origin)){ledger.putUuid(origin,mon.getUuid());dirty=true;}
            }
        }
        boolean incoming=!Arrays.equals(c,desired) || !nick.equals(toLocal);
        if(incoming){
            apply(mon,c,desired,toLocal,tables.black);
            c=local(mon,tables.black);
        }
        // Cobblemon assigns this feature randomly. In Emerald the personality determines it.
        if(dex==265 && !insert){
            int branch=EmeraldMember.cocoon(EmeraldLive.le(p.boxed()).getInt(0));
            if(cocoon(mon)!=branch){
                new StringSpeciesFeature("cocoon_species",branch==266?"silcoon":"cascoon").apply(mon);
                mon.updateAspects();
            }
        }
        if(!insert && dest>=0){
            for(int i=0;i<COUNT;i++)if(pending[i])c[i]=first?g[i]:lastLocal[i];
            String baseline=toGame.equals(p.nickname())?name(mon):p.nickname();
            if(first || !Arrays.equals(lastGame,g) || !Arrays.equals(lastLocal,c)
                    || !baseline.equals(old.getString("nickname")) || !p.nickname().equals(old.getString("original"))){
                old.putLongArray("game",g);
                old.putLongArray("local",c);
                old.putString("nickname",baseline);
                old.putString("original",p.nickname());
                ledger.put(key,old);
                dirty=true;
            }
        }
        var edit=new EmeraldLive.Edit(p.source(),dest,(int)target[LEVEL],(int)target[XP],insert?p.boxed():null,patch);
        return new Result(edit,dirty,incoming,notice);
    }

    private static void apply(Pokemon mon,long[] c,long[] v,String nickname,BlackCodec black){
        int[] order=black==null?MARK_ORDER:DS_MARK_ORDER;
        if(v[DEX]!=c[DEX])mon.setSpecies(PokemonSpecies.getByPokedexNumber((int)v[DEX],"cobblemon"));
        if(v[SHINY]!=c[SHINY])mon.setShiny(v[SHINY]!=0);
        if(v[GENDER]!=c[GENDER])mon.setGender(v[GENDER]<0?Gender.GENDERLESS:v[GENDER]==1?Gender.FEMALE:Gender.MALE);
        if(v[NATURE]!=c[NATURE])mon.setNature(Natures.getNature(NATURES[(int)v[NATURE]]));
        for(int i=0;i<6;i++)if(v[IV]!=c[IV])mon.setIV(STATS[i],(int)(v[IV]>>>(5*i))&31);
        // Free EV capacity before moving points between stats.
        if(v[EV]!=c[EV]){
            for(var stat:STATS)mon.setEV(stat,0);
            for(int i=0;i<6;i++)mon.setEV(STATS[i],(int)(v[EV]>>>(8*i))&255);
        }
        if(v[LEVEL]!=c[LEVEL] || v[XP]!=c[XP]){
            mon.setExperienceAndUpdateLevel((int)v[XP]);
            if(mon.getLevel()!=v[LEVEL])mon.setLevel((int)v[LEVEL]);
        }
        if(v[ABILITY]!=c[ABILITY] || v[DEX]!=c[DEX]){
            String ability=EmeraldCatalog.ability((int)v[ABILITY],black);
            var template=ability==null?null:Abilities.get(ability);
            if(template!=null)mon.setAbility$common(template.create(false,Priority.NORMAL));
        }
        if(v[FRIEND]!=mon.getFriendship())mon.setFriendship((int)v[FRIEND],true);
        if(!nickname.equals(name(mon)))mon.setNickname(nickname.isEmpty()?null:Text.literal(nickname));
        if(!Arrays.equals(c,MOVE,COUNT,v,MOVE,COUNT) || v[DEX]!=c[DEX]){
            var set=mon.getMoveSet();
            for(int i=0;i<4;i++){
                long skill=v[MOVE+i];
                if(skill==c[MOVE+i] && v[DEX]==c[DEX])continue;
                var template=id(skill)==0?null:Moves.getByNumericalId(id(skill));
                if(template==null){
                    if(skill==0)set.setMove(i,null);
                    continue;
                }
                var move=template.create();
                move.setRaisedPpStages(ups(skill));
                move.setCurrentPp(Math.min(move.getMaxPp(),pp(skill)));
                set.setMove(i,move);
            }
            set.update();
        }
        if(v[BALL]!=c[BALL] && ball((int)v[BALL])!=null)mon.setCaughtBall(ball((int)v[BALL]));
        if(v[MARKS]!=c[MARKS]){
            var marks=new ArrayList<>(mon.getMarkings());
            while(marks.size()<6)marks.add(0);
            for(int i=0;i<order.length;i++){
                int idx=order[i];
                marks.set(idx,(v[MARKS]&(1<<i))==0?0:Math.max(1,marks.get(idx)));
            }
            mon.setMarkings(marks);
        }
        if(v[ITEM]!=c[ITEM]){
            var item=EmeraldCatalog.stack((int)v[ITEM],black);
            if(item!=null)mon.swapHeldItem(item,false,true);
        }
        if(v[HP]>=0 && health(mon.getCurrentHealth(),mon.getMaxHealth())!=v[HP])
            mon.setCurrentHealth(Math.min((int)v[HP],mon.getMaxHealth()));
        if(v[STATUS]!=status(mon)){
            var type=switch((int)v[STATUS]){
                case 1->Statuses.SLEEP;
                case 8->Statuses.POISON;
                case 16->Statuses.BURN;
                case 32->Statuses.FROZEN;
                case 64->Statuses.PARALYSIS;
                case 128->Statuses.POISON_BADLY;
                default->null;
            };
            if(type==null)mon.setStatus(null);else mon.applyStatus(type);
        }
    }
}
