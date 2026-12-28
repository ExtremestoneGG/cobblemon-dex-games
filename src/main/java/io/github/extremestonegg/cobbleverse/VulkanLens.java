package io.github.extremestonegg.cobbleverse;

import java.lang.reflect.Method;

/** Optional VulkanMod 0.6.x bridge. No OpenGL calls or CPU readback in a Vulkan render pass. */
final class VulkanLens {
    private final Method renderer,mainPass,getImage,attachment,texture,blit,rebind,read;
    private static Class<?> vk(String name)throws ReflectiveOperationException{
        return Class.forName("net.vulkanmod."+name);
    }
    VulkanLens()throws ReflectiveOperationException{
        var api=vk("vulkan.Renderer");
        var main=vk("vulkan.pass.MainPass");
        var image=vk("vulkan.texture.VulkanImage");
        var tex=vk("gl.VkGlTexture");
        renderer=api.getMethod("getInstance");
        mainPass=api.getMethod("getMainPass");
        attachment=main.getMethod("getColorAttachment");
        texture=tex.getMethod("getTexture",int.class);
        getImage=tex.getMethod("getVulkanImage");
        blit=vk("vulkan.texture.ImageUtil").getMethod("blitFramebuffer",image,image);
        read=image.getMethod("readOnlyLayout");
        rebind=main.getMethod("rebindMainTarget");
    }
    boolean copy(int id)throws ReflectiveOperationException{
        Object pass=mainPass.invoke(renderer.invoke(null));
        if(pass==null)return false;
        Object src=attachment.invoke(pass),dst=texture.invoke(null,id);
        if(src==null||dst==null)return false;
        Object from=getImage.invoke(src),to=getImage.invoke(dst);
        if(from==null||to==null||from==to)return false;
        try{
            blit.invoke(null,from,to);
            read.invoke(to);
        }finally{rebind.invoke(pass);}
        return true;
    }
}
