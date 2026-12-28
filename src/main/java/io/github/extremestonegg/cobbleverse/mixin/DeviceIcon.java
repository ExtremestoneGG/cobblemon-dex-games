package io.github.extremestonegg.cobbleverse.mixin;

import io.github.extremestonegg.cobbleverse.DexDsRenderer;
import io.github.extremestonegg.cobbleverse.Dexboy;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemRenderer.class)
public abstract class DeviceIcon {
    @ModifyVariable(method="renderItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;IILnet/minecraft/client/render/model/BakedModel;)V",
            at=@At("HEAD"),argsOnly=true)
    private BakedModel cobblegames$inventory(BakedModel original,ItemStack stack,ModelTransformationMode mode){
        if(mode!=ModelTransformationMode.GUI)return original;
        var id=stack.isOf(Dexboy.ITEM)?DexDsRenderer.BOY_ICON:stack.isOf(Dexboy.DS)?DexDsRenderer.DS_ICON:stack.isOf(Dexboy.CTR)?DexDsRenderer.CTR_ICON:null;
        if(id==null)return original;
        var models=(FabricBakedModelManager)MinecraftClient.getInstance().getBakedModelManager();
        return models.getModel(id);
    }
}
