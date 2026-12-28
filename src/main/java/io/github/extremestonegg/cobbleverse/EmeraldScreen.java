package io.github.extremestonegg.cobbleverse;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.util.InputUtil;
import io.github.extremestonegg.cobbleverse.mixin.MouseAccess;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.UUID;
import static org.lwjgl.glfw.GLFW.*;

/** Owns input while playing. The world renderer owns the display independently. */
final class EmeraldScreen extends Screen {
    private final EmeraldSession session;
    private final boolean share;
    private final Vec3d target;
    private final DirectionPad held = new DirectionPad();
    private UUID owner;
    private ClientWorld world;
    private boolean hudHidden;
    private int mouse, mask;
    private long opened;

    EmeraldScreen(EmeraldSession session, boolean share, Vec3d target) {
        super(Text.literal(session.profile.title()));
        this.session = session;
        this.share = share;
        this.target = target;
    }

    @Override protected void init() {
        if (owner != null) return;
        owner = client.player.getUuid();
        world = client.world;
        hudHidden = client.options.hudHidden;
        client.options.hudHidden = true;
        if (target == null) ViewerClient.show(client, session, share);
        opened = System.nanoTime();
        ProjectionRenderer.focus(owner, true);
        session.control(true);
        enableLook();
    }

    // Vanilla lockCursor also closes the active Screen. Keep the input screen
    // and let Mouse.tick handle sensitivity, inversion, smoothing and raw input.
    private void enableLook() {
        if (client.mouse.isCursorLocked() || !client.isWindowFocused() || client.currentScreen != this) return;
        var window = client.getWindow();
        long handle = window.getHandle();
        if (glfwGetWindowAttrib(handle, GLFW_VISIBLE) == 0 || glfwGetWindowAttrib(handle, GLFW_FOCUSED) == 0) return;
        InputUtil.setCursorParameters(handle, GLFW_CURSOR_DISABLED, window.getWidth() / 2.0, window.getHeight() / 2.0);
        client.mouse.setResolutionChanged();
        ((MouseAccess)client.mouse).cobblegames$setLooking(true);
    }

    @Override public boolean shouldPause() { return false; }

    @Override public void tick() {
        if (world != client.world || client.player == null || !client.player.isAlive()
                || session.stopped() || !ViewerClient.visible() || (session.handheld &&
                (!client.player.getMainHandStack().isOf(Dexboy.ITEM) || !client.options.getPerspective().isFirstPerson()))) close();
        else enableLook();
    }

    @Override public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        if (!client.isWindowFocused() && mask != 0) {
            held.clear();
            mouse = mask = 0;
            session.release();
        }
        if (!session.handheld && !ViewerClient.lookingAt(client, false)) ControlHints.crosshair(ctx);
        if(session.frame<0 && session.error==null)return;
        String message = session.error != null ? "Falha no motor • Esc para voltar" :
                !session.audioAvailable ? "Sem saída de áudio" : null;
        ControlHints.draw(ctx, textRenderer, width, height, mask, (System.nanoTime() - opened) / 1_000_000L, message);
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if(session.handheld)DexboyRenderer.zoom(vertical);
        return true;
    }

    static int button(int key) {
        return switch (key) {
            case GLFW_KEY_C -> 1;
            case GLFW_KEY_X -> 2;
            case GLFW_KEY_RIGHT_SHIFT, GLFW_KEY_LEFT_SHIFT -> 4;
            case GLFW_KEY_SPACE, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER -> 8;
            case GLFW_KEY_D, GLFW_KEY_RIGHT -> 16;
            case GLFW_KEY_A, GLFW_KEY_LEFT -> 32;
            case GLFW_KEY_W, GLFW_KEY_UP -> 64;
            case GLFW_KEY_S, GLFW_KEY_DOWN -> 128;
            case GLFW_KEY_E -> 256;
            case GLFW_KEY_Q -> 512;
            default -> 0;
        };
    }

    private void update() {
        mask = mouse | held.value();
        session.buttons(mask);
    }

    private boolean zDown;
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if(key==GLFW_KEY_Z){
            if(!zDown){
                session.turbo=!session.turbo;
                CampaignNotice.show(session.turbo?"Velocidade 2× • áudio pausado":"Velocidade 1×");
            }
            zDown=true;return true;
        }
        if (key == GLFW_KEY_ESCAPE) {
            if(session.handheld)CobbleverseClient.returnToConsole(client,Dexboy.ITEM);
            else close();
            return true;
        }
        if (button(key) != 0) {
            held.press(key,button(key));
            update();
        }
        return true;
    }

    @Override public boolean keyReleased(int key, int scan, int modifiers) {
        if(key==GLFW_KEY_Z){zDown=false;return true;}
        if (button(key) != 0) {
            held.release(key);
            update();
        }
        return true;
    }

    @Override public boolean mouseClicked(double x, double y, int which) {
        if (which == GLFW_MOUSE_BUTTON_LEFT || which == GLFW_MOUSE_BUTTON_RIGHT) {
            mouse |= 1 << which;
            update();
        }
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int which) {
        if (which == GLFW_MOUSE_BUTTON_LEFT || which == GLFW_MOUSE_BUTTON_RIGHT) {
            mouse &= ~(1 << which);
            update();
        }
        return true;
    }

    @Override public void removed() {
        session.control(false);
        if(session.handheld){DexboyRenderer.lower(true);ViewerClient.hide(client);}
        if (owner != null) {
            ProjectionRenderer.focus(owner, false);
            client.options.hudHidden = hudHidden;
            if (client.mouse.isCursorLocked()) client.mouse.unlockCursor();
            CobbleverseClient.LOG.info("CobbleGames teclado liberado | quadro {}", session.frame);
        }
    }
}
