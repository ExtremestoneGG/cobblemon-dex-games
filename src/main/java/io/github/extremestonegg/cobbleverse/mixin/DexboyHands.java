package io.github.extremestonegg.cobbleverse.mixin;

import io.github.extremestonegg.cobbleverse.Dexboy;
import io.github.extremestonegg.cobbleverse.DexDsRenderer;
import io.github.extremestonegg.cobbleverse.DexboyRenderer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
abstract class DexboyHands {
    @Inject(method="renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",at=@At("HEAD"),cancellable=true)
    private void cobblegames$hands(float delta, MatrixStack matrices, VertexConsumerProvider.Immediate out,
                                   ClientPlayerEntity player,int light,CallbackInfo ci){
        if(Dexboy.dual(player.getMainHandStack()))DexDsRenderer.draw(player,matrices,out,light);
        else if(player.getMainHandStack().isOf(Dexboy.ITEM))DexboyRenderer.draw(player,matrices,out,light);
        else return;
        out.draw();
        ci.cancel();
    }
}
