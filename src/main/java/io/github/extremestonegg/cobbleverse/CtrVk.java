package io.github.extremestonegg.cobbleverse;

import com.sun.jna.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.Map;

/** Off-screen Vulkan only in the isolated 3DS worker. The core owns its queue and staging buffers. */
final class CtrVk implements AutoCloseable {
    private interface Api extends Library {
        Pointer dex_vk_open(Pointer proc,int scale,int delayed);
        int dex_vk_start();
        int dex_vk_read(Pointer dst,int length);
        int dex_vk_resize(int scale);
        void dex_vk_close();
    }
    private final NativeLibrary loader; // retain the Vulkan entry points through retro_deinit
    private final Api api;
    private final Pointer iface;
    private Memory buffer;
    private Pointer reset,destroy;
    private boolean started;
    private boolean failed;
    private CtrVk(NativeLibrary loader,Api api,Pointer iface,int scale){
        this.loader=loader;this.api=api;this.iface=iface;
        buffer=new Memory(2L*CtrCore.PIXELS*scale*scale);
    }
    static CtrVk open(Path lib,int scale,Map<String,String> settings){
        if(!"Vulkan".equals(settings.get("citra_graphics_api")))return null;
        try{
            Path path=Path.of(System.getenv("SystemRoot"),"System32","vulkan-1.dll");
            if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))return null;
            var loader=NativeLibrary.getInstance(path.toString());
            Api api=Native.load(lib.toString(),Api.class);
            boolean async="enabled".equals(settings.get("citra_async_presentation"));
            var iface=api.dex_vk_open(loader.getFunction("vkGetInstanceProcAddr"),scale,async?1:0);
            if(iface!=null)return new CtrVk(loader,api,iface,scale);
        }catch(RuntimeException|LinkageError e){
            System.out.println("Vulkan indisponível • "+e.getClass().getSimpleName());
        }
        return null;
    }
    byte attach(Pointer data){
        if(data.getInt(0)!=6)return 0; // RETRO_HW_CONTEXT_VULKAN on Win64
        reset=data.getPointer(8);destroy=data.getPointer(48);
        return (byte)(reset==null?0:1);
    }
    byte provide(Pointer data){data.setPointer(0,iface);return 1;}
    void start()throws IOException{
        if(reset==null)throw new IOException("O motor 3DS não solicitou o contexto Vulkan");
        if(api.dex_vk_start()!=1)throw new IOException("Falha ao iniciar o 3DS com Vulkan. Tente OpenGL.");
        started=true;
    }
    void resize(int scale){
        if(api.dex_vk_resize(scale)!=1)throw new IllegalStateException("Falha ao redimensionar o vídeo do 3DS");
        buffer.close();
        buffer=new Memory(2L*CtrCore.PIXELS*scale*scale);
    }
    Pointer read(){
        int result=api.dex_vk_read(buffer,(int)(buffer.size()/2));
        failed=result<0;
        return result==1?buffer:null;
    }
    void check(){
        if(failed)throw new IllegalStateException("Falha na imagem Vulkan do 3DS. Tente OpenGL.");
    }
    void detach(){
        if(started&&destroy!=null)Function.getFunction(destroy).invokeVoid(new Object[0]);
        started=false;
    }
    public void close(){
        api.dex_vk_close();
        buffer.close();
        java.lang.ref.Reference.reachabilityFence(loader);
    }
}
