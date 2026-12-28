package io.github.extremestonegg.cobbleverse;

import com.sun.jna.*;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static java.nio.file.StandardCopyOption.*;
import static java.nio.file.StandardOpenOption.*;

/** Single, worker-owned Win64 libretro core. Never accepts a core path from a world or a packet. */
final class MgbaRuntime implements GameRuntime {
    static final String CORE=CorePins.GBA_HASH;
    private static final int MAX=4<<20;
    private static final AtomicBoolean IN_USE=new AtomicBoolean();
    private static final int[] KEYS={2,0,4,8,64,128,32,16,1,0,512,256};
    private final GameProfile profile;
    private final byte[] header;

    interface Environment extends Callback {byte invoke(int cmd,Pointer value);}
    interface Input extends Callback {short invoke(int port,int device,int index,int id);}
    interface Video extends Callback {void invoke(Pointer data,int width,int height,long pitch);}
    interface Audio extends Callback {long invoke(Pointer data,long frames);}
    interface Sample extends Callback {void invoke(short l,short r);}
    interface Poll extends Callback {void invoke();}
    interface Retro extends Library {
        void retro_set_environment(Environment c);
        void retro_set_input_poll(Poll c);
        void retro_set_input_state(Input c);
        void retro_set_video_refresh(Video c);
        void retro_set_audio_sample(Sample c);
        void retro_set_audio_sample_batch(Audio c);
        void retro_init();
        int retro_api_version();
        byte retro_load_game(Pointer info);
        void retro_get_system_av_info(Pointer info);
        void retro_run();
        long retro_serialize_size();
        byte retro_serialize(Pointer state,long len);
        byte retro_unserialize(Pointer state,long len);
        long retro_get_memory_size(int id);
        Pointer retro_get_memory_data(int id);
        void retro_unload_game();
        void retro_deinit();
    }
    private final Environment environment=this::environment;
    private final Input input=(p,d,i,k)->(short)(p==0 && d==1 && k>=0 && k<KEYS.length && (this.buttons&KEYS[k])!=0?1:0);
    private final Video video=this::video;
    private final Audio audio=this::audio;
    private final Poll poll=()->{};
    private final Sample sample=this::sample;
    private final Path folder;
    private final Map<String,Memory> settings=new HashMap<>();
    private static volatile long revision;
    private long applied;
    private Path optionsRoot;
    private boolean changed;
    static void refresh(){revision++;}
    private void configure(boolean live){
        applied=revision;
        CoreOptions.load(optionsRoot,CoreOptions.Engine.GBA).variables(live).forEach((key,value)->{
            byte[] bytes=value.getBytes(StandardCharsets.US_ASCII);
            var data=new Memory(1L+bytes.length);
            data.clear();data.write(0,bytes,0,bytes.length);
            Memory old=settings.put(key,data);
            if(old!=null)old.close();
        });
        changed=live;
    }
    private FileChannel lockFile;
    private Retro core;
    private boolean loaded,initialized,restoredBackup,draw=true,closed;
    private long frame;
    private int format=-1,buttons,bytes,rate;
    private Pointer iw,ew;
    private final byte[] pixels=new byte[240*160*3],pcm=new byte[16384];
    private final short[] sound=new short[8192],rgb16=new short[256*160];
    private final int[] rgb32=new int[256*160];
    private MgbaRuntime(Path dir,GameProfile profile){
        folder=dir;this.profile=profile;
        header=("CGR1"+profile.sha256).getBytes(StandardCharsets.US_ASCII);
    }

    static MgbaRuntime open(Path root,UUID player,GameProfile profile) throws IOException {
        if(profile.ds() || profile.legacy(root,player))throw new IOException("Motor incompatível.");
        var dir=profile.folder(root.toAbsolutePath().normalize(),player);
        if(!IN_USE.compareAndSet(false,true))throw new IOException("O motor já está rodando.");
        var game=new MgbaRuntime(dir,profile);
        try{game.start(root);return game;}
        catch(IOException | RuntimeException | LinkageError e){game.close();throw e;}
    }

