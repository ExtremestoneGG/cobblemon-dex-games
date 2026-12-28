package io.github.extremestonegg.cobbleverse.mixin;

import io.github.extremestonegg.cobbleverse.DexboyRenderer;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(GameRenderer.class)
abstract class DexboyHud {
    @Redirect(method="renderHand",at=@At(value="FIELD",target="Lnet/minecraft/client/option/GameOptions;hudHidden:Z"))
    private boolean cobblegames$renderWhilePlaying(GameOptions options){
        return options.hudHidden && !DexboyRenderer.needsHand();
    }
}
