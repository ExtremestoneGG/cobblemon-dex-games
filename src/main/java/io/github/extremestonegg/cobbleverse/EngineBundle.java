package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Engine files are private to this installation. No network, no world-controlled paths. */
enum EngineBundle {
    GBA("mgba_libretro.dll", CorePins.GBA_HASH, CorePins.GBA_SIZE),
    DS("desmume_libretro.dll", CorePins.DS_HASH, CorePins.DS_SIZE),
    CTR("azahar_dex25.dll", CorePins.CTR_HASH, CorePins.CTR_SIZE),
    BLACK("CobbleGames.Black.exe", null, 0);

    private static final String PREFIX="/native/dexgames/win-x64/";
    private final String file, fixed;
    private final int length;
    EngineBundle(String file,String fixed,int length){
        this.file=file; this.fixed=fixed; this.length=length;
    }
    boolean present(){
        return EngineBundle.class.getResource(PREFIX+file)!=null;
    }
    Path bundledLocation(Path root){
        return root.toAbsolutePath().normalize().resolve("engines").resolve(fixed).resolve(file);
    }
    private String hash() throws IOException {
        if(fixed!=null)return fixed;
        try(var input=EngineBundle.class.getResourceAsStream(PREFIX+file+".sha256")){
            if(input==null)throw new IOException("Falta a assinatura local do adaptador de Black.");
            var hex=new String(input.readNBytes(70),StandardCharsets.US_ASCII).strip().toLowerCase(Locale.ROOT);
            if(!hex.matches("[a-f0-9]{64}"))throw new IOException("Identificação inválida do adaptador.");
            return hex;
        }
    }
    private static void directory(Path path)throws IOException{
        if(!Files.exists(path,NOFOLLOW_LINKS)){
            try{Files.createDirectory(path);}catch(FileAlreadyExistsException concurrent){/* recheck below */}
        }
        if(!Files.isDirectory(path,NOFOLLOW_LINKS))throw new IOException("Pasta de motores inválida.");
    }
    synchronized Path prepare(Path root)throws IOException{
        if(!"amd64".equalsIgnoreCase(System.getProperty("os.arch")) && !"x86_64".equalsIgnoreCase(System.getProperty("os.arch"))
                || !System.getProperty("os.name","").startsWith("Windows"))
            throw new IOException("Esta edição do Dex Games requer Windows x64.");
        Path base=root.toAbsolutePath().normalize();
        Files.createDirectories(base);
        directory(base);
        String sha=hash();
        Path engines=base.resolve("engines");
        directory(engines);
        Path folder=engines.resolve(sha);
        directory(folder);
        Path target=folder.resolve(file);
        if(Files.exists(target,NOFOLLOW_LINKS)){
            try{Gen3Runtime.verify(target,sha);return target;}
            catch(IOException damaged){
                if(!Files.isRegularFile(target,NOFOLLOW_LINKS))throw damaged;
            }
        }
        try(var in=EngineBundle.class.getResourceAsStream(PREFIX+file)){
            if(in==null)throw new IOException("Use o JAR completo do Dex Games. Falta "+file);
            Path pending=Files.createTempFile(folder,"engine-",".tmp");
            try{
                long size=Files.copy(in,pending,StandardCopyOption.REPLACE_EXISTING);
                if(length!=0 && size!=length)throw new IOException("Motor incompleto no JAR.");
                Gen3Runtime.verify(pending,sha);
                Files.move(pending,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            }finally{Files.deleteIfExists(pending);}
        }
        Gen3Runtime.verify(target,sha);
        return target;
    }
}
