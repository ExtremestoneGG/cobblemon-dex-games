package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Positive evidence only. Static encounters, gifts, trades and events are not wild slots. */
final class DsHabitat {

    record Guide(String use,String wild){}
    static CompletableFuture<Guide> guide(Path root,int species){
        var candidates=new EnumMap<GameProfile,CompletableFuture<BitSet>>(GameProfile.class);
        if(species>386 && species<=649)for(var g:GameProfile.DS){
            if(g.gen4()&&species>493)continue;
            var directory=root.resolve("roms");
            if(!Files.isRegularFile(directory.resolve(g.fileName),LinkOption.NOFOLLOW_LINKS))continue;
            candidates.put(g,DexIcons.request(root,g).thenApply(art->art==null?null:art.wild));
        }
        return CompletableFuture.allOf(candidates.values().toArray(CompletableFuture[]::new)).thenApply(v->{
            var use=new StringJoiner(", ");var wild=new StringJoiner(", ");
            for(var c:candidates.entrySet()){
                var entries=c.getValue().join();
                if(entries==null)continue;
                String name=c.getKey().title().toUpperCase(Locale.ROOT);
                use.add(name);
                if(entries.get(species))wild.add(name);
            }
            return new Guide(use.toString(),wild.toString());
        });
    }
    static BitSet read(FileChannel f,GameProfile g)throws IOException{
        int archive=switch(g){
            case HEARTGOLD->166;case SOULSILVER->265;case PLATINUM->330;
            case BLACK,WHITE->368;case BLACK2,WHITE2->474;
            default->throw new IOException("Edição DS desconhecida");
        };
        var entry=DexIcons.block(f,DexIcons.block(f,72,4).getInt(0)+8*archive,8);
        var b=DexIcons.block(f,entry.getInt(0),entry.getInt(4)-entry.getInt(0));
        if(b.limit()<36||b.getInt(0)!=0x4352414e)throw new IOException("Encontros indisponíveis");
        int names=16+b.getInt(20),count=b.getShort(24)&65535;
        if(names<28+8*count||names>b.limit()-8)throw new IOException("Índice de encontros inválido");
        int data=names+b.getInt(names+4)+8;
        if(data<names+16||data>=b.limit())throw new IOException("Encontros inválidos");
        var result=new BitSet(650);
        for(int n=0;n<count;n++){
            int pos=28+8*n,a=b.getInt(pos),end=b.getInt(pos+4),size=end-a;
            if(a<0||a>end||end>b.limit()-data)throw new IOException("Área de encontros inválida");
            int at=data+a;
            if(!g.gen4()&&(size==232||size==928)){
                // Seven rate bytes and padding, then three land and four water tables per season.
                for(int season=at;season<at+size;season+=232){
                    int p=season+8;
                    for(int k=0;k<7;k++)for(int j=0;j<(k<3?12:5);j++,p+=4){
                        if(b.get(season+k)!=0)result.set(b.getShort(p)&1023);
                    }
                }
            }else if(g==GameProfile.PLATINUM&&size==424&&b.getInt(at)!=0){
                for(int i=8;i<100;i+=8)result.set(b.getInt(at+i)&1023);
            }else if(g.gen4()&&size==196&&b.get(at)!=0){
                for(int i=20;i<92;i+=2)result.set(b.getShort(at+i)&1023);
            }
        }
        result.clear(0);return result;
    }
}
