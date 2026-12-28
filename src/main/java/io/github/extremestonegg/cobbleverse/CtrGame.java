package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.security.*;

/** Preview profiles. Installed files and per-player user directories stay local. */
enum CtrGame {
    X("X","00055d00","1.5",721,0x65600,1807302656L,"20c17f0e1e92f14c03adbcd57a2e8fe98161c96f9ec462c7c99674cece67d549"),
    Y("Y","00055e00","1.5",721,0x65600,1807302656L,"35383ea7cfa692eb25b6e21b83e1062f517ad93f62d2ddb661a0683045756693"),
    OMEGA("Omega Ruby","0011c400","1.4",721,0x76000,1898569728L,"ee643008a831c4198074b7ffe374ab4234eefdc8a4bbf5824e2f09997747920c"),
    ALPHA("Alpha Sapphire","0011c500","1.4",721,0x76000,1898688512L,"7b0d5c00be9d01ae7f8a81072f1b7d2719e497ad410a3b3dce29a3183e95976b"),
    SUN("Sun","00164800","1.2",802,0x6be00,3220029440L,"c4801824aa34756da57491483e7e479f66aefa70b397b57991e1d3b9e6417673"),
    MOON("Moon","00175e00","1.2",802,0x6be00,3204268032L,"24638ccc3124c3512d3453da9064fdace46064cca31b1e789c3b7d634543c9bf"),
    ULTRA_SUN("Ultra Sun","001b5000","1.2",807,0x6cc00,3693481984L,"1979e74c9b5067e90577ac32b2a45124224cf52986db0c8aa67e06b1e728946f"),
    ULTRA_MOON("Ultra Moon","001b5100","1.2",807,0x6cc00,3708268544L,"054fa5ce79dfe5f6498cab48cdc4c427752bee1c73f21a34f4e92c38de94163d");
    final String title,titleId,updateVersion,sha;
    final long bytes;
    final int species,saveSize;
    CtrGame(String title,String titleId,String version,int species,int saveSize,long bytes,String sha){
        this.title=title;this.titleId=titleId;updateVersion=version;this.species=species;
        this.saveSize=saveSize;this.bytes=bytes;this.sha=sha;
    }
    // Several cartridges and updates share the same file size. Match the title first.
    static CtrGame identify(Path path,boolean update)throws IOException{
        try(var in=new RandomAccessFile(path.toFile(),"r")){
            long id;
            if(update){
                in.seek(0x2dc0+0x18c);
                id=in.readLong();
            }else{
                in.seek(0x100);
                if(in.readInt()!=0x4e435344)throw new IOException("Cartucho inválido");
                in.seek(0x120);
                long base=Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()))*512;
                in.seek(base+0x118);
                id=Long.reverseBytes(in.readLong());
                in.seek(base+0x18f);
                if((in.readUnsignedByte()&4)==0)throw new IOException("Use um cartucho sem criptografia.");
            }
            long prefix=update?0x0004000e00000000L:0x0004000000000000L;
            for(var g:values())if(id==(prefix|Long.parseLong(g.titleId,16)))return g;
        }
        throw new IOException("Esta edição ainda não está no catálogo.");
    }
    static Path nativeFile(Path folder,CtrGame game){
        String zero="0".repeat(32);
        return folder.resolve("Azahar/sdmc/Nintendo 3DS").resolve(zero).resolve(zero)
                .resolve("title/00040000").resolve(game.titleId).resolve("data/00000001/main");
    }
    Path rom(Path root)throws IOException{
        var ref=root.resolve("3ds").resolve(name()+".path");
        if(!Files.isRegularFile(ref,LinkOption.NOFOLLOW_LINKS)||Files.size(ref)>4096)throw new IOException("Cartucho 3DS ausente");
        var path=Path.of(Files.readString(ref).trim());
        String ext=path.toString().toLowerCase(Locale.ROOT);
        if(!path.isAbsolute()||!(ext.endsWith(".cci")||ext.endsWith(".3ds"))||
                !Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)!=bytes)throw new IOException("Cartucho incompatível");
        return path;
    }
    static Path linkLibrary(Path root){
        if(EngineBundle.CTR.present())return EngineBundle.CTR.bundledLocation(root);
        var vk=root.resolve("3ds/azahar_dex25.dll");
        if(Files.isRegularFile(vk,LinkOption.NOFOLLOW_LINKS))return vk;
        var active=root.resolve("3ds/azahar_dex24.dll");
        return Files.isRegularFile(active,LinkOption.NOFOLLOW_LINKS)?active:root.resolve("3ds/azahar_dex.dll");
    }
    boolean hasLink(Path root){
        return CtrUpdate.present(root,this) && (EngineBundle.CTR.present()||Files.isRegularFile(linkLibrary(root),LinkOption.NOFOLLOW_LINKS));
    }
    boolean installed(Path root){
        try{rom(root);return EngineBundle.CTR.present()||Files.isRegularFile(root.resolve("3ds/azahar_dex25.dll"),LinkOption.NOFOLLOW_LINKS)||
                hasLink(root)||Files.isRegularFile(root.resolve("3ds/azahar_libretro.dll"),LinkOption.NOFOLLOW_LINKS);}
        catch(IOException|InvalidPathException e){return false;}
    }
    // Azahar appends long SDMC names. Keep a private, short directory per installation and owner.
    Path folder(Path root,UUID owner)throws IOException{
        Path pointer=root.resolve("3ds/profiles.path");
        Path base;
        if(Files.isRegularFile(pointer,LinkOption.NOFOLLOW_LINKS) && Files.size(pointer)<4096)
            base=Path.of(Files.readString(pointer).strip());
        else{
            var appData=System.getenv("LOCALAPPDATA");
            if(appData==null)throw new IOException("Pasta local indisponível");
            String key=UUID.nameUUIDFromBytes(root.toAbsolutePath().normalize().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
            base=Path.of(appData,"DexGames",key.substring(0,12));
        }
        Path location=base.resolve(owner.toString().replace("-","")).resolve(name());
        if(!location.isAbsolute()||location.toString().length()>96)throw new IOException("Escolha uma pasta curta para os dados do 3DS");
        return location;
    }
    boolean linked(Path root){
        try{rom(root);return true;}catch(IOException|InvalidPathException e){return false;}
    }
    static List<Path> fromDirectory(Path folder)throws IOException{
        var paths=new ArrayList<Path>();
        if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS))throw new IOException("Escolha uma pasta local.");
        for(var dir:List.of(folder,folder.resolve("updates"),folder.resolve("update"))){
            if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS))continue;
            try(var files=Files.list(dir)){
                for(var path:files.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)).toList()){
                    String name=path.getFileName().toString().toLowerCase(Locale.ROOT);
                    if((dir.equals(folder)&&(name.endsWith(".cci")||name.endsWith(".3ds")))||name.endsWith(".cia"))paths.add(path);
                }
            }
        }
        if(paths.isEmpty()||paths.size()>16)throw new IOException("Escolha uma pasta com até 8 jogos e 8 updates.");
        var titles=new HashSet<String>();
        for(var f:paths){
            boolean update=f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".cia");
            var g=identify(f,update);
            if(!titles.add(g.name()+update))throw new IOException("Mais de um arquivo para "+g.title+". Selecione os arquivos à mão.");
        }
        paths.sort(Comparator.comparing(p->p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".cia")));
        return paths;
    }
    static CtrGame add(Path root,Path file)throws IOException{
        file=file.toAbsolutePath().normalize();
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))throw new IOException("Selecione um arquivo local.");
        String suffix=file.getFileName().toString().toLowerCase(Locale.ROOT);
        if(suffix.endsWith(".cia"))return CtrUpdate.add(root,file);
        if(!suffix.endsWith(".cci")&&!suffix.endsWith(".3ds"))throw new IOException("Use .cci ou .3ds para o jogo e .cia para o update.");
        var g=identify(file,false);
        if(g.bytes==Files.size(file)){
            long stamp=Files.getLastModifiedTime(file).toMillis();
            verify(file,g.sha);
            if(Files.getLastModifiedTime(file).toMillis()!=stamp)throw new IOException("O arquivo mudou durante a leitura.");
            var dir=Files.createDirectories(root.resolve("3ds"));
            var tmp=Files.createTempFile(dir,"cci-",".tmp");
            try {
                Files.writeString(tmp,file.toString());
                Files.move(tmp,dir.resolve(g.name()+".path"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            }finally{Files.deleteIfExists(tmp);}
            Files.writeString(dir.resolve(g.name()+".verified"),g.sha+"\n"+file+"\n"+stamp,StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
            return g;
        }
        throw new IOException("Tamanho incompatível com a edição de "+g.title+".");
    }
    static String verify(Path file,String... hash)throws IOException{
        try(var in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){
            var digest=MessageDigest.getInstance("SHA-256");
            byte[] buffer=new byte[1024*1024];
            for(int n;(n=in.read(buffer))>=0;)digest.update(buffer,0,n);
            var actual=HexFormat.of().formatHex(digest.digest());
            if(!Arrays.asList(hash).contains(actual))throw new IOException("Arquivo 3DS alterado");
            return actual;
        }catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    Path checked(Path root)throws IOException{
        var file=rom(root);
        // Import records a successful streaming check. Revalidate changed files before booting.
        var proof=root.resolve("3ds").resolve(name()+".verified");
        String current=sha+"\n"+file+"\n"+Files.getLastModifiedTime(file).toMillis();
        if(!Files.isRegularFile(proof,LinkOption.NOFOLLOW_LINKS)||Files.size(proof)>8192||!current.equals(Files.readString(proof))){
            verify(file,sha);
            Files.writeString(proof,current,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
        }
        return file;
    }
}
