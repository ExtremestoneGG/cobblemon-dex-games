package io.github.extremestonegg.cobbleverse;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.*;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.util.DyeColor;
import net.minecraft.text.Text;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/** Physical entry point. No saves, identities or Pokémon are stored on the item. */
public final class Dexboy {
    private static final class Console extends Item {
        Console(){super(new Item.Settings().maxCount(1));}
        @Override public Text getName(ItemStack stack){
            for(var dye:DyeColor.values())if((caseColor(stack)&0xffffff)==color(dye))
                return super.getName(stack).copy().append(" • ").append(Text.translatable("color.minecraft."+dye.getName()));
            return super.getName(stack);
        }
    }
    public static final Item ITEM=new Console(),DS=new Console(),CTR=new Console();
    public static boolean dual(ItemStack item){return item.isOf(DS)||item.isOf(CTR);}
    static int caseColor(ItemStack stack){
        var paint=stack.get(DataComponentTypes.DYED_COLOR);
        return 0xff000000|(paint==null?0xf04650:paint.rgb());
    }
    private static int color(DyeColor dye){
        return switch(dye){
            case RED->0xf04650;
            case GREEN->0x47b97c;
            case YELLOW->0xffc544;
            case BLUE->0x4785e3;
            case PINK->0xed86b7;
            case WHITE->0xf2f3ee;
            case BLACK->0x555461;
            case ORANGE->0xff8e42;
            case MAGENTA->0xd75ccc;
            case LIGHT_BLUE->0x6dcbf1;
            case LIME->0x97d74d;
            case GRAY->0x6d7280;
            case LIGHT_GRAY->0xbdbec6;
            case CYAN->0x24aaa9;
            case PURPLE->0x9863da;
            case BROWN->0xa46a48;
        };
    }
    static ItemStack painted(ItemStack source,DyeColor dye){
        var result=source.copyWithCount(1);
        if(dye==DyeColor.RED)result.remove(DataComponentTypes.DYED_COLOR);
        else result.set(DataComponentTypes.DYED_COLOR,new DyedColorComponent(color(dye),false));
        return result;
    }
    static void register(){
        Registry.register(Registries.ITEM,Identifier.of("cobblegames","dex_3ds"),CTR);
        Registry.register(Registries.ITEM,Identifier.of("cobblegames","dex_ds"),DS);
        Registry.register(Registries.ITEM,Identifier.of("cobblegames","dexboy"),ITEM);
        Registry.register(Registries.RECIPE_SERIALIZER,Identifier.of("cobblegames","console_dye"),ConsoleDye.SERIALIZER);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries->{
            for(var console:new Item[]{ITEM,DS,CTR}){
                entries.add(console);
                for(var dye:DyeColor.values())if(dye!=DyeColor.RED)entries.add(painted(new ItemStack(console),dye));
            }
        });
    }
    static void supply(ServerPlayerEntity player){
        supply(player,ITEM);supply(player,DS);supply(player,CTR);
    }
    private static void supply(ServerPlayerEntity player,Item device){
        var inv=player.getInventory();
        for(int i=0;i<inv.size();i++)if(inv.getStack(i).isOf(device))return;
        if(inv.getEmptySlot()!=-1)player.giveItemStack(new ItemStack(device));
    }
}
