package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import static io.github.extremestonegg.cobbleverse.GameProfile.*;
import static io.github.extremestonegg.cobbleverse.RomLibrary.State.*;

/** Synthetic rejection cases. Optional local Ruby fixture exercises accepted imports without shipping a ROM. */
public final class RomLibraryTest {
    private static void check(boolean ok) {
        if(!ok)throw new AssertionError();
    }
    private static void reject(RomLibrary library,Path file,GameProfile profile,String reason)throws IOException{
        try{library.install(file,profile,p->{});}
        catch(IOException ex){
            if(!ex.getMessage().contains(reason))throw ex;
            return;
        }
        throw new AssertionError("Accepted "+reason);
    }
    public static void main(String[] args)throws IOException{
        var root=Files.createTempDirectory("cobblegames-library-");
        var library=new RomLibrary(root);
        var source=root.resolve("Arquivo teste.GBA");
        var target=library.roms.resolve(RUBY.fileName);
        try{
            for(var game:GameProfile.CARTRIDGES)check(library.inspect(game).state()==EMPTY);
            reject(library,root,RUBY,"local");
            try(var data=new RandomAccessFile(source.toFile(),"rw")){
                check(RomLibrary.fromDirectory(root).equals(java.util.List.of(source)));
                reject(library,source,RUBY,"incompleto");
                data.setLength(512);
                reject(library,source,RUBY,"jogos compatíveis");
                data.seek(0xac);
                data.writeBytes("AXVE");
                reject(library,source,RUBY,"tamanho");
                data.setLength(RUBY.size);
            }
            reject(library,source,BLACK,"linha");
            reject(library,source,RUBY,"perfil");
            check(!Files.exists(target) && Files.size(source)==RUBY.size);
            try(var paths=Files.list(library.roms)){check(paths.findAny().isEmpty());}
            if(args.length>0){
                var local=Path.of(args[0]);
                Files.writeString(target,"sentinela");
                reject(library,local,RUBY,"substituído");
                check(Files.readString(target).equals("sentinela"));
                Files.delete(target);
                int[] last={0};
                var entry=library.install(local,RUBY,p->{check(p>last[0]);last[0]=p;});
                check(last[0]==100 && entry.loaded() && entry.state()==MISSING);
                var stamp=Files.getLastModifiedTime(target);
                check(library.install(local,RUBY,p->{}).loaded());
                check(stamp.equals(Files.getLastModifiedTime(target)) && RUBY.verify(library.roms).equals(target));
            }
        }finally{
            Files.deleteIfExists(source);
            Files.deleteIfExists(target);
            Files.deleteIfExists(library.roms);
            Files.delete(root);
        }
        System.out.println("Biblioteca local OK");
    }
}
