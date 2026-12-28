package io.github.extremestonegg.cobbleverse;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** All entry points run on the client render thread. One stationary panel per owner. */
final class ProjectionRenderer {
    private static final int WIDTH = 240, HEIGHT = 160;
    private static final float PIXEL = DisplayMesh.SCALE;
    static final long CLOSE_NS=350_000_000L;
    private static final long OPEN_NS = 520_000_000L;
    private static final float[][] APERTURE = new float[DisplayMesh.STEPS + 1][];
    private static final float[] TRACE = DisplayMesh.trace();
    static {
        for (int i = 0; i < APERTURE.length; i++) APERTURE[i] = DisplayMesh.opening(i);
    }
    private static final int LIGHT = LightmapTextureManager.MAX_LIGHT_COORDINATE;
    private static final Map<UUID, Panel> PANELS = new HashMap<>();

    private ProjectionRenderer() {}

    static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(ProjectionRenderer::draw);
    }

    /** Use standing feet and initial Minecraft yaw. Pitch 0 faces the center at eye level. */
    static void anchor(UUID owner, Vec3d feet, float yaw) {
        Panel old=PANELS.get(owner);
        if(old!=null && old.closing!=0){old.close();PANELS.remove(owner);}
        PANELS.computeIfAbsent(owner, id -> new Panel(id, feet, yaw));
    }

    static void focus(UUID owner, boolean active) {
        Panel panel = PANELS.get(owner);
        if (panel != null) panel.focus = active ? System.nanoTime() : 0;
    }

    static void upload(UUID owner, byte[] rgb) {
        Panel panel = PANELS.get(owner);
        // A late network frame must not resurrect a closed session.
        if (panel == null || rgb.length != WIDTH * HEIGHT * 3) return;
        if(panel.texture==null)panel.opened=System.nanoTime();
        panel.texture=panel.video.upload(panel.id,rgb,null,EngineSettings.gba,1);
    }

    static void advance(UUID owner){
        Panel p=PANELS.get(owner);
        if(p!=null)p.video.advance();
    }
    static Identifier screen(UUID owner){
        var panel=PANELS.get(owner);
        return panel!=null && panel.texture!=null?panel.id:null;
    }
    static void remove(UUID owner){remove(owner,false);}
    static void remove(UUID owner,boolean portable){
        var panel=PANELS.get(owner);
        if(panel==null || panel.closing!=0)return;
        panel.focus=0;panel.portable=portable;panel.closing=System.nanoTime();
    }
    static float[] aperture(int step){return APERTURE[step];}

    static void clear() {
        PANELS.values().forEach(Panel::close);
        PANELS.clear();
        DexboyLcd.clear();
    }

    private static void draw(WorldRenderContext context) {
        if (PANELS.isEmpty()) return;
        var matrices = context.matrixStack();
        var consumers = context.consumers();
        if (matrices == null || consumers == null) return;
        Vec3d camera = context.camera().getPos();
        long now = System.nanoTime();
        var iter=PANELS.entrySet().iterator();
        while(iter.hasNext()){
            var entry=iter.next();
            Panel panel=entry.getValue();
            if(panel.closing!=0 && now-panel.closing>=CLOSE_NS){
                panel.close();iter.remove();continue;
            }
            if(panel.portable)continue;
            var player=MinecraftClient.getInstance().player;
            if(ViewerClient.handheld() && player!=null && entry.getKey().equals(player.getUuid()))continue;
            if (context.world().getPlayerByUuid(entry.getKey()) == null
                    || !context.frustum().isVisible(panel.bounds)) continue;
            Vec3d relative = panel.center.subtract(camera);
            // Only reverse the horizontal axis on the rear side. Never turn the plane towards the viewer.
            boolean front = relative.dotProduct(panel.forward) >= 0;
            matrices.push();
            try {
                matrices.translate(relative.x, relative.y, relative.z);
                matrices.multiply(front ? panel.front : panel.back);
                matrices.scale(PIXEL, PIXEL, PIXEL);
                var pose = matrices.peek();
                int step = panel.texture == null ? 0 : (int) Math.clamp(
                        (now - panel.opened) * DisplayMesh.STEPS / OPEN_NS, 0, DisplayMesh.STEPS);
                if(panel.closing!=0)step=Math.min(step,(int)Math.clamp(
                        (CLOSE_NS-now+panel.closing)*DisplayMesh.STEPS/CLOSE_NS,0,DisplayMesh.STEPS));
                float[] mesh = APERTURE[step];
                if (step < 17) {
                    var beam = consumers.getBuffer(RenderLayer.getTextBackground());
                    for (int i = 0; i < mesh.length; i += 4)
                        beam.vertex(pose, mesh[i], mesh[i+1], 0).color(0xffdcfff1).light(LIGHT);
                } else {
                    var out = consumers.getBuffer(RenderLayer.getText(panel.id));
                    for (int i = 0; i < mesh.length; i += 4)
                        out.vertex(pose, mesh[i], mesh[i+1], 0).color(-1)
                                .texture(mesh[i+2], mesh[i+3]).light(LIGHT);
                }
                if (step == DisplayMesh.STEPS && panel.focus != 0) {
                    long since = now - Math.max(panel.focus, panel.opened + OPEN_NS);
                    float progress = Math.clamp(since / 360_000_000f, 0, 1);
                    trace(consumers.getBuffer(RenderLayer.getTextBackground()), pose, progress * (2 - progress));
                }
            } finally {
                matrices.pop();
            }
        }
    }

    // Mirror a single arc-length path, keeping both sides in sync even through corners.
    private static void trace(VertexConsumer out, MatrixStack.Entry pose, float progress) {
        int outline=ViewerClient.tint();
        float limit = progress * TRACE[TRACE.length - 1];
        for (int i = 0; i + 5 < TRACE.length && TRACE[i+4] < limit; i += 5) {
            float t = Math.min(1, (limit - TRACE[i+4]) / (TRACE[i+9] - TRACE[i+4]));
            float x = TRACE[i], y = TRACE[i+1], u = TRACE[i+2], v = TRACE[i+3];
            float x2 = x + t*(TRACE[i+5]-x), y2 = y + t*(TRACE[i+6]-y);
            float u2 = u + t*(TRACE[i+7]-u), v2 = v + t*(TRACE[i+8]-v);
            out.vertex(pose, x, y, 0).color(outline).light(LIGHT);
            out.vertex(pose, x2, y2, 0).color(outline).light(LIGHT);
            out.vertex(pose, u2, v2, 0).color(outline).light(LIGHT);
            out.vertex(pose, u, v, 0).color(outline).light(LIGHT);
            out.vertex(pose, -u, v, 0).color(outline).light(LIGHT);
            out.vertex(pose, -u2, v2, 0).color(outline).light(LIGHT);
            out.vertex(pose, -x2, y2, 0).color(outline).light(LIGHT);
            out.vertex(pose, -x, y, 0).color(outline).light(LIGHT);
        }
    }

    private static final class Panel {
        final Identifier id;
        final Vec3d center, forward;
        final Quaternionf front, back;
        final Box bounds;
        long opened, focus, closing;
        boolean portable;
        final GameVideo video=new GameVideo();
        NativeImageBackedTexture texture;

        Panel(UUID owner, Vec3d feet, float yaw) {
            id = Identifier.of("cobbleverse", "projection/" + owner);
            forward = Vec3d.fromPolar(0, yaw);
            center = ProjectionServer.center(feet, yaw);
            // Minecraft yaw zero faces south (+Z). The viewer's right is then west (-X).
            front = RotationAxis.POSITIVE_Y.rotationDegrees(180 - yaw);
            back = RotationAxis.POSITIVE_Y.rotationDegrees(-yaw);
            bounds = Box.of(center, 3.5, 2.4, 3.5);
        }

        void close() {
            video.close(id);
        }
    }
}
