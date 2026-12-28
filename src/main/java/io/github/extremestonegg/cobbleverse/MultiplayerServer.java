package io.github.extremestonegg.cobbleverse;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Private pairing over the existing Fabric connection, scoped to one server instance. */
final class MultiplayerServer {
    record Request(LinkRoom.Action action,String game,int pin,long room) implements CustomPayload {
        static final Id<Request> ID=new Id<>(Identifier.of("cobblegames","pair_v1"));
        static final PacketCodec<RegistryByteBuf,Request> CODEC=PacketCodec.ofStatic(
                (buf,p)->{
                    buf.writeEnumConstant(p.action);buf.writeString(p.game,24);
                    buf.writeInt(p.pin);buf.writeLong(p.room);
                },buf->new Request(buf.readEnumConstant(LinkRoom.Action.class),buf.readString(24),
                        buf.readInt(),buf.readLong()));
        public Id<Request> getId(){return ID;}
        @Override public String toString(){return "PairRequest["+action+"]";}
    }
    record Reply(LinkRoom.State state,String game,int pin,long room,String peer) implements CustomPayload {
        static final Id<Reply> ID=new Id<>(Identifier.of("cobblegames","pair_result_v1"));
        static final PacketCodec<RegistryByteBuf,Reply> CODEC=PacketCodec.ofStatic(
                (buf,p)->{
                    buf.writeEnumConstant(p.state);buf.writeString(p.game,24);
                    buf.writeInt(p.pin);buf.writeLong(p.room);buf.writeString(p.peer,16);
                },buf->new Reply(buf.readEnumConstant(LinkRoom.State.class),buf.readString(24),
                        buf.readInt(),buf.readLong(),buf.readString(16)));
        public Id<Reply> getId(){return ID;}
        @Override public String toString(){return "PairReply["+state+"]";}
    }

    private final LinkRoom rooms=new LinkRoom();
    private final BiConsumer<MinecraftServer,ServerPlayerEntity> hide;
    MultiplayerServer(BiConsumer<MinecraftServer,ServerPlayerEntity> hide){this.hide=hide;}
    boolean privateScreen(UUID player){return rooms.privateScreen(player);}

    void register(){
        PayloadTypeRegistry.playC2S().register(Request.ID,Request.CODEC);
        PayloadTypeRegistry.playS2C().register(Reply.ID,Reply.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Request.ID,(p,ctx)->{
            var player=ctx.player();
            if(!ServerPlayNetworking.canSend(player,Reply.ID))return;
            if(player.isSpectator()||!player.isAlive()){
                deliver(ctx.server(),rooms.leave(player.getUuid()));
                return;
            }
            GameProfile game;
            try{game=GameProfile.valueOf(p.game());}
            catch(IllegalArgumentException invalid){return;}
            deliver(ctx.server(),rooms.request(player.getUuid(),game,p.action(),p.pin(),p.room(),Util.getMeasuringTimeMs()));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->
                deliver(server,rooms.leave(handler.player.getUuid())));
        ServerTickEvents.END_SERVER_TICK.register(server->{
            if(server.getTicks()%20==0)deliver(server,rooms.sweep(Util.getMeasuringTimeMs()));
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server->rooms.clear());
    }
    private void deliver(MinecraftServer server,List<LinkRoom.Notice> notices){
        var manager=server.getPlayerManager();
        for(var notice:notices){
            var player=manager.getPlayer(notice.to());
            if(player==null || !ServerPlayNetworking.canSend(player,Reply.ID))continue;
            if(notice.state()==LinkRoom.State.INVITE || notice.state()==LinkRoom.State.WAITING)
                hide.accept(server,player);
            var peer=notice.peer()==null?null:manager.getPlayer(notice.peer());
            String name=peer==null?"":peer.getGameProfile().getName();
            if(name.length()>16)name=name.substring(0,16);
            ServerPlayNetworking.send(player,new Reply(notice.state(),notice.game().name(),
                    notice.pin(),notice.room(),name));
        }
    }
}
