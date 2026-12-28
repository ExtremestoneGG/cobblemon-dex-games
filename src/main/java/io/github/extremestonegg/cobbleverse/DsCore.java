package io.github.extremestonegg.cobbleverse;

import com.sun.jna.*;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** DS-only libretro adapter. Loaded exclusively in the local helper JVM. */
final class DsCore implements AutoCloseable {
    static final int WIDTH=256, HEIGHT=384, PIXELS=WIDTH*HEIGHT;
    static final String HASH=CorePins.DS_HASH;
    private static final int[] BUTTON={2,2048,4,8,64,128,32,16,1,1024,512,256};
    interface Log extends Callback {void line(int level,Pointer format);}
    // This core calls RETRO_LOG_INFO unconditionally on boot. Do not parse native varargs.
    private final Log log=(level,message)->{};
    private final Map<String,Memory> settings=new HashMap<>();
    private final MgbaRuntime.Environment env=this::environment;
    private final MgbaRuntime.Input input=this::input;
    private final MgbaRuntime.Poll poll=()->{};
    private final MgbaRuntime.Audio audio=this::audio;
    private final MgbaRuntime.Video video=this::video;
    private final MgbaRuntime.Sample sample=(l,r)->{};
    private final Memory path,save;
    private final MgbaRuntime.Retro api;
    private boolean initialized,loaded,display;
    private int format=-1,keys,touch=-1;
    short[] pixels;
    private short[] incoming;
    int scale;
    private boolean variableUpdate;
    private final Memory[] skipOptions={string("0"),string("1"),string("5")};
    private int videoMode,stable;
    private static final int FULL_FRAMES_FOR_SAVE=3;
    private int fullFrames=FULL_FRAMES_FOR_SAVE;
    boolean changed;
    final byte[] pcm=new byte[16384];
    int bytes;
    long frame,rendered;
    double fps;
    static Path directory(Path root,UUID player){
        return directory(root,player,GameProfile.BLACK);
    }
    static Path directory(Path root,UUID player,GameProfile game){
        if(!game.ds())throw new IllegalArgumentException("O cartucho não é de DS.");
        return root.resolve("saves").resolve(player.toString()).resolve(game.name().toLowerCase(Locale.ROOT))
                .resolve(game.sha256).resolve("desmume-v1");
    }
    private static Memory string(String value){
        byte[] utf=value.getBytes(StandardCharsets.UTF_8);
        var result=new Memory(utf.length+1);
        result.write(0,utf,0,utf.length);result.setByte(utf.length,(byte)0);return result;
    }
    DsCore(Path root,Path folder) throws IOException {this(root,folder,1);}
    DsCore(Path root,Path folder,int scale) throws IOException {
        this(root,folder,scale,GameProfile.BLACK);
    }
    DsCore(Path root,Path folder,int scale,GameProfile game) throws IOException {
        if(!game.ds())throw new IOException("Perfil de DS inválido.");
        if(scale<1 || scale>3)throw new IOException("Resolução de DS inválida.");
        this.scale=scale;
        incoming=new short[PIXELS*scale*scale];
        var rom=game.verify(root.resolve("roms"));
        var dll=EngineBundle.DS.prepare(root);
        if(Native.POINTER_SIZE!=8)throw new IOException("Use o Java de 64 bits.");
        Files.createDirectories(folder);
        path=string(rom.toAbsolutePath().toString());save=string(folder.toAbsolutePath().toString());
        settings.put("desmume_mic_mode",string("pattern"));
        settings.put("desmume_pointer_type",string("touch"));
        settings.put("desmume_pointer_mouse",string("enabled"));
        settings.put("desmume_screens_layout",string("top/bottom"));
        settings.put("desmume_internal_resolution",string((WIDTH*scale)+"x"+(HEIGHT/2*scale)));
        settings.put("desmume_screens_gap",string("0"));
        settings.put("desmume_frameskip",skipOptions[0]);
        settings.put("desmume_opengl_mode",string("disabled"));
        configure(root,false);
        api=Native.load(dll.toAbsolutePath().toString(),MgbaRuntime.Retro.class);
        try(var info=new Memory(80)){
            if(api.retro_api_version()!=1)throw new IOException("API incompatível");
            api.retro_set_environment(env);api.retro_set_input_poll(poll);
            api.retro_set_input_state(input);api.retro_set_video_refresh(video);
            api.retro_set_audio_sample(sample);api.retro_set_audio_sample_batch(audio);
            api.retro_init();initialized=true;
            info.clear();info.setPointer(0,path);
            if(api.retro_load_game(info)==0)throw new IOException("Falha ao abrir "+game.title());
            loaded=true;info.clear();api.retro_get_system_av_info(info);
            fps=info.getDouble(24);
            System.out.println("DS "+info.getInt(0)+"x"+info.getInt(4)+" format="+format+" fps="+fps+" audio="+info.getDouble(32));
            if(info.getInt(0)!=WIDTH*scale || info.getInt(4)!=HEIGHT*scale || format!=2 || !(fps>58 && fps<61)
                    || info.getDouble(32)!=44100)throw new IOException("Perfil audiovisual incompatível");
        }catch(IOException|LinkageError|RuntimeException e){close();throw e;}
    }
    void configure(Path root,boolean live){
        var options=CoreOptions.load(root,CoreOptions.Engine.DS);
        options.variables(live).forEach((key,value)->{
            Memory old=settings.put(key,string(value));
            if(old!=null)old.close();
        });
        variableUpdate=live;
    }
    // Libretro checks variables at a frame boundary and resets only its video buffers.
    void resolution(int factor){
        if(factor==scale || factor<1 || factor>3)return;
        scale=factor;
        incoming=new short[PIXELS*scale*scale];
        pixels=null;
        var old=settings.put("desmume_internal_resolution",string((WIDTH*scale)+"x"+(HEIGHT/2*scale)));
        if(old!=null)old.close();
        variableUpdate=true;
    }
    // The core still runs CPU, inputs and audio every step. A visible LCD may only
    // skip one late presentation in a row. Never skip the first frame after resize.
    void scheduleVideo(boolean hidden,boolean fullVideo,long late,long period){
        // Avoid reconfiguring the core every other frame on the edge of a slowdown.
        if(fullVideo||hidden||late>period/2)stable=0;
        else if(stable<5)stable++;
        int mode=fullVideo?0:hidden?2:late>period || (videoMode==1 && stable<5)?1:0;
        if(mode==videoMode)return;
        videoMode=mode;
        settings.put("desmume_frameskip",skipOptions[mode]);
        variableUpdate=true;
    }
    private byte environment(int cmd,Pointer data){
        switch(cmd){
            case 27 -> data.setPointer(0,CallbackReference.getFunctionPointer(log));
            case 3 -> data.setByte(0,(byte)1);
            case 9,30,31 -> data.setPointer(0,save);
            case 10 -> {if(data.getInt(0)!=2)return 0;format=2;}
            case 15 -> {
                var m=settings.get(data.getPointer(0).getString(0));
                data.setPointer(8,m);
                if(m==null)return 0;
            }
            case 17 -> {data.setByte(0,(byte)(variableUpdate?1:0));variableUpdate=false;}
            case 32,37 -> {return (byte)(data.getInt(0)==WIDTH*scale && data.getInt(4)==HEIGHT*scale?1:0);}
            default -> {return 0;}
        }
        return 1;
    }
    private short input(int port,int device,int index,int id){
        if(port!=0||index!=0)return 0;
        if(device==1 && id>=0 && id<BUTTON.length)return (short)((keys&BUTTON[id])!=0?1:0);
        if(device==6 && touch>=0){
            return switch(id){
                case 0 -> (short)(((touch&255)*2+1)*32768/WIDTH-32768);
                case 1 -> (short)((192+(touch>>>8))*65536/HEIGHT+85-32768);
                case 2,3 -> 1;
                default -> 0;
            };
        }
        return 0;
    }
    private void video(Pointer data,int width,int height,long pitch){
        if(!display || data==null || width!=WIDTH*scale || height!=HEIGHT*scale || pitch<2L*width || pitch>8L*width)return;
        if(pitch==2L*width)data.read(0,incoming,0,incoming.length);
        else for(int row=0;row<height;row++)data.read(row*pitch,incoming,row*width,width);
        rendered++;
        if(Arrays.equals(incoming,pixels))return;
        short[] previous=pixels;
        pixels=incoming;
        incoming=previous==null?new short[pixels.length]:previous;
        changed=true;
    }
    private long audio(Pointer data,long samples){
        if(display && data!=null && samples>0 && samples<=(pcm.length-bytes)/4){
            data.read(0,pcm,bytes,(int)samples*4);bytes+=4*(int)samples;
        }
        return samples;
    }
    void step(int keys,int touch,boolean display){
        this.keys=keys;this.touch=touch;this.display=display;changed=false;bytes=0;api.retro_run();frame++;
        // A state captured with native frameskip can pass its digest yet fail at the
        // next retro_run. Count complete native steps even when the LCD is hidden.
        fullFrames=videoMode==0?Math.min(fullFrames+1,FULL_FRAMES_FOR_SAVE):0;
    }
    boolean checkpointReady(){return fullFrames==FULL_FRAMES_FOR_SAVE;}
    Pointer systemRam()throws IOException{
        if(api.retro_get_memory_size(2)!=4194304)throw new IOException("Perfil de memória do DS incompatível.");
        return api.retro_get_memory_data(2);
    }
    int size() throws IOException {
        long n=api.retro_serialize_size();
        if(n<=0 || n>32*1024*1024)throw new IOException("Estado DS inválido");
        return (int)n;
    }
    byte[] capture() throws IOException{
        if(!checkpointReady())throw new IOException("Aguardando quadros completos do DS.");
        int n=size();
        try(var state=new Memory(n)){
            state.clear();
            if(api.retro_serialize(state,n)==0)throw new IOException("O DS não confirmou o estado");
            return state.getByteArray(0,n);
        }
    }
    void restore(byte[] data,long frame) throws IOException{
        if(frame<0 || data.length!=size())throw new IOException("Estado de DS incompatível");
        try(var state=new Memory(data.length)){
            state.write(0,data,0,data.length);
            if(api.retro_unserialize(state,data.length)==0)throw new IOException("Falha ao retomar o DS");
            this.frame=frame;
        }
    }
    @Override public void close(){
        if(loaded){loaded=false;api.retro_unload_game();}
        if(initialized){initialized=false;api.retro_deinit();}
    }
}
