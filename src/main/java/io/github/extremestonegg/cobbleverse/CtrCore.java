package io.github.extremestonegg.cobbleverse;

import com.sun.jna.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Native code runs only in the isolated win-x64 3DS helper. */
final class CtrCore implements AutoCloseable {
    static final String VIDEO_HASH=CorePins.CTR_HASH;
    private static final String HASH="2d492e942149a3789303ad013163015c66c6e13b490d84eb664acd2b1febcdb1";
    private static final String LINK_HASH="46de34fd00cd61ea8bfbec577df19e32fc179db132d4cc08228db5c7d2c4740f";
    private static final String LEGACY_LINK="4a51d260c0fc4ca4b2af6f5aeb22d63fa96962d7dae0b7f4409ebdc1d72dad04";
    final boolean supportsBags;
    static final int PIXELS=400*480;
    private static final int[] BUTTON={2,2048,4,8,64,128,32,16,1,1024,512,256};
    private final Memory path,save;
    private CtrGl gl;
    private CtrVk vk;
    final int renderer;
    boolean usesVulkan(){return vk!=null;}
    private final CtrResume resume;
    void checkpoint()throws IOException{resume.save(api);}
    private final MgbaRuntime.Retro api;
    private int[] raw,previous;
    private short[] packed,priorPacked;
    short[] pixels;
    int scale;
    private boolean changed;
    final byte[] pcm=new byte[32768];
    private int keys,touch=-1;
    int bytes,stick=100;
    private boolean draw,initialized,loaded;
    boolean rendered;
    private final HashMap<String,Memory> config=new HashMap<>();
    private final DsCore.Log log=(level,data)->{
        // The native core can emit thousands of debug events every frame.
    };
    private final MgbaRuntime.Environment environment=this::environment;
    private final MgbaRuntime.Video video=this::video;
    private final MgbaRuntime.Input input=this::input;
    private final MgbaRuntime.Audio audio=this::audio;
    private final MgbaRuntime.Sample sample=(l,r)->{};
    private final MgbaRuntime.Poll poll=()->{};
    private static Memory string(String s){
        var b=s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var m=new Memory(b.length+1);m.clear();m.write(0,b,0,b.length);return m;
    }
    CtrCore(Path root,Path folder,CtrGame game,String glfw)throws IOException{
        boolean linked=game.hasLink(root);
        boolean bundled=EngineBundle.CTR.present();
        var videoCore=bundled?EngineBundle.CTR.prepare(root):root.resolve("3ds/azahar_dex25.dll");
        var lib=Files.isRegularFile(videoCore,LinkOption.NOFOLLOW_LINKS)?videoCore:
                linked?CtrGame.linkLibrary(root):root.resolve("3ds/azahar_libretro.dll");
        var actual=bundled?VIDEO_HASH:lib.equals(videoCore)?CtrGame.verify(lib,VIDEO_HASH):
                linked?CtrGame.verify(lib,LINK_HASH,LEGACY_LINK):CtrGame.verify(lib,HASH);
        supportsBags=linked&&(LINK_HASH.equals(actual)||VIDEO_HASH.equals(actual));
        path=string(game.checked(root).toString());
        CtrUpdate.install(root,folder,game);
        save=string(folder.toString());
        resume=new CtrResume(root,folder,game,HASH);
        var options=CtrOptions.load(root).variables();
        scale=Integer.parseInt(options.get("citra_resolution_factor"));
        // Pin the accelerated path and reuse the per-profile disk cache across sessions.
        for(String key:List.of("citra_use_cpu_jit","citra_use_hw_shader","citra_use_shader_jit"))
            config.put(key,string("enabled"));
        config.put("citra_layout_option",string("default"));
        config.put("citra_enable_mouse_touchscreen",string("disabled"));
        config.put("citra_enable_touch_touchscreen",string("enabled"));
        api=Native.load(lib.toString(),MgbaRuntime.Retro.class);
        try(var info=new Memory(80)){
            if(api.retro_api_version()!=1)throw new IOException("API 3DS indisponível");
            api.retro_set_environment(environment);api.retro_set_input_poll(poll);api.retro_set_input_state(input);
            api.retro_set_video_refresh(video);api.retro_set_audio_sample(sample);api.retro_set_audio_sample_batch(audio);
            api.retro_init();initialized=true;
            if(VIDEO_HASH.equals(actual))vk=CtrVk.open(lib,scale,options);
            if(vk==null){
                if("Vulkan".equals(options.get("citra_graphics_api")))
                    System.out.println("3DS | Vulkan indisponível no motor ou driver. Usando OpenGL.");
                gl=new CtrGl(glfw,scale);
                options.put("citra_graphics_api","OpenGL");
            }
            buffers(scale);
            renderer=vk==null?DsBridge.OPENGL:DsBridge.VULKAN
                    |("enabled".equals(options.get("citra_async_shader_compilation"))?DsBridge.ASYNC_SHADERS:0)
                    |("enabled".equals(options.get("citra_async_presentation"))?DsBridge.ASYNC_PRESENT:0);
            options.forEach((key,value)->config.put(key,string(value)));
            System.out.println("3DS | "+options.get("citra_graphics_api")+" | "+scale+"x"+
                    (vk==null?"":" | shaders assíncronos "+options.get("citra_async_shader_compilation")+
                    " | apresentação assíncrona "+options.get("citra_async_presentation")));
            info.clear();info.setPointer(0,path);
            if(api.retro_load_game(info)==0)throw new IOException("Falha ao abrir "+game.title);
            loaded=true;
            if(vk!=null)vk.start();else gl.start();
            info.clear();api.retro_get_system_av_info(info);
            if(info.getInt(0)!=400*scale||info.getInt(4)!=480*scale||info.getDouble(32)!=32728||info.getDouble(24)!=60)
                throw new IOException("Modo de vídeo 3DS desconhecido");
            resume.load(api);
        }catch(IOException|RuntimeException|LinkageError e){close();throw e;}
    }
    private void buffers(int factor){
        scale=factor;
        pixels=new short[PIXELS*scale*scale];
        raw=scale==1&&vk==null?new int[pixels.length]:null;
        packed=scale>1||vk!=null?new short[pixels.length]:null;
        previous=null;priorPacked=null;
    }
    // The emulation thread alone owns these buffers. Update immediately before retro_run.
    void configure(Path root){
        var values=CtrOptions.load(root).variables(true);
        int factor=Integer.parseInt(values.get("citra_resolution_factor"));
        if(factor!=scale){
            if(vk!=null)vk.resize(factor);else gl.resize(factor);
            buffers(factor);
        }
        values.forEach((key,value)->{
            var old=config.put(key,string(value));
            if(old!=null)old.close();
        });
        changed=true;
    }
    private byte environment(int cmd,Pointer data){
        switch(cmd){
            case 3->data.setByte(0,(byte)1);
            case 9,30,31->data.setPointer(0,save);
            case 10->{if(data.getInt(0)!=1)return 0;}
            case 14,65550->{return vk!=null?vk.attach(data):gl.attach(data);}
            case 65577->{return vk!=null?vk.provide(data):0;}
            case 65579->{return (byte)(vk!=null?1:0);}
            case 15->{
                var value=config.get(data.getPointer(0).getString(0));
                data.setPointer(8,value);
                if(value==null)return 0;
            }
            case 16->{}
            case 17->{data.setByte(0,(byte)(changed?1:0));changed=false;}
            case 27->data.setPointer(0,CallbackReference.getFunctionPointer(log));
            case 32,37->{if(data.getInt(0)!=400*scale||data.getInt(4)!=480*scale)return 0;}
            case 56->data.setInt(0,3);
            default->{return 0;}
        }
        return 1;
    }
    private short input(int port,int device,int index,int id){
        if(port!=0||index!=0)return 0;
        if(device==1&&id>=0&&id<BUTTON.length)return (short)((keys&BUTTON[id])!=0?1:0);
        if(device==5)return (short)((id==0?Integer.signum(keys&16)-Integer.signum(keys&32)
                :Integer.signum(keys&128)-Integer.signum(keys&64))*32767*stick/100);
        if(device==6&&touch>=0)return switch(id){
            case 0->(short)((40+((touch&255)+.5)*320/256)*65536/400-32768);
            case 1->(short)(((touch>>>8)+.5)*32768/192);
            case 2,3->1;
            default->0;
        };
        return 0;
    }
    private long audio(Pointer block,long n){
        if(n>0&&n<=(pcm.length-bytes)/4){block.read(0,pcm,bytes,(int)n*4);bytes+=(int)n*4;}
        return n;
    }
    private void video(Pointer data,int w,int h,long pitch){
        if(!draw||data==null||w!=400*scale||h!=480*scale)return;
        boolean gpu=Pointer.nativeValue(data)==-1;
        if(gpu){
            data=vk!=null?vk.read():gl.read();
            if(data==null)return;
        }
        else if(pitch!=4L*w)return;
        if(gpu&&(vk!=null||scale>1)){
            data.read(0,packed,0,packed.length);
            if(Arrays.equals(packed,priorPacked))return;
            if(gl!=null&&gl.bottom){
                for(int y=0;y<h;y++)System.arraycopy(packed,(h-1-y)*w,pixels,y*w,w);
            }else System.arraycopy(packed,0,pixels,0,packed.length);
            short[] spare=priorPacked;
            priorPacked=packed;
            packed=spare==null?new short[pixels.length]:spare;
            rendered=true;
            return;
        }
        if(raw==null)raw=new int[pixels.length];
        data.read(0,raw,0,raw.length);
        // A game may present the same frame twice. Keep emulation and audio running at full rate.
        if(Arrays.equals(raw,previous))return;
        for(int y=0;y<h;y++){
            int from=(gpu&&gl.bottom?h-1-y:y)*w;
            for(int x=0;x<w;x++){
                int v=raw[from+x];
                pixels[y*w+x]=(short)(((v>>>8)&0xf800)|((v>>>5)&0x7e0)|((v>>>3)&31));
            }
        }
        int[] spare=previous;
        previous=raw;
        raw=spare==null?new int[pixels.length]:spare;
        rendered=true;
    }
    void step(int buttons,int point,boolean visible){
        keys=buttons;touch=point;draw=visible;rendered=false;bytes=0;api.retro_run();
        if(vk!=null)vk.check();
    }
    public void close(){
        try{
            if(gl!=null)gl.close();
            if(vk!=null)vk.detach();
            if(loaded)api.retro_unload_game();
            if(initialized)api.retro_deinit();
        }finally{
            if(vk!=null)vk.close();
            path.close();save.close();config.values().forEach(Memory::close);
        }
    }
}
