package io.github.extremestonegg.cobbleverse;
import com.sun.jna.*;
import java.io.IOException;

/** Private offscreen GL context owned by the 3DS worker, independent of Minecraft's renderer. */
final class CtrGl implements AutoCloseable {
    interface Window extends Library {
        int glfwInit();
        void glfwWindowHint(int option,int value);
        Pointer glfwCreateWindow(int width,int height,String name,Pointer monitor,Pointer share);
        void glfwMakeContextCurrent(Pointer handle);
        Pointer glfwGetProcAddress(String name);
        Pointer glfwGetProcAddress(Pointer name);
        void glfwDestroyWindow(Pointer handle);
        void glfwTerminate();
    }
    interface Fb extends Callback { long buffer(); }
    interface Proc extends Callback { Pointer address(Pointer name); }
    interface GL extends Library {
        void glReadPixels(int x,int y,int w,int h,int format,int type,Pointer pixels);
        void glPixelStorei(int key,int value);
    }
    private final Window window;
    private final GL gl=Native.load("opengl32",GL.class);
    private Pointer handle,reset,destroy;
    private Memory pixels;
    private int width,height;
    private int framebuffer,color;
    private Function bind;
    private final Fb target=()->Integer.toUnsignedLong(framebuffer);
    private final Proc resolver;
    boolean bottom;
    CtrGl(String lib,int scale)throws IOException{
        window=Native.load(lib,Window.class);
        resolver=window::glfwGetProcAddress;
        if(window.glfwInit()==0)throw new IOException("GLFW indisponível.");
        window.glfwWindowHint(0x20004,0);
        window.glfwWindowHint(0x20001,0);
        window.glfwWindowHint(0x2000c,0);
        window.glfwWindowHint(0x22002,4);
        window.glfwWindowHint(0x22003,3);
        window.glfwWindowHint(0x22008,0x32001);
        handle=window.glfwCreateWindow(64,64,"Dex Games",null,null);
        if(handle==null){window.glfwTerminate();throw new IOException("Contexto GL indisponível.");}
        window.glfwMakeContextCurrent(handle);
        try(var id=new Memory(4)){
            bind=proc("glBindFramebuffer");
            proc("glGenFramebuffers").invokeVoid(new Object[]{1,id});
            framebuffer=id.getInt(0);
            proc("glGenRenderbuffers").invokeVoid(new Object[]{1,id});
            color=id.getInt(0);
            if(framebuffer==0||color==0)throw new IllegalStateException("Buffer GL indisponível");
            resize(scale);
        }catch(RuntimeException failure){close();throw new IOException("Falha na imagem do 3DS.",failure);}
    }
    private Function proc(String name){
        var fn=window.glfwGetProcAddress(name);
        if(fn==null)throw new IllegalStateException(name);
        return Function.getFunction(fn);
    }
    void resize(int scale){
        if(width==400*scale)return;
        width=400*scale;height=480*scale;
        // The OS may clamp a hidden window to the monitor's work area. A dedicated
        // offscreen color attachment keeps the upper LCD intact even at 1200 × 1440.
        bind.invokeVoid(new Object[]{0x8d40,framebuffer});
        proc("glBindRenderbuffer").invokeVoid(new Object[]{0x8d41,color});
        proc("glRenderbufferStorage").invokeVoid(new Object[]{0x8d41,0x8058,width,height});
        proc("glFramebufferRenderbuffer").invokeVoid(new Object[]{0x8d40,0x8ce0,0x8d41,color});
        int status=proc("glCheckFramebufferStatus").invokeInt(new Object[]{0x8d40});
        proc("glBindRenderbuffer").invokeVoid(new Object[]{0x8d41,0});
        bind.invokeVoid(new Object[]{0x8d40,0});
        if(status!=0x8cd5)throw new IllegalStateException("Buffer GL incompleto");
        if(pixels!=null)pixels.close();
        pixels=new Memory((scale==1?4L:2L)*width*height);
    }
    byte attach(Pointer d){
        System.out.println("GL type="+d.getInt(0)+" target="+d.getInt(36)+"."+d.getInt(40)+" bottom="+d.getByte(34));
        if(d.getInt(0)!=1&&d.getInt(0)!=3)return 0;
        reset=d.getPointer(8);destroy=d.getPointer(48);
        d.setPointer(16,CallbackReference.getFunctionPointer(target));
        d.setPointer(24,CallbackReference.getFunctionPointer(resolver));
        bottom=d.getByte(34)!=0;
        return 1;
    }
    void start(){if(reset!=null)Function.getFunction(reset).invokeVoid(new Object[0]);}
    Pointer read(){
        bind.invokeVoid(new Object[]{0x8ca8,framebuffer});
        gl.glPixelStorei(0x0d02,0);
        gl.glPixelStorei(0x0d05,4);
        // BGRA is faster at native size. At 2× and 3× read RGB565 directly
        // to halve GPU readback traffic and avoid a second full CPU conversion.
        if(width==400)gl.glReadPixels(0,0,width,height,0x80e1,0x1401,pixels);
        else gl.glReadPixels(0,0,width,height,0x1907,0x8363,pixels);
        bind.invokeVoid(new Object[]{0x8ca8,0});
        return pixels;
    }
    public void close(){
        if(handle==null)return;
        if(destroy!=null)Function.getFunction(destroy).invokeVoid(new Object[0]);
        window.glfwMakeContextCurrent(null);
        window.glfwDestroyWindow(handle);window.glfwTerminate();handle=null;
        if(pixels!=null)pixels.close();
    }
}
