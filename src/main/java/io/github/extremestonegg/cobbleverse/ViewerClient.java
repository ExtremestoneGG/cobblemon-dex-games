package io.github.extremestonegg.cobbleverse;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;

import java.util.*;
import static io.github.extremestonegg.cobbleverse.ProjectionServer.*;

final class ViewerClient {
    private static final Set<UUID> seen = new HashSet<>();
    private static final byte[] rgb = new byte[240 * 160 * 3];
    private static Object lastWorld;
    private static ViewerClient local;
    private static final FrameTimes timing=new FrameTimes();

    static void videoTime(long nanos){timing.work+=nanos;}
    static void register() {
        HudRenderCallback.EVENT.register((context, ticks) -> {
            var mc = MinecraftClient.getInstance();
            if (!mc.options.hudHidden && targeted(mc))
                ControlHints.interact(context, mc.textRenderer);
        });
        ClientPlayNetworking.registerGlobalReceiver(Display.ID, (frame, context) -> receive(context.client(), frame));
        ClientPlayNetworking.registerGlobalReceiver(Demand.ID, (request, context) -> {
            if (local != null && local.sharing) {
                local.wanted = request.wanted();
                local.previous = null;
            }
        });
        WorldRenderEvents.START.register(context -> {
            var mc=MinecraftClient.getInstance();
            int mode=!mc.isWindowFocused() || mc.getOverlay()!=null ? -1 :
                    mc.currentScreen instanceof EmeraldScreen || mc.currentScreen instanceof DsScreen?2:
                    local!=null || (DsView.current!=null && DsView.current.session.bridge.get(DsBridge.MODE)!=DsBridge.HIDDEN)?1:0;
            timing.frame(mode);
            if (local != null && lastWorld == context.world()) {
                long start=System.nanoTime();
                local.update();
                timing.work+=System.nanoTime()-start;
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (lastWorld != mc.world) {
                clear();
                lastWorld = mc.world;
            }
            if (local != null && (mc.player == null || !mc.player.isAlive() || local.session.stopped()
                    || local.session.error != null || mc.player.getEyePos().squaredDistanceTo(local.center) > OWNER_RANGE * OWNER_RANGE)) {
                hide(mc);
            }
        });
    }

    /** Small fixed histogram. No per-frame strings, files or monitoring process. */
    private static final class FrameTimes {
        private final int[] ms=new int[251];
        private long last,started,work;
        private int previous=-1,n,slow,peak;
        void frame(int mode){
            long now=System.nanoTime();
            if(mode!=previous || now-started>=10_000_000_000L || (last!=0 && now-last>2_000_000_000L)){
                if(previous>=0 && n>=20 && last-started>2_000_000_000L){
                    int p95=0,remaining=(95*n+99)/100;
                    while(p95<250 && (remaining-=ms[p95])>0)p95++;
                    CobbleverseClient.LOG.info("CobbleGames FPS | {} | {} fps | p95 {} ms | pico {} ms | >50ms {} de {} | vídeo {} us/quadro",
                            previous==0?"mundo":previous==1?"projeção":"controle",Math.round(n*1e9/(last-started)),p95,peak,slow,n,work/(1000*n));
                }
                Arrays.fill(ms,0);
                n=slow=peak=0;
                work=0;
                last=started=now;
                previous=mode;
                return;
            }
            if(mode<0)return;
            long delta=now-last;
            last=now;
            int duration=(int)((delta+500000)/1000000);
            ms[Math.min(duration,250)]++;
            if(delta>50_000_000L)slow++;
            peak=Math.max(peak,duration);
            n++;
        }
    }

    static void clear() {
        if (local != null) local.session.visible(false);
        local = null;
        seen.clear();
        ProjectionRenderer.clear();
        lastWorld = null;
    }

    private static void receive(MinecraftClient mc, Display frame) {
        UUID id = frame.owner();
        if (mc.player == null || mc.world == null || id.equals(mc.player.getUuid())) return;
        if (frame.pixels().length == 0) {
            seen.remove(id);
            ProjectionRenderer.remove(id);
            return;
        }
        var owner = mc.world.getPlayerByUuid(id);
        if (owner == null || !Float.isFinite(frame.yaw())
                || !(center(frame.feet(), frame.yaw()).squaredDistanceTo(owner.getEyePos()) <= 14*14)
                || !(center(frame.feet(), frame.yaw()).squaredDistanceTo(mc.player.getEyePos()) <= 21*21)
                || (seen.size() >= 8 && !seen.contains(id)) || !ViewerFrame.decode(frame.pixels(), rgb)) return;
        if (seen.add(id)) CobbleverseClient.LOG.info("CobbleGames projeção recebida | {} bytes", frame.pixels().length);
        ProjectionRenderer.anchor(id, frame.feet(), frame.yaw());
        ProjectionRenderer.upload(id, rgb);
    }

    private final ViewerFrame encoder = new ViewerFrame();
    private final EmeraldSession session;
    private final UUID owner;
    private final Vec3d center, forward;
    private final boolean sharing;
    private final byte[] pixels = new byte[240 * 160 * 3];
    private long next;
    private boolean wanted;
    private byte[] previous;
    private EngineSettings.Profile displayed;

    private ViewerClient(MinecraftClient mc, EmeraldSession session, boolean share) {
        this.session = session;
        owner = mc.player.getUuid();
        var feet = mc.player.getPos();
        float yaw = mc.player.getYaw();
        center = center(feet, yaw);
        forward = Vec3d.fromPolar(0, yaw);
        sharing = share && ClientPlayNetworking.canSend(Upload.ID);
        ProjectionRenderer.anchor(owner, feet, yaw);
        if (sharing) ClientPlayNetworking.send(new Upload(START));
        session.visible(true);
        CobbleverseClient.LOG.info("CobbleGames projeção 3D | yaw {} | compartilhar {} | quadro {}", yaw, sharing, session.frame);
    }

    static void show(MinecraftClient mc, EmeraldSession session, boolean share) {
        hide(mc);
        lastWorld = mc.world;
        local = new ViewerClient(mc, session, share);
    }

    static void hide(MinecraftClient mc) {
        if (local == null) return;
        var old = local;
        local = null;
        old.session.visible(false);
        ProjectionRenderer.remove(old.owner,old.session.handheld);
        if (old.sharing && mc.getNetworkHandler() != null && ClientPlayNetworking.canSend(Upload.ID))
            ClientPlayNetworking.send(new Upload(new byte[0]));
        CobbleverseClient.LOG.info("CobbleGames projeção removida | quadro {}", old.session.frame);
    }

    static boolean handheld(){return local!=null && local.session.handheld;}
    static int tint(){return local==null?0xff9af5c6:local.session.profile.tint();}
    static boolean visible() { return local != null; }
    static boolean canShare() { return local == null || local.sharing; }

    static boolean targeted(MinecraftClient mc) {
        return !handheld() && mc.currentScreen == null && lookingAt(mc, true);
    }

    static boolean lookingAt(MinecraftClient mc, boolean requireReach) {
        var v = local;
        if (v == null || mc.player == null || !mc.player.isAlive()
                || mc.world != lastWorld || mc.getOverlay() != null || v.session.stopped()
                || mc.getCameraEntity() != mc.player || !v.owner.equals(mc.player.getUuid())) return false;
        Vec3d eye = mc.player.getEyePos();
        Vec3d delta = v.center.subtract(eye);
        Vec3d ray = mc.player.getRotationVec(1.0f);
        double depth = delta.dotProduct(v.forward);
        double angle = ray.dotProduct(v.forward);
        if (Math.abs(angle) < 1e-5) return false;
        double t = depth / angle;
        if (t < .1 || (requireReach && t > Math.min(4.5, mc.player.getBlockInteractionRange()))) return false;
        double x = (ray.x * t - delta.x) * v.forward.z - (ray.z * t - delta.z) * v.forward.x;
        if (!DisplayMesh.contains(x, ray.y * t - delta.y)) return false;
        HitResult hit = mc.crosshairTarget;
        return hit == null || hit.getType() == HitResult.Type.MISS || hit.getPos().squaredDistanceTo(eye) >= t * t;
    }

    static void resume(MinecraftClient mc) {
        var v = local;
        mc.setScreen(new EmeraldScreen(v.session, v.sharing, v.center));
        CobbleverseClient.LOG.info("CobbleGames interação na projeção | quadro {}", v.session.frame);
    }

    private void update() {
        boolean changed=session.read(pixels);
        if(!changed && (displayed==null || displayed==EngineSettings.gba)){ProjectionRenderer.advance(owner);return;}
        displayed=EngineSettings.gba;
        ProjectionRenderer.upload(owner, pixels);
        if (!changed || !sharing || !wanted) return;
        long now = System.nanoTime();
        if (now < next) return;
        next = now + 200_000_000L;
        byte[] data = encoder.encode(pixels);
        if (Arrays.equals(previous, data)) return;
        ClientPlayNetworking.send(new Upload(data));
        previous = data;
    }
}
