package io.github.extremestonegg.cobbleverse;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Copy a centered crop of the already rendered world, before either hand is drawn.
 * No second world render, CPU readback, camera permission or image written to disk. */
final class DexCamera {
    private static final boolean VULKAN=net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("vulkanmod");
    private VulkanLens vk;
    private boolean unavailable;
    private static final Identifier FEED=Identifier.of("cobblegames","scanner/lens");
    private NativeImageBackedTexture texture;
    private int width,height;
    void close(){
        if(texture!=null)MinecraftClient.getInstance().getTextureManager().destroyTexture(FEED);
        texture=null;
    }
    void draw(MatrixStack stack,VertexConsumerProvider out,boolean dual){
        var mc=MinecraftClient.getInstance();
        var frame=mc.getFramebuffer();
        int w=frame.viewportWidth,h=frame.viewportHeight;
        boolean wide=dual&&CtrScanner.active!=null;
        int ratio=wide?5:dual?4:3,units=Math.min(w/ratio,h/(dual?6:4));
        if(units<1)return;
        int x=units*ratio,y=units*(dual?3:2);
        int tw=VULKAN?w:x,th=VULKAN?h:y;
        if(texture==null || tw!=width || th!=height){
            close();width=tw;height=th;
            texture=new NativeImageBackedTexture(tw,th,false);
            mc.getTextureManager().registerTexture(FEED,texture);
            texture.setFilter(false,false);
        }
        float left=0,low=0;
        if(VULKAN){
            if(unavailable)return;
            try{
                if(vk==null)vk=new VulkanLens();
                if(!vk.copy(texture.getGlId()))return;
            }catch(ReflectiveOperationException|RuntimeException|LinkageError e){
                unavailable=true;
                CobbleverseClient.LOG.warn("Visor Vulkan indisponível",e);return;
            }
            left=(w-x)*.5f/w;
            low=1-(h-y)*.5f/h;
        }else{
            texture.bindTexture();
            GlStateManager._glCopyTexSubImage2D(3553,0,0,0,(w-x)/2,(h-y)/2,x,y);
        }
        float a=(wide?5.625f:4.5f)/16,b=(dual?3.375f:3f)/16,mid=dual?DexDsRenderer.CENTER:.25f/16;
        float z=dual?DexDsRenderer.LCD-.0005f:.0995f;
        var pose=stack.peek();
        int light=LightmapTextureManager.MAX_LIGHT_COORDINATE;
        if(wide){
            // The world's alpha is not an opacity mask. A text layer discards pixels
            // with low alpha, exposing the dark LCD backing through the horizon.
            // Only the 3DS viewfinder uses this opaque pass. The overlay stays transparent.
            var layer=RenderLayer.getEntitySolid(FEED);
            var feed=out.getBuffer(layer);
            int uv=OverlayTexture.DEFAULT_UV;
            feed.vertex(pose,-a,mid-b,z).color(-1).texture(left,low).overlay(uv).light(light).normal(0,1,0);
            feed.vertex(pose,a,mid-b,z).color(-1).texture(1-left,low).overlay(uv).light(light).normal(0,1,0);
            feed.vertex(pose,a,mid+b,z).color(-1).texture(1-left,1-low).overlay(uv).light(light).normal(0,1,0);
            feed.vertex(pose,-a,mid+b,z).color(-1).texture(left,1-low).overlay(uv).light(light).normal(0,1,0);
            if(out instanceof VertexConsumerProvider.Immediate buffer)buffer.draw(layer);
            return;
        }
        var buf=out.getBuffer(RenderLayer.getText(FEED));
        buf.vertex(pose,-a,mid-b,z).color(-1).texture(left,low).light(light);
        buf.vertex(pose,a,mid-b,z).color(-1).texture(1-left,low).light(light);
        buf.vertex(pose,a,mid+b,z).color(-1).texture(1-left,1-low).light(light);
        buf.vertex(pose,-a,mid+b,z).color(-1).texture(left,1-low).light(light);
    }
}
