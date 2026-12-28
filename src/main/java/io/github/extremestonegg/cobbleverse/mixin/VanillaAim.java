package io.github.extremestonegg.cobbleverse.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(InGameHud.class)
public interface VanillaAim {
    @Invoker("renderCrosshair")
    void cobblegames$aim(DrawContext ctx, RenderTickCounter ticks);
}
