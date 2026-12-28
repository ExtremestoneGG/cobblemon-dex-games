package io.github.extremestonegg.cobbleverse;

import java.util.*;
import net.minecraft.item.*;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/** A whitelist of lossless Minecraft equivalents, intersected with each engine's pockets. */
final class BagCatalog {
    private final Item[] byId=new Item[BagPort.LIMIT];
    private final Map<Item,Integer> byItem=new IdentityHashMap<>();

    BagCatalog(GameProfile game){
        boolean modern=game.ds()||game.ctr!=null;
        if(!modern){
            for(int id=1;id<=226;id++)if(id!=5)legacy(id,id);
        }else{
            for(int id=1;id<=12;id++)if(id!=5)legacy(id,id);
            add(13,"dusk_ball heal_ball quick_ball");
            for(int id=17;id<=29;id++)legacy(id,id-4);
            add(30,"fresh_water soda_pop lemonade moomoo_milk energy_powder energy_root heal_powder revival_herb ether max_ether elixir max_elixir lava_cookie berry_juice sacred_ash");
            add(45,"hp_up protein iron carbos calcium rare_candy pp_up zinc pp_max old_gateau");
            add(55,"guard_spec dire_hit x_attack x_defense x_speed x_accuracy x_sp_atk x_sp_def");
            add(80,"sun_stone moon_stone fire_stone thunder_stone water_stone leaf_stone");
            add(107,"shiny_stone dusk_stone dawn_stone oval_stone");
            for(int id=149;id<=183;id++)legacy(id,id-16);
            add(184,"occa_berry passho_berry wacan_berry rindo_berry yache_berry chople_berry kebia_berry shuca_berry coba_berry payapa_berry tanga_berry charti_berry kasib_berry haban_berry colbur_berry babiri_berry chilan_berry");
            add(201,"liechi_berry ganlon_berry salac_berry petaya_berry apicot_berry lansat_berry starf_berry enigma_berry micle_berry custap_berry jaboca_berry rowap_berry");
            add(492,"fast_ball level_ball lure_ball heavy_ball love_ball friend_ball moon_ball");
            add(686,"roseli_berry kee_berry maranga_berry");
            add(851,"beast_ball");
        }
    }
    private void legacy(int id,int old){
        ItemStack base=EmeraldCatalog.stack(old,null);
        if(base!=null&&!base.isEmpty()&&EmeraldCatalog.item(base,null)==old)put(id,base.getItem());
    }
    private void add(int start,String names){
        for(String name:names.split(" ")){
            Identifier key=Identifier.of("cobblemon",name);
            if(Registries.ITEM.containsId(key))put(start,Registries.ITEM.get(key));
            start++;
        }
    }
    private void put(int id,Item item){
        if(byItem.putIfAbsent(item,id)==null)byId[id]=item;
    }
    int id(ItemStack stack){
        if(stack.isEmpty()||!stack.getComponentChanges().isEmpty())return -1;
        return byItem.getOrDefault(stack.getItem(),-1);
    }
    Item item(int id){return byId[id];}
}