    private void start(Path root) throws IOException {
        var rom=profile.verify(root.resolve("roms"));
        var dll=EngineBundle.GBA.prepare(root);
        if(Native.POINTER_SIZE!=8)throw new IOException("Use o Java de 64 bits.");
        for(var p=folder;p!=null && !p.equals(root.toAbsolutePath().normalize());p=p.getParent())
            if(Files.exists(p,LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Pasta de progresso inválida.");
        Files.createDirectories(folder);
        lockFile=FileChannel.open(folder.resolve("session.lock"),CREATE,WRITE,LinkOption.NOFOLLOW_LINKS);
        if(lockFile.tryLock()==null)throw new IOException("A partida do jogo está em uso.");
        optionsRoot=root;configure(false);
        core=Native.load(dll.toString(),Retro.class);
        if(core.retro_api_version()!=1)throw new IOException("Versão do motor incompatível.");
        core.retro_set_environment(environment);
        core.retro_set_input_poll(poll);
        core.retro_set_input_state(input);
        core.retro_set_video_refresh(video);
        core.retro_set_audio_sample(sample);
        core.retro_set_audio_sample_batch(audio);
        core.retro_init();initialized=true;
        byte[] raw=Files.readAllBytes(rom);
        try(var data=new Memory(raw.length);var info=new Memory(64);var path=new Memory(64)){
            data.write(0,raw,0,raw.length);
            path.setString(0,profile.fileName);
            info.clear();info.setPointer(0,path);info.setPointer(8,data);info.setLong(16,raw.length);
            if(core.retro_load_game(info)==0)throw new IOException("Não foi possível iniciar o jogo.");
            loaded=true;
            core.retro_get_system_av_info(info);
            rate=(int)Math.round(info.getDouble(32));
            if(info.getInt(0)!=240 || info.getInt(4)!=160 || (rate!=32768 && rate!=65536) || format<0)
                throw new IOException("Formato do jogo incompatível. Áudio "+rate+", vídeo "+format);
        }
        load();
    }

    private byte environment(int cmd,Pointer data){
        switch(cmd){
            case 3 -> data.setByte(0,(byte)1);
            case 10 -> {int value=data.getInt(0);if(value<0 || value>2)return 0;format=value;}
            case 15 -> {
                var value=settings.get(data.getPointer(0).getString(0));
                data.setPointer(8,value);
                if(value==null)return 0;
            }
            case 16 -> {}
            case 17 -> {data.setByte(0,(byte)(changed?1:0));changed=false;}
            case 0x10024 -> {
                Pointer desc=data.getPointer(0);
                int n=data.getInt(8);
                for(int i=0;i<n && i<32;i++){
                    long off=i*64L,start=desc.getLong(off+24),len=desc.getLong(off+48);
                    Pointer ptr=desc.getPointer(off+8);
                    if(ptr==null || desc.getLong(off+16)!=0)continue;
                    if(start==0x3000000 && len==32768)iw=ptr;
                    if(start==0x2000000 && len==262144)ew=ptr;
                }
            }
            default -> {return 0;}
        }
        return 1;
    }

    private void sample(short l,short r){
        if(!draw)return;
        int value=(l+r)/2;
        for(int n=0;n<(rate==32768?2:1) && bytes+2<=pcm.length;n++){
            pcm[bytes++]=(byte)value;pcm[bytes++]=(byte)(value>>8);
        }
    }
    private long audio(Pointer data,long frames){
        if(draw && data!=null && frames>0 && frames<=sound.length/2){
            data.read(0,sound,0,(int)frames*2);
            for(int i=0;i<frames*2;i+=2)sample(sound[i],sound[i+1]);
        }
        return frames;
    }
    private void video(Pointer data,int w,int h,long pitch){
        if(!draw || data==null || w!=240 || h!=160)return;
        int stride=(int)pitch/(format==1?4:2);
        if(stride<240 || stride>256)return;
        if(format==1)data.read(0,rgb32,0,stride*h);
        else data.read(0,rgb16,0,stride*h);
        int pos=0;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int k=y*stride+x;
            if(format==1){
                int v=rgb32[k];
                pixels[pos++]=(byte)(v>>16);pixels[pos++]=(byte)(v>>8);pixels[pos++]=(byte)v;
            }else{
                int v=rgb16[k]&65535;
                pixels[pos++]=(byte)(((v>>(format==2?11:10))&31)*255/31);
                pixels[pos++]=(byte)(format==2?((v>>5)&63)*255/63:((v>>5)&31)*255/31);
                pixels[pos++]=(byte)((v&31)*255/31);
            }
        }
    }

    public void step(int keys){
        if(applied!=revision)configure(true);
        buttons=keys;bytes=0;draw=true;core.retro_run();frame++;
    }
    public void background(){draw=false;buttons=0;bytes=0;for(int i=0;i<3;i++)core.retro_run();frame+=3;}
    public byte[] rgb(){return pixels;}
    public byte[] pcm(){return pcm;}
    public int audioBytes(){return bytes;}
    public long frame(){return frame;}
    public boolean recovered(){return restoredBackup;}
    public void close() throws IOException {
        if(closed)return;
        closed=true;
        try{
            if(loaded)core.retro_unload_game();
            if(initialized)core.retro_deinit();
        }finally{
            settings.values().forEach(Memory::close);
            try{if(lockFile!=null)lockFile.close();}finally{IN_USE.set(false);}
        }
    }

    private static byte[] hash(byte[] data){
        try{return MessageDigest.getInstance("SHA-256").digest(data);}
        catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    private int flashSize() throws IOException {
        long size=core.retro_get_memory_size(0);
        if(size<0 || size>1048576 || (size>0 && core.retro_get_memory_data(0)==null))
            throw new IOException("Flash do jogo inválida.");
        return (int)size;
    }
    private void load() throws IOException {
        boolean found=false;
        for(String name:List.of("current.cv","backup.cv")){
            Path path=folder.resolve(name);
            if(!Files.exists(path,LinkOption.NOFOLLOW_LINKS))continue;
            found=true;
            if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS) || Files.size(path)>MAX)continue;
            var raw=Files.readAllBytes(path);
            if(raw.length<header.length+48 || !Arrays.equals(header,0,header.length,raw,0,header.length) ||
                    !MessageDigest.isEqual(hash(Arrays.copyOf(raw,raw.length-32)),Arrays.copyOfRange(raw,raw.length-32,raw.length)))continue;
            var b=ByteBuffer.wrap(raw).position(header.length);
            long f=b.getLong();int n=b.getInt(),flash=b.getInt();
            if(n<=0 || n>=MAX || flash<0 || flash>1048576 || n+flash+32!=b.remaining() || f<0)continue;
            try(var state=new Memory(n)){
                state.write(0,raw,b.position(),n);
                if(core.retro_unserialize(state,n)==0)continue;
                if(flash>flashSize())continue;
                if(flash>0)core.retro_get_memory_data(0).write(0,raw,b.position()+n,flash);
                frame=f;restoredBackup=name.equals("backup.cv");return;
            }
        }
        if(found)throw new IOException("Falha na verificação da partida do jogo. Arquivos preservados.");
    }
    public void checkpoint() throws IOException {
        if(frame==0)return;
        long size=core.retro_serialize_size();
        int flash=flashSize();
        if(size<1 || size>MAX-flash-header.length-48)throw new IOException("Tamanho de estado do jogo inválido.");
        int n=(int)size;
        var b=ByteBuffer.allocate(header.length+16+n+flash);
        b.put(header).putLong(frame).putInt(n).putInt(flash);
        try(var state=new Memory(n)){
            state.clear();
            if(core.retro_serialize(state,n)==0)throw new IOException("O motor não confirmou a gravação do jogo.");
            state.read(0,b.array(),b.position(),n);
        }
        if(flash>0)core.retro_get_memory_data(0).read(0,b.array(),b.position()+n,flash);
        var tmp=folder.resolve("pending.tmp");var current=folder.resolve("current.cv");
        Files.write(tmp,b.array(),CREATE,TRUNCATE_EXISTING,WRITE,LinkOption.NOFOLLOW_LINKS);
        Files.write(tmp,hash(b.array()),APPEND,SYNC,LinkOption.NOFOLLOW_LINKS);
        if(!restoredBackup && Files.isRegularFile(current,LinkOption.NOFOLLOW_LINKS)){
            Files.copy(current,folder.resolve("previous.tmp"),REPLACE_EXISTING);
            Files.move(folder.resolve("previous.tmp"),folder.resolve("backup.cv"),ATOMIC_MOVE,REPLACE_EXISTING);
        }
        Files.move(tmp,current,ATOMIC_MOVE,REPLACE_EXISTING);
        restoredBackup=false;
    }
    // Ruby/Sapphire store the party in IWRAM. The verified PT-BR Kanto builds use
    // EWRAM and randomize all three save blocks together at each load.
    public EmeraldLive.View roster(){
        if(iw==null || ew==null)return null;
        if(profile==GameProfile.EMERALD){
            if((iw.getInt(0x22c4)&~1)!=0x08085e5c || iw.getByte(0xf2c)!=0)return null;
            int save1=iw.getInt(0x5d8c),trainer=iw.getInt(0x5d90),storage=iw.getInt(0x5d94);
            int shift=storage-0x02029808;
            if(shift<0 || shift>0x7c || (shift&3)!=0 || trainer!=0x02024a54+shift || save1!=0x02025a00+shift)return null;
            int count=ew.getByte(EmeraldLive.PARTY-0x02000000);
            if(count<1 || count>6 || Byte.toUnsignedInt(ew.getByte(storage-0x02000000))>=14)return null;
            return new EmeraldLive.View(storage+4,ew.getByteArray(EmeraldLive.PARTY-0x02000000,603),
                    ew.getByteArray(storage-0x02000000+4,33600),ew.getByteArray(trainer-0x02000000,14));
        }
        boolean hoenn=!profile.kanto();
        int storage=0x020300a0,trainer=0x02024ea4;
        if(hoenn){
            int field=profile==GameProfile.RUBY?0x080543c4:0x080543c8;
            if((iw.getInt(0x1774)&~1)!=field || iw.getByte(0x6a4)!=0)return null;
        }else{
            if((iw.getInt(0x30f4)&~1)!=0x08056b6c || iw.getByte(0xf9c)!=0)return null;
            storage=iw.getInt(0x5010);
            trainer=iw.getInt(0x500c);
            int shift=storage-0x02029330;
            if(shift<0 || shift>0x7c || (shift&3)!=0 || trainer!=0x020245a0+shift ||
                    iw.getInt(0x5008)!=0x02025544+shift)return null;
        }
        Pointer partyRam=hoenn?iw:ew;
        int n=partyRam.getByte(hoenn?0x4350:0x24041);
        if(n<1 || n>6 || Byte.toUnsignedInt(ew.getByte(storage-0x02000000))>=14)return null;
        byte[] party=new byte[603];party[0]=(byte)n;
        partyRam.read(hoenn?0x4360:0x2429c,party,3,600);
        return new EmeraldLive.View(storage+4,party,ew.getByteArray(storage-0x02000000+4,33600),
                ew.getByteArray(trainer-0x02000000,14));
    }
    private void write(EmeraldLive.View view){
        boolean rs=profile==GameProfile.RUBY || profile==GameProfile.SAPPHIRE;
        Pointer partyRam=rs?iw:ew;
        int count=rs?0x4350:profile.kanto()?0x24041:EmeraldLive.PARTY-0x02000000;
        partyRam.write(rs?0x4360:profile.kanto()?0x2429c:count+3,view.party(),3,600);
        ew.write(view.address()-0x02000000,view.boxes(),0,33600);
        partyRam.setByte(count,view.party()[0]);
    }
    public DexFlags.Snapshot dex(EmeraldLive.View at){
        var flags=DexFlags.gba(profile,at);
        return flags.read(ew.getByteArray(flags.start(),flags.length()));
    }
    public boolean register(EmeraldLive.View at,DexFlags.Scan scan)throws IOException{
        if(!at.same(roster()))return false;
        var patch=DexFlags.gba(profile,at).plan(scan,ew);
        if(patch.count==0)return true;
        checkpoint();
        Files.copy(folder.resolve("current.cv"),folder.resolve("pre-scan.cv"),REPLACE_EXISTING);
        try{
            patch.apply();
            if(!at.same(roster()))throw new IOException("Equipe divergente ao registrar.");
            checkpoint();return true;
        }catch(IOException|RuntimeException error){patch.revert();throw error;}
    }
    public boolean applyRoster(EmeraldLive.View from,EmeraldLive.View to) throws IOException {
        if(!from.same(roster()))return false;
        if(to.address()!=from.address() || to.party().length!=603 || to.boxes().length!=33600)
            throw new IOException("Posições inválidas no jogo.");
        checkpoint();
        Files.copy(folder.resolve("current.cv"),folder.resolve("pre-link.cv"),REPLACE_EXISTING);
        try{
            write(to);
            if(!to.same(roster()))throw new IOException("Equipe divergente no jogo.");
            checkpoint();return true;
        }catch(IOException|RuntimeException error){write(from);throw error;}
    }

    Path bagRoot(){return optionsRoot;}
    GbaBag.Snapshot bagSnapshot(GameProfile game)throws IOException{
        if(profile!=game)return null;
        return GbaBag.capture(profile,roster(),(offset,length)->ew.getByteArray(offset,length));
    }
    boolean applyBag(GbaBag.Snapshot before,boolean balls,byte[] proposed)throws IOException{
        if(!before.same(bagSnapshot(profile)) || proposed.length!=before.pocket(balls).length)return false;
        int at=before.address(balls);
        checkpoint();
        Files.copy(folder.resolve("current.cv"),folder.resolve("pre-bag.cv"),REPLACE_EXISTING);
        try{
            ew.write(at,proposed,0,proposed.length);
            if(!before.changed(balls,proposed).same(bagSnapshot(profile)))
                throw new IOException("O motor não confirmou o bolso alterado.");
            checkpoint();
            return true;
        }catch(IOException|RuntimeException error){
            ew.write(at,before.pocket(balls),0,proposed.length);
            throw error;
        }
    }
}
