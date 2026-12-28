package io.github.extremestonegg.cobbleverse.mixin;

import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Mouse.class)
public interface MouseAccess {
    @Accessor("cursorLocked") void cobblegames$setLooking(boolean looking);
}
