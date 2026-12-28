package io.github.extremestonegg.cobbleverse;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ProjectionServer implements ModInitializer {
    static final int RANGE = 20;
    static final int OWNER_RANGE = 12;
    static final byte[] START = {2};
    static Vec3d center(Vec3d feet, float yaw) {
        return feet.add(0, 1.62, 0).add(Vec3d.fromPolar(0, yaw).multiply(2.5));
    }
    private static final byte[] END = new byte[0];
    private final Map<UUID, Stream> streams = new HashMap<>();
    private final MultiplayerServer pairing = new MultiplayerServer((server, owner) -> {
        var id = owner.getUuid();
        var stream = streams.remove(id);
        end(server, id, stream);
        if (stream != null && ServerPlayNetworking.canSend(owner, Demand.ID))
            ServerPlayNetworking.send(owner, new Demand(false));
    });

    /** No sender identity, location or control input is accepted from the client. */
    record Upload(byte[] pixels) implements CustomPayload {
        static final Id<Upload> ID = new Id<>(Identifier.of("cobbleverse", "project_v2"));
        static final PacketCodec<RegistryByteBuf, Upload> CODEC = PacketCodec.ofStatic(
                (buf, msg) -> buf.writeByteArray(msg.pixels),
                buf -> new Upload(buf.readByteArray(ViewerFrame.MAX_BYTES)));
        @Override public Id<Upload> getId() { return ID; }
    }

    record Display(UUID owner, Vec3d feet, float yaw, byte[] pixels) implements CustomPayload {
        static final Id<Display> ID = new Id<>(Identifier.of("cobbleverse", "display_v2"));
        static final PacketCodec<RegistryByteBuf, Display> CODEC = PacketCodec.ofStatic(
                (buf, msg) -> {
                    buf.writeUuid(msg.owner);
                    buf.writeVec3d(msg.feet);
                    buf.writeFloat(msg.yaw);
                    buf.writeByteArray(msg.pixels);
                }, buf -> new Display(buf.readUuid(), buf.readVec3d(), buf.readFloat(),
                        buf.readByteArray(ViewerFrame.MAX_BYTES)));
        @Override public Id<Display> getId() { return ID; }
    }

    record Demand(boolean wanted) implements CustomPayload {
        static final Id<Demand> ID = new Id<>(Identifier.of("cobbleverse", "demand_v2"));
        static final PacketCodec<RegistryByteBuf, Demand> CODEC = PacketCodec.ofStatic(
                (buf, msg) -> buf.writeBoolean(msg.wanted), buf -> new Demand(buf.readBoolean()));
        @Override public Id<Demand> getId() { return ID; }
    }

    private static final class Stream {
        final Vec3d feet, center;
        final float yaw;
        final Object world;
        final Set<UUID> audience = new HashSet<>();
        long lastTick = -100;
        Stream(ServerPlayerEntity player) {
            feet = player.getPos();
            yaw = player.getYaw();
            center = center(feet, yaw);
            world = player.getWorld().getRegistryKey();
        }
        boolean near(ServerPlayerEntity player, double range) {
            return player != null && world == player.getWorld().getRegistryKey()
                    && player.getEyePos().squaredDistanceTo(center) <= range * range;
        }
    }

    @Override public void onInitialize() {
        Dexboy.register();
        Bags.register();
        PayloadTypeRegistry.playC2S().register(Upload.ID, Upload.CODEC);
        PayloadTypeRegistry.playS2C().register(Display.ID, Display.CODEC);
        PayloadTypeRegistry.playS2C().register(Demand.ID, Demand.CODEC);
        pairing.register();
        ServerPlayNetworking.registerGlobalReceiver(Upload.ID, (packet, ctx) ->
                relay(ctx.server(), ctx.player(), packet.pixels()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                end(server, handler.player.getUuid(), streams.remove(handler.player.getUuid())));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (streams.isEmpty() || server.getTicks() % 10 != 0) return;
            streams.entrySet().removeIf(entry -> {
                var stream = entry.getValue();
                var player = server.getPlayerManager().getPlayer(entry.getKey());
                if (!stream.near(player, OWNER_RANGE) || !player.isAlive()) {
                    end(server, entry.getKey(), stream);
                    return true;
                }
                updateAudience(server, player, stream);
                return false;
            });
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> streams.clear());
    }

    private static void sendEnd(MinecraftServer server, UUID owner, Stream stream, UUID id) {
        var other = server.getPlayerManager().getPlayer(id);
        if (other != null && ServerPlayNetworking.canSend(other, Display.ID))
            ServerPlayNetworking.send(other, new Display(owner, stream.feet, stream.yaw, END));
    }

    private static void end(MinecraftServer server, UUID owner, Stream stream) {
        if (stream != null) for (var id : stream.audience) sendEnd(server, owner, stream, id);
    }

    // Only the server decides who is close enough. A late join never moves the anchor.
    private static void updateAudience(MinecraftServer server, ServerPlayerEntity owner, Stream stream) {
        boolean wasEmpty = stream.audience.isEmpty();
        stream.audience.removeIf(id -> {
            var other = server.getPlayerManager().getPlayer(id);
            if (stream.near(other, RANGE) && ServerPlayNetworking.canSend(other, Display.ID)) return false;
            sendEnd(server, owner.getUuid(), stream, id);
            return true;
        });
        boolean joined = false;
        for (var other : PlayerLookup.around(owner.getServerWorld(), stream.center, RANGE + 2)) {
            if (stream.audience.size() >= 12) break;
            if (other != owner && stream.near(other, RANGE) && ServerPlayNetworking.canSend(other, Display.ID))
                joined |= stream.audience.add(other.getUuid());
        }
        if ((joined || (!wasEmpty && stream.audience.isEmpty())) && ServerPlayNetworking.canSend(owner, Demand.ID))
            ServerPlayNetworking.send(owner, new Demand(!stream.audience.isEmpty()));
    }

    private void relay(MinecraftServer server, ServerPlayerEntity player, byte[] pixels) {
        var id = player.getUuid();
        if (pairing.privateScreen(id)) return;
        var stream = streams.get(id);
        if (pixels.length == 0) {
            end(server, id, streams.remove(id));
            return;
        }
        if (!player.isAlive() || player.isSpectator()) return;
        if (pixels.length == 1 && pixels[0] == START[0]) {
            streams.computeIfAbsent(id, ignored -> new Stream(player));
            return;
        }
        long tick = server.getTicks();
        if (stream == null || stream.audience.isEmpty() || tick - stream.lastTick < 3) return;
        stream.lastTick = tick;
        if (!stream.near(player, OWNER_RANGE) || !ViewerFrame.valid(pixels)) return;
        var packet = new Display(id, stream.feet, stream.yaw, pixels);
        for (UUID uuid : stream.audience) {
            var other = server.getPlayerManager().getPlayer(uuid);
            if (stream.near(other, RANGE) && ServerPlayNetworking.canSend(other, Display.ID))
                ServerPlayNetworking.send(other, packet);
        }
    }
}
