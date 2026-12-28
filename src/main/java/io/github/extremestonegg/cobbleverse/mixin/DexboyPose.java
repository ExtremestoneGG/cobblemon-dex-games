package io.github.extremestonegg.cobbleverse.mixin;

import io.github.extremestonegg.cobbleverse.Dexboy;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BipedEntityModel.class)
abstract class DexboyPose {
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Inject(method="setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V",at=@At("TAIL"))
    private void cobblegames$pose(LivingEntity entity,float a,float b,float c,float d,float e,CallbackInfo ci){
        if(!(entity instanceof PlayerEntity) || (!entity.getMainHandStack().isOf(Dexboy.ITEM) && !Dexboy.dual(entity.getMainHandStack())))return;
        rightArm.pitch=leftArm.pitch=-1.23f;
        rightArm.yaw=-.206f;leftArm.yaw=.206f;
        rightArm.roll=leftArm.roll=0;
    }
}
