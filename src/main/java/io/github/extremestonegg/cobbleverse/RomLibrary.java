package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Only allowlisted local files enter this library. Existing ROMs and saves are never replaced. */
final class RomLibrary {
    enum State { EMPTY,CHECKING,READY,MISSING,INVALID }
    record Entry(State state,String detail,int percent){
        boolean loaded(){return state==State.READY || state==State.MISSING;}
    }
    final Path root,roms;
    RomLibrary(Path root){
        this.root=root.toAbsolutePath().normalize();
        roms=this.root.resolve("roms");
    }
    private void checkDirectory()throws IOException{
        for(Path p=roms;p!=null;p=p.getParent()){
            if(Files.exists(p,NOFOLLOW_LINKS) && !Files.isDirectory(p,NOFOLLOW_LINKS))
                throw new IOException("Confira a pasta local de jogos. Links não são aceitos.");
        }
    }
    static GameProfile identify(Path file)throws IOException{
        if(!Files.isRegularFile(file,NOFOLLOW_LINKS))throw new IOException("Escolha um arquivo local .gba ou .nds.");
        String name=file.getFileName().toString().toLowerCase(Locale.ROOT);
        boolean ds=name.endsWith(".nds");
        if(!ds && !name.endsWith(".gba"))throw new IOException("Escolha .gba ou .nds sem compactar.");
        byte[] header;
        try(var input=Files.newInputStream(file,NOFOLLOW_LINKS)){header=input.readNBytes(512);}
        if(header.length!=512)throw new IOException("Arquivo incompleto.");
        String code=new String(header,ds?12:172,4,StandardCharsets.US_ASCII);
        for(var game:GameProfile.CARTRIDGES)if(ds==(game.ds()) && game.code.equals(code)){
            if(Files.size(file)!=game.size)throw new IOException(game.title()+" tem tamanho diferente da versão testada.");
            return game;
        }
        throw new IOException("O arquivo não corresponde a um dos jogos compatíveis.");
    }
    static List<Path> fromDirectory(Path folder)throws IOException{
        if(!Files.isDirectory(folder,NOFOLLOW_LINKS))throw new IOException("Escolha uma pasta local de jogos.");
        int max=GameProfile.CARTRIDGES.size();
        try(var files=Files.list(folder)){
            var result=files.filter(path->{
                String name=path.getFileName().toString().toLowerCase(Locale.ROOT);
                return (name.endsWith(".gba")||name.endsWith(".nds"))&&Files.isRegularFile(path,NOFOLLOW_LINKS);
            }).limit(max+1).sorted().toList();
            if(result.isEmpty())throw new IOException("Não encontrei arquivos .gba ou .nds na pasta.");
            if(result.size()>max)throw new IOException("Escolha até "+max+" jogos por vez.");
            return result;
        }
    }
    static CtrGame install3ds(Path root,Path file,CtrGame expected,boolean update)throws IOException{
        if(expected!=null){
            if(!Files.isRegularFile(file,NOFOLLOW_LINKS))throw new IOException("Escolha um arquivo local.");
            String name=file.getFileName().toString().toLowerCase(Locale.ROOT);
            if(update?!name.endsWith(".cia"):!(name.endsWith(".cci")||name.endsWith(".3ds")))
                throw new IOException(update?"Escolha um update .cia.":"Escolha um jogo .cci ou .3ds.");
            var actual=CtrGame.identify(file,update);
            if(expected!=actual)throw new IOException("Arquivo de "+actual.title+". Selecione a linha correspondente.");
        }
        return CtrGame.add(root,file);
    }
    Entry inspect(GameProfile game){
        Path path=roms.resolve(game.fileName);
        if(!Files.exists(path,NOFOLLOW_LINKS))return new Entry(State.EMPTY,"Escolha a versão indicada ou arraste o arquivo para a janela.",0);
        try{game.verify(roms);}
        catch(IOException e){return new Entry(State.INVALID,"Arquivo existente incompatível. Mova-o da pasta roms antes de importar.",0);}
        return engine(game);
    }
    private Entry engine(GameProfile game){
        if(game.ds() ? !(EngineBundle.DS.present() && EngineBundle.BLACK.present()) : !EngineBundle.GBA.present())
            return new Entry(State.MISSING,"Falta um componente. Instale o JAR completo do Dex Games para Windows x64.",100);
        if(!game.linked())return new Entry(State.READY,"Teste local no DexDS. Equipe e PC ainda indisponíveis.",100);
        return new Entry(State.READY,"ROM carregada e verificada. Disponível no "+(game.ds()?"DexDS.":"DexBoy."),100);
    }
    Entry install(Path from,GameProfile game,IntConsumer progress)throws IOException{
        GameProfile actual=identify(from);
        if(actual!=game)throw new IOException("Este arquivo é de "+actual.title()+". Escolha a linha correspondente.");
        checkDirectory();Files.createDirectories(roms);checkDirectory();
        Path target=roms.resolve(game.fileName);
        Path temp=Files.createTempDirectory(roms,".entrada-");
        Path part=temp.resolve(game.fileName);
        try{
            try(var src=Files.newInputStream(from,NOFOLLOW_LINKS);var copy=Files.newOutputStream(part,StandardOpenOption.CREATE_NEW)){
                byte[] buf=new byte[256*1024];
                long total=0;int last=0;
                for(int n;(n=src.read(buf))!=-1;){
                    total+=n;
                    if(total>game.size)throw new IOException("O arquivo mudou durante a leitura.");
                    copy.write(buf,0,n);
                    int p=(int)(total*84/game.size);
                    if(p>last){last=p;progress.accept(p);}
                }
            }
            try{game.verify(temp);}
            catch(IOException ex){throw new IOException("Esta versão de "+game.title()+" não corresponde ao perfil testado.");}
            progress.accept(95);
            if(Files.exists(target,NOFOLLOW_LINKS)){
                try{game.verify(roms);}
                catch(IOException ex){throw new IOException("Já existe outro arquivo. Nada foi substituído.");}
            }else Files.move(part,target);
            progress.accept(100);
            return engine(game);
        }finally{
            Files.deleteIfExists(part);
            Files.deleteIfExists(temp);
        }
    }
}
