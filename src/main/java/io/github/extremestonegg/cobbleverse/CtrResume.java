package io.github.extremestonegg.cobbleverse;

import com.sun.jna.Memory;
import java.nio.file.*;
import java.security.*;
import java.io.*;
import java.util.*;
import static java.nio.file.StandardCopyOption.*;

/** Local, opaque libretro state. Never replace native SD saves or restore across changed data. */
final class CtrResume {
    private static final int LIMIT=96<<20;
    private final Path folder,file,main;
    private final String key;
    CtrResume(Path root,Path folder,CtrGame game,String core){
        this.folder=folder;
        boolean update=CtrUpdate.present(root,game);
        key=game.sha+":"+core+":"+update;
        file=folder.resolve(update?"updated.cv":"base.cv");
        main=nativeFile(folder,game);
    }
    static Path nativeFile(Path folder,CtrGame game){return CtrGame.nativeFile(folder,game);}
    private static byte[] sha(byte[] data){
        try{return MessageDigest.getInstance("SHA-256").digest(data);}
        catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    private String identity()throws IOException{
        if(Files.notExists(main))return key+":empty";
        if(!Files.isRegularFile(main,LinkOption.NOFOLLOW_LINKS)||Files.size(main)>16<<20)
            throw new IOException("Save SD não reconhecido");
        return key+":"+HexFormat.of().formatHex(sha(Files.readAllBytes(main)));
    }
    void load(MgbaRuntime.Retro api)throws IOException{
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))return;
        byte[] data;
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)))){
            if(!in.readUTF().equals(identity())){
                System.out.println("Save nativo mudou. Retomada ignorada.");return;
            }
            int n=in.readInt();
            if(n<=0||n>LIMIT)throw new IOException("Tamanho de sessão inválido");
            byte[] digest=in.readNBytes(32);
            data=in.readNBytes(n);
            if(data.length!=n||in.read()!=-1||!Arrays.equals(digest,sha(data)))throw new IOException("Sessão incompleta");
        }catch(IOException ex){
            System.out.println("Retomada ignorada: "+ex.getMessage());return;
        }
        try(var memory=new Memory(data.length)){
            memory.write(0,data,0,data.length);
            if(api.retro_unserialize(memory,data.length)==0)throw new IOException("Não foi possível retomar o estado do 3DS");
        }
        System.out.println("Retomada 3DS confirmada");
    }
    void save(MgbaRuntime.Retro api)throws IOException{
        long n=api.retro_serialize_size();
        if(n<=0||n>LIMIT)throw new IOException("Estado indisponível");
        byte[] data;
        try(var memory=new Memory(n)){
            memory.clear();
            if(api.retro_serialize(memory,n)==0)throw new IOException("A gravação do 3DS falhou");
            data=memory.getByteArray(0,(int)n);
        }
        Path tmp=Files.createTempFile(folder,"state-",".tmp");
        try{
            try(var out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))){
                out.writeUTF(identity());out.writeInt(data.length);out.write(sha(data));out.write(data);
            }
            if(Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))
                Files.copy(file,file.resolveSibling(file.getFileName()+".previous"),REPLACE_EXISTING);
            Files.move(tmp,file,ATOMIC_MOVE,REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
        System.out.println("Sessão 3DS gravada: "+n);
    }
}
