package io.github.extremestonegg.cobbleverse;

import java.nio.file.*;
import java.io.*;
import java.util.*;
import static java.nio.file.StandardCopyOption.*;

/** Validated single-content updates only. No tickets, keys or system files are imported. */
enum CtrUpdate {
    X(CtrGame.X,4,31744960,"70e7c00409ebecee3120f08ee5f62109bf6e14d78dbca19a3e6b6c1a0c9a5848"),
    Y(CtrGame.Y,4,31744960,"e8d8ac8e07afb37076cd8e1b1759d8ec076ab769226325f760a235689812c1c0"),
    OMEGA(CtrGame.OMEGA,4,35054528,"ac965c84a45fd40dee15f32087e4f2e3e22f648679dcc132451d1c2fc754ed7b",
            "3c02cf53ce2fa1afca58451682b2da85b98ee94d3405089f772cbb6377a08a79"),
    ALPHA(CtrGame.ALPHA,4,35054528,"77c541cb76c68992db5bc12f8201089ff3bb1c19d8a2f04806c05f6eb6e87b81"),
    SUN(CtrGame.SUN,1,38364096,"76a4831a7fab7127f25be699295851779b66bfa85404bb010aa5fc0ace5f87b9"),
    MOON(CtrGame.MOON,2,38364096,"4e7dbd328f587828508df2c8ebc638764cd96bd1e6e95214af1b8d599f2de047"),
    ULTRA_SUN(CtrGame.ULTRA_SUN,1,70144960,"d5f78b1c141471ab22a35540116ca7519464f820c1060b8453e8468ec530602b"),
    ULTRA_MOON(CtrGame.ULTRA_MOON,1,70144960,"80d729c6d489e524eb988811c2c83919bad9c9f32701dd576355e79b5cc0a9f7");
    final CtrGame game;
    final String title;
    final String[] hash;
    final int index,bytes;
    CtrUpdate(CtrGame game,int index,int bytes,String... hash){
        this.game=game;this.title=game.titleId;this.index=index;this.bytes=bytes;this.hash=hash;
    }
    private Path source(Path root){return root.resolve("3ds/updates").resolve(game.name()+".cia");}
    static boolean present(Path root,CtrGame game){
        for(var u:values())if(u.game==game)return Files.isRegularFile(u.source(root),LinkOption.NOFOLLOW_LINKS);
        return false;
    }
    static CtrGame add(Path root,Path file)throws IOException{
        var game=CtrGame.identify(file,true);
        for(var u:values())if(u.game==game&&Files.size(file)==u.bytes){
            Path out=u.source(root);
            var tmp=Files.createTempFile(Files.createDirectories(out.getParent()),"patch-",".tmp");
            try{
                Files.copy(file,tmp,REPLACE_EXISTING);
                CtrGame.verify(tmp,u.hash);
                Files.move(tmp,out,ATOMIC_MOVE,REPLACE_EXISTING);
            }finally{Files.deleteIfExists(tmp);}
            return u.game;
        }
        throw new IOException("Atualização não reconhecida. Use apenas o update .cia compatível com o cartucho.");
    }
    static void install(Path root,Path profile,CtrGame game)throws IOException{
        for(var u:values())if(u.game==game&&present(root,game))u.prepare(root,profile);
    }
    private void prepare(Path root,Path profile)throws IOException{
        Path cia=source(root);
        CtrGame.verify(cia,hash);
        var zeros="0".repeat(32);
        Path folder=profile.resolve("Azahar/sdmc/Nintendo 3DS").resolve(zeros).resolve(zeros)
                .resolve("title/0004000e").resolve(title).resolve("content");
        Path app=folder.resolve(String.format(Locale.ROOT,"%08x.app",index)),meta=folder.resolve("00000000.tmd");
        for(Path p=folder;p!=null&&!p.equals(profile);p=p.getParent())
            if(Files.isSymbolicLink(p))throw new IOException("Pasta de atualização inválida");
        // Approved files have a 0xb34-byte TMD and a single unencrypted NCCH.
        try(var in=new RandomAccessFile(cia.toFile(),"r")){
            in.seek(24);
            int size=Integer.reverseBytes(in.readInt());
            if(size<=0 || size+0x3900+0x3ac0!=bytes)throw new IOException("Comprimento do update incorreto.");
            in.seek(0x2dc0+0x18c);
            long expected=0x0004000e00000000L|Long.parseLong(title,16);
            if(in.readLong()!=expected)throw new IOException("Update de outro cartucho");
            in.seek(0x3900+0x100);
            if(in.readInt()!=0x4e434348||Integer.reverseBytes(in.readInt())*512!=size||
                    Long.reverseBytes(in.readLong())!=expected)throw new IOException("Conteúdo incompatível");
            in.seek(0x3900+0x18f);
            if((in.readByte()&4)==0)throw new IOException("Use um update sem criptografia.");
            Files.createDirectories(folder);
            stage(in,app,0x3900,size);
            stage(in,meta,0x2dc0,0xb34);
            System.out.println(game.title+" | update "+title+" conteúdo "+index+" verificado");
        }
    }
    private static void stage(RandomAccessFile in,Path out,int offset,int length)throws IOException{
        in.seek(offset);
        var block=new byte[65536];
        boolean exists=Files.exists(out,LinkOption.NOFOLLOW_LINKS);
        if(exists&&(!Files.isRegularFile(out,LinkOption.NOFOLLOW_LINKS)||Files.size(out)!=length))
            throw new IOException("Já há outra versão instalada. Preservamos os dados.");
        Path tmp=exists?null:Files.createTempFile(out.getParent(),"upd-",".tmp");
        try{
            try(var file=exists?Files.newInputStream(out,LinkOption.NOFOLLOW_LINKS):null;
                var stream=exists?null:Files.newOutputStream(tmp)){
                var local=new byte[block.length];
                for(int left=length;left>0;){
                    int n=Math.min(left,block.length);
                    in.readFully(block,0,n);
                    if(!exists)stream.write(block,0,n);
                    else if(file.readNBytes(local,0,n)!=n||!Arrays.equals(local,0,n,block,0,n))
                        throw new IOException("Atualização existente diferente. Preservamos os dados.");
                    left-=n;
                }
            }
            if(!exists)Files.move(tmp,out);
        }finally{if(tmp!=null)Files.deleteIfExists(tmp);}
    }
}
