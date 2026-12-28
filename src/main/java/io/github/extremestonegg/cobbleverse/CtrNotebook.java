package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.*;

/** The save owns capture flags. The open session can supply a newer party and PC. */
final class CtrNotebook {
    record Learn(int level,String move){}
    record Entry(String name,String types,int height,int weight,int[] stats,Learn[] moves){}
    CtrSprites icons;
    record Member(int id,int level,int hp,int max,boolean shiny,boolean egg,String nature,
                  String ability,String item,int friendship,String[] moves){}
    private static final String[] TYPES={"NORMAL","LUTADOR","VOADOR","VENENO","TERRA","PEDRA","INSETO","FANTASMA","ACO","FOGO","AGUA","PLANTA","ELETRICO","PSIQUICO","GELO","DRAGAO","SOMBRIO","FADA"};
    final CtrGame game;
    final Path folder;
    final Entry[] entries;
    final Member[] team;
    final int[] boxes;
    final BitSet seen=new BitSet(),caught=new BitSet();
    final boolean nativeSave;
    private final BitSet field=new BitSet();
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Dex Games - leituras 3DS").factory());
    static CompletableFuture<CtrNotebook> request(Path root,UUID owner,CtrGame game){
        return request(root,owner,game,null);
    }
    static CompletableFuture<CtrNotebook> request(Path root,UUID owner,CtrGame game,EmeraldLive.View live){
        return CompletableFuture.supplyAsync(()->{
            try{return load(root,owner,game,live);}
            catch(Exception e){CobbleverseClient.LOG.warn("Leitura 3DS indisponível para {}",game.title,e);return null;}
        },IO);
    }
    private static String label(DataInputStream in)throws IOException{
        int size=in.readUnsignedByte();
        if(size>=128)throw new IOException("Texto inválido");
        var b=new byte[size];in.readFully(b);
        return Normalizer.normalize(new String(b,StandardCharsets.UTF_8),Normalizer.Form.NFD)
                .replaceAll("\\p{M}+","").toUpperCase(Locale.ROOT).replace('♀','F').replace('♂','M');
    }
    private static int word(DataInputStream in)throws IOException{return in.readUnsignedByte()|(in.readUnsignedByte()<<8);}
    CtrNotebook(DataInputStream in,CtrGame game,Path folder,boolean nativeSave)throws IOException{
        this.game=game;this.folder=folder;this.nativeSave=nativeSave;
        if(Integer.reverseBytes(in.readInt())!=0x32525443)throw new IOException("Catálogo 3DS inválido");
        int n=word(in);
        if(n!=game.species)throw new IOException("Edição errada");
        entries=new Entry[n+1];
        for(int i=1;i<=n;i++){
            var name=label(in);
            if(in.readBoolean())seen.set(i);
            if(in.readBoolean()){caught.set(i);seen.set(i);}
            int a=in.readUnsignedByte(),b=in.readUnsignedByte();
            if(a>=TYPES.length||b>=TYPES.length)throw new IOException("Tipo inválido");
            int height=word(in),weight=word(in);
            int[] stats=new int[6];for(int j=0;j<6;j++)stats[j]=in.readUnsignedByte();
            Learn[] moves=new Learn[in.readUnsignedByte()];
            for(int j=0;j<moves.length;j++)moves[j]=new Learn(in.readUnsignedByte(),label(in));
            entries[i]=new Entry(name,TYPES[a]+(a==b?"":" / "+TYPES[b]),height,weight,stats,moves);
        }
        int count=in.readUnsignedByte();
        if(count>6)throw new IOException("Equipe inválida");
        team=new Member[count];
        for(int i=0;i<count;i++){
            int id=word(in),level=in.readUnsignedByte(),hp=word(in),max=word(in);
            if(id<1||id>n||level<1||level>100||hp>max)throw new IOException("Integrante inválido");
            boolean shiny=in.readBoolean(),egg=in.readBoolean();
            var nature=label(in);var ability=label(in);var item=label(in);
            int friendship=in.readUnsignedByte();
            String[] moves={label(in),label(in),label(in),label(in)};
            team[i]=new Member(id,level,hp,max,shiny,egg,nature,ability,item,friendship,moves);
            if(!egg)seen.set(id);
        }
        int pages=in.readUnsignedByte();
        if(pages>32)throw new IOException("PC inválido");
        boxes=new int[pages*30];
        for(int i=0;i<boxes.length;i++){
            boxes[i]=word(in);if(boxes[i]>n)throw new IOException("Espécie inválida");
        }
        if(in.read()!=-1)throw new IOException("Resposta incompatível");
        Path path=folder.resolve("observations.bin");
        if(Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)&&Files.size(path)<=101){
            field.or(BitSet.valueOf(Files.readAllBytes(path)));field.clear(0);field.clear(n+1,Math.max(n+1,field.length()));
            seen.or(field);
        }
    }
    private static CtrNotebook load(Path root,UUID owner,CtrGame game,EmeraldLive.View live)throws Exception{
        Path dir=game.folder(root,owner),main=CtrResume.nativeFile(dir,game);
        byte[] save=new byte[0];
        if(!Files.notExists(main,LinkOption.NOFOLLOW_LINKS)){
            if(!Files.isRegularFile(main,LinkOption.NOFOLLOW_LINKS)||Files.size(main)!=game.saveSize)
                throw new IOException("Aguarde a gravação do 3DS");
            var stamp=Files.getLastModifiedTime(main);
            save=Files.readAllBytes(main);
            if(!stamp.equals(Files.getLastModifiedTime(main)))throw new IOException("Gravação em andamento");
        }
        // A new campaign can have a preallocated SD file before its first valid save.
        // The catalog and live team are independent of the SD capture flags.
        try{return inspect(root,game,dir,live,save);}
        catch(EOFException e){
            if(save.length==0)throw e;
            return inspect(root,game,dir,live,new byte[0]);
        }
    }
    private static CtrNotebook inspect(Path root,CtrGame game,Path dir,EmeraldLive.View live,byte[] save)throws Exception{
        Path exe=EngineBundle.BLACK.prepare(root);
        var pb=new ProcessBuilder(exe.toString(),live==null?"inspect-3ds":"inspect-live",game.name()).directory(exe.getParent().toFile());
        pb.environment().put("DOTNET_BUNDLE_EXTRACT_BASE_DIR",exe.getParent().resolve("runtime").toString());
        var child=pb.redirectError(ProcessBuilder.Redirect.DISCARD).start();
        CompletableFuture.delayedExecutor(18,TimeUnit.SECONDS).execute(()->{if(child.isAlive())child.destroyForcibly();});
        try{
            try(var out=new DataOutputStream(child.getOutputStream())){
                out.writeInt(Integer.reverseBytes(save.length));out.write(save);
                if(live!=null){out.write(live.party());out.write(live.boxes());}
            }
            try(var in=new DataInputStream(new BufferedInputStream(child.getInputStream()))){
                var book=new CtrNotebook(in,game,dir,save.length!=0);
                if(child.waitFor()!=0)throw new IOException("Leitura incompleta");
                try{book.icons=new CtrSprites(game,game.checked(root));}
                catch(IOException e){CobbleverseClient.LOG.warn("Ícones do cartucho indisponíveis",e);}
                return book;
            }
        }finally{if(child.isAlive())child.destroyForcibly();}
    }
    void observe(int id){
        if(id<=0||id>=entries.length||seen.get(id))return;
        seen.set(id);field.set(id);
        byte[] snapshot=field.toByteArray();
        IO.execute(()->{
            try{
                var tmp=Files.createTempFile(Files.createDirectories(folder),"dex-",".tmp");
                try{
                    Files.write(tmp,snapshot);
                    Files.move(tmp,folder.resolve("observations.bin"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                }finally{Files.deleteIfExists(tmp);}
            }catch(IOException failed){CobbleverseClient.LOG.warn("Não foi possível guardar a observação local",failed);}
        });
    }
}
