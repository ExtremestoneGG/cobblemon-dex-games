package io.github.extremestonegg.cobbleverse.mixin;

import io.github.extremestonegg.cobbleverse.CobbleverseClient;
import io.github.extremestonegg.cobbleverse.FrameMonitor;
import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import static org.lwjgl.glfw.GLFW.*;

@Mixin(Keyboard.class)
abstract class KeyboardMixin {
    // M belongs to Cobblemon. N and the two diagnostic chords belong to CobbleGames.
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void cobblegames$toggle(long window, int key, int scan, int action, int mods, CallbackInfo ci) {
        if (action == GLFW_RELEASE) return;
        var mc = MinecraftClient.getInstance();
        if (window != mc.getWindow().getHandle()) return;
        int chord = mods & (GLFW_MOD_ALT | GLFW_MOD_CONTROL | GLFW_MOD_SUPER | GLFW_MOD_SHIFT);
        if (chord == GLFW_MOD_ALT && (key == GLFW_KEY_1 || key == GLFW_KEY_2)
                && FrameMonitor.hotkey(mc,key,action)) ci.cancel();
        else if (chord == 0 && CobbleverseClient.campaignKey(mc, key, scan, action == GLFW_PRESS)) ci.cancel();
    }
}
