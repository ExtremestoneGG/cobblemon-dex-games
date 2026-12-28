package io.github.extremestonegg.cobbleverse;

import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import java.util.*;

/** IDs shared with the installed Cobblemon registry. No key items, mail or unknown modded stacks. */
final class EmeraldCatalog {
    private static final String[] ITEMS="""
            - master_ball ultra_ball great_ball poke_ball safari_ball net_ball dive_ball nest_ball repeat_ball
            timer_ball luxury_ball premier_ball potion antidote burn_heal ice_heal awakening paralyze_heal full_restore
            max_potion hyper_potion super_potion full_heal revive max_revive - - - moomoo_milk
            - energy_root heal_powder revival_herb ether max_ether elixir max_elixir lava_cookie -
            - - - - berry_juice - - - - -
            - - - - - - - - - -
            - - - hp_up protein iron carbos calcium rare_candy pp_up
            zinc pp_max - guard_spec dire_hit x_attack - x_speed x_accuracy -
            - - - - - - - - - -
            - - - sun_stone moon_stone fire_stone thunder_stone water_stone leaf_stone -
            - - - - - - - - - -
            - - - - - - - - - -
            - - - - - - - - - -
            - - - cheri_berry chesto_berry pecha_berry rawst_berry aspear_berry leppa_berry oran_berry
            persim_berry lum_berry sitrus_berry figy_berry wiki_berry mago_berry aguav_berry iapapa_berry razz_berry bluk_berry
            nanab_berry wepear_berry pinap_berry pomeg_berry kelpsy_berry qualot_berry hondew_berry grepa_berry tamato_berry cornn_berry
            magost_berry rabuta_berry nomel_berry spelon_berry pamtre_berry watmel_berry durin_berry belue_berry liechi_berry ganlon_berry
            salac_berry petaya_berry apicot_berry lansat_berry starf_berry enigma_berry - - - bright_powder
            white_herb - exp_share quick_claw soothe_bell mental_herb choice_band kings_rock silver_powder -
            cleanse_tag - deep_sea_tooth deep_sea_scale smoke_ball everstone focus_band lucky_egg scope_lens metal_coat
            leftovers dragon_scale light_ball soft_sand hard_stone miracle_seed black_glasses black_belt magnet mystic_water
            sharp_beak poison_barb never_melt_ice spell_tag twisted_spoon - dragon_fang silk_scarf upgrade shell_bell
            - - - metal_powder - - - - - -
            - - - - - - - - - -
            - - - - - - - - - -
            - - - - - - - - -
            """.strip().split("\\s+");
    private static final String[] ABILITIES="""
            none stench drizzle speedboost battlearmor sturdy damp limber sandveil static
            voltabsorb waterabsorb oblivious cloudnine compoundeyes insomnia colorchange immunity flashfire shielddust
            owntempo suctioncups intimidate shadowtag roughskin wonderguard levitate effectspore synchronize clearbody
            naturalcure lightningrod serenegrace swiftswim chlorophyll illuminate trace hugepower poisonpoint innerfocus
            magmaarmor waterveil magnetpull soundproof raindish sandstream pressure thickfat earlybird flamebody
            runaway keeneye hypercutter pickup truant hustle cutecharm plus minus forecast
            stickyhold shedskin guts marvelscale liquidooze overgrow blaze torrent swarm rockhead
            drought arenatrap vitalspirit whitesmoke purepower shellarmor cacophony airlock
            """.strip().split("\\s+");
    private static final Map<String,Integer> IDs=new HashMap<>();
    static {
        for(int i=1;i<ITEMS.length;i++)if(!ITEMS[i].equals("-"))IDs.put(ITEMS[i],i);
    }
    static int item(ItemStack stack,BlackCodec black){
        if(stack.isEmpty())return 0;
        Identifier name=Registries.ITEM.getId(stack.getItem());
        if(stack.getCount()!=1 || !name.getNamespace().equals("cobblemon") || !stack.getComponentChanges().isEmpty())return -1;
        return (black==null?IDs:black.itemIds).getOrDefault(name.getPath(),-1);
    }
    static ItemStack stack(int id,BlackCodec black){
        var items=black==null?ITEMS:black.items;
        if(id==0)return ItemStack.EMPTY;
        if(id<1 || id>=items.length || items[id]==null || items[id].equals("-"))return null;
        var key=Identifier.of("cobblemon",items[id]);
        return Registries.ITEM.containsId(key)?new ItemStack(Registries.ITEM.get(key)):null;
    }
    static String ability(int id,BlackCodec black){var list=black==null?ABILITIES:black.abilities;return id>0 && id<list.length?list[id]:null;}
    static int ability(String name,BlackCodec black){return Arrays.asList(black==null?ABILITIES:black.abilities).indexOf(name);}
}
