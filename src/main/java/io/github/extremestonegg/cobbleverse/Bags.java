package io.github.extremestonegg.cobbleverse;

import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.screenhandler.v1.*;
import net.minecraft.entity.player.*;
import net.minecraft.item.*;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.*;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import java.util.*;

/** The icon is only a handle. Contents always belong to the opening player and edition. */
final class Bags {
    static final ExtendedScreenHandlerType<BagHandler,Integer> TYPE=
            new ExtendedScreenHandlerType<>(BagHandler::new,PacketCodecs.VAR_INT);
    static final Map<GameProfile,Item> ITEMS=new EnumMap<>(GameProfile.class);
    interface Source { BagAccess open(ServerPlayerEntity player,GameProfile edition); }
    static Source source;
    static String label(GameProfile game){
        return switch(game){
            case BLACK2->"Black 2";case WHITE2->"White 2";
            default->game.title();
        };
    }
    static void register(){
        Registry.register(Registries.SCREEN_HANDLER,Identifier.of("cobblegames","bag"),TYPE);
        for(var game:GameProfile.values()){
            var name="bag_"+game.name().toLowerCase(Locale.ROOT);
            var item=Registry.register(Registries.ITEM,Identifier.of("cobblegames",name),new Item(new Item.Settings().maxCount(1)));
            ITEMS.put(game,item);
        }
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(group->ITEMS.values().forEach(group::add));
        UseItemCallback.EVENT.register((p,world,hand)->{
            var held=p.getStackInHand(hand);
            for(var entry:ITEMS.entrySet())if(held.isOf(entry.getValue())){
                if(p instanceof ServerPlayerEntity player)open(player,entry.getKey());
                return TypedActionResult.success(held,world.isClient());
            }
            return TypedActionResult.pass(held);
        });
    }
    static void open(ServerPlayerEntity player,GameProfile game){
        var server=player.getServer();
        if(server==null||!player.isAlive()||player.isSpectator()||player.currentScreenHandler!=player.playerScreenHandler)return;
        if(source==null||!server.isSingleplayer()||!server.isHost(player.getGameProfile())){
            player.sendMessage(Text.literal("As mochilas exigem uma partida local."),true);return;
        }
        var access=source.open(player,game);
        if(access==null){player.sendMessage(Text.literal("Abra "+label(game)+" e chegue ao mapa para usar a mochila."),true);return;}
        var opened=player.openHandledScreen(new ExtendedScreenHandlerFactory<Integer>(){
            @Override public Text getDisplayName(){return ITEMS.get(game).getName();}
            @Override public Integer getScreenOpeningData(ServerPlayerEntity p){return game.ordinal();}
            @Override public ScreenHandler createMenu(int sync,PlayerInventory inv,PlayerEntity p){
                return new BagHandler(sync,inv,game,access);
            }
        });
        if(opened.isEmpty())access.close();
    }
}
