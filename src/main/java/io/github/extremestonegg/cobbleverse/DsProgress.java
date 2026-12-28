package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.Arrays;
import java.util.zip.*;
import static java.nio.file.StandardCopyOption.*;

/** State and ROM identity travel together. Never replace the last good backup with a rejected image. */
final class DsProgress {
    private final Path current,backup,temp;
    private boolean recovered;
    private final String format;
    DsProgress(Path root){this(root,GameProfile.BLACK);}
    DsProgress(Path root,GameProfile game){
        format="DS1-"+game.sha256;
        current=root.resolve("current.cv");backup=root.resolve("backup.cv");temp=root.resolve("pending.tmp");
    }
    private static byte[] digest(byte[] data){
        try{return MessageDigest.getInstance("SHA-256").digest(data);}
        catch(NoSuchAlgorithmException ex){throw new AssertionError(ex);}
    }
    boolean load(DsCore core)throws IOException{
        return load(core,false);
    }
    boolean load(DsCore core,boolean backupOnly)throws IOException{
        boolean found=backupOnly;
        for(var file:backupOnly?new Path[]{backup}:new Path[]{current,backup}){
            if(!Files.exists(file,LinkOption.NOFOLLOW_LINKS))continue;
            found=true;
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>33554432)continue;
            try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))){
                if(!in.readUTF().equals(format))continue;
                long frame=in.readLong();
                int n=in.readInt();
                if(n!=core.size() || frame<0)continue;
                byte[] hash=in.readNBytes(32);
                try(var unzip=new InflaterInputStream(in)){
                    byte[] raw=unzip.readNBytes(n);
                    if(raw.length!=n || !Arrays.equals(hash,digest(raw)))continue;
                    core.restore(raw,frame);
                }
                recovered=file.equals(backup);
                if(backupOnly){
                    // Keep the rejected checkpoint even after the next successful save.
                    var path=current.resolveSibling("rejected-"+java.util.UUID.randomUUID()+".cv");
                    if(!Files.isRegularFile(current,LinkOption.NOFOLLOW_LINKS))throw new IOException("Ponto anterior ausente");
                    Files.copy(current,path,LinkOption.NOFOLLOW_LINKS);
                    if(Files.mismatch(current,path)!=-1)throw new IOException("Não foi possível preservar o estado.");
                }
                return recovered;
            }catch(IOException invalid){System.err.println("Estado recusado "+file.getFileName());}
        }
        if(found)throw new IOException("Estados do DS inválidos. Progresso preservado.");
        return false;
    }
    void save(DsCore core)throws IOException{
        if(core.frame<=0)return;
        write(core.capture(),core.frame);
    }
    void write(byte[] raw,long frame)throws IOException{
        var compressor=new Deflater(Deflater.BEST_SPEED);
        try(var out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temp,
                StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)))){
            out.writeUTF(format);
            out.writeLong(frame);out.writeInt(raw.length);out.write(digest(raw));
            try(var zip=new DeflaterOutputStream(out,compressor,65536)){zip.write(raw);}
        }finally{compressor.end();}
        try(var c=java.nio.channels.FileChannel.open(temp,StandardOpenOption.WRITE)){c.force(true);}
        if(!recovered && Files.isRegularFile(current,LinkOption.NOFOLLOW_LINKS))
            Files.move(current,backup,ATOMIC_MOVE,REPLACE_EXISTING);
        Files.move(temp,current,ATOMIC_MOVE,REPLACE_EXISTING);
        recovered=false;
    }
}
