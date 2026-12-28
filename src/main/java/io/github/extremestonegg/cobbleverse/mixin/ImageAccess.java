package io.github.extremestonegg.cobbleverse.mixin;

import net.minecraft.client.texture.NativeImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(NativeImage.class)
public interface ImageAccess {
    @Accessor("pointer") long cobblegames$pixels();
}
