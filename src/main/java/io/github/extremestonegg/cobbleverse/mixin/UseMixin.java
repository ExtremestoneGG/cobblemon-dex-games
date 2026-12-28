package io.github.extremestonegg.cobbleverse.mixin;

import io.github.extremestonegg.cobbleverse.CobbleverseClient;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
abstract class UseMixin {
    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void cobblegames$use(CallbackInfo ci) {
        if (CobbleverseClient.interact(MinecraftClient.getInstance())) ci.cancel();
    }
}
