package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Compact, read-only 4bpp menu sprites. Only validated local cartridges are read. */
final class DexIcons {
    private static final Executor IO=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Dex Games - miniaturas").factory());
    private static final Map<GameProfile,CompletableFuture<DexIcons>> CACHE=new EnumMap<>(GameProfile.class);
    private final byte[][] tiles;
    private final int[][] colors;
    private final int[] palettes;
    BattleArt art;
    DsMove[] moves;
    final BitSet wild=new BitSet();
    private String[] entries;
    String entry(int id){return entries==null?null:entries[id];}
    private DexIcons(int count){
        tiles=new byte[count+1][];
        palettes=new int[count+1];
        colors=new int[3][16];
    }
    static synchronized CompletableFuture<DexIcons> request(Path root,GameProfile game){
        return CACHE.computeIfAbsent(game,g->CompletableFuture.supplyAsync(()->{
            try{return read(root.resolve("roms"),g);}
            catch(IOException|RuntimeException e){
                System.err.println("Dex Games | miniaturas de "+g.title()+" indisponíveis: "+e.getMessage());
                return null;
            }
        },IO));
    }
    static int cover(GameProfile game){
        return switch(game){
            case EMERALD->384;case RUBY->383;case SAPPHIRE->382;
            case FIRERED->6;case LEAFGREEN->3;
            case BLACK,BLACK2->644;case WHITE,WHITE2->643;
            case HEARTGOLD->250;case SOULSILVER->249;case PLATINUM->487;
            default->throw new IllegalArgumentException("3DS usa o ícone do cartucho");
        };
    }
    static ByteBuffer block(FileChannel f,int pos,int count)throws IOException{
        if(pos<0 || count<1 || count>2_000_000 || pos+(long)count>f.size())throw new IOException("Bloco fora do cartucho");
        var b=ByteBuffer.allocate(count).order(ByteOrder.LITTLE_ENDIAN);
        f.position(pos);
        while(b.hasRemaining())if(f.read(b)<0)throw new IOException("Arquivo incompleto");
        return b.flip();
    }
    private void palette(int slot,ByteBuffer source,int offset){
        for(int i=1;i<16;i++){
            int v=source.getShort(offset+2*i)&32767;
            int rgb=((v&31)<<19)|((v&992)<<6)|((v&31744)>>7);
            colors[slot][i]=rgb|((rgb>>>5)&0x070707);
        }
    }
    static DexIcons read(Path dir,GameProfile g)throws IOException{
        var path=g.verify(dir);
        try(var f=FileChannel.open(path,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){
            var out=new DexIcons(g.ds()?(g.gen4()?493:649):386);
            if(g.ds()){
                out.ds(f,g);
                try{out.wild.or(DsHabitat.read(f,g));}
                catch(IOException ex){System.err.println(g.title()+" | "+ex.getMessage());}
                try{out.moves=DsMove.read(f,g);}
                catch(IOException ex){System.err.println(g.title()+" | "+ex.getMessage());}
            }else out.gba(f,g);
            for(int i=1;i<out.tiles.length;i++){
                if(out.tiles[i]==null||out.palettes[i]>=3)throw new IOException("Miniatura inválida "+i);
            }
            out.art=new BattleArt(f,path,g);
            return out;
        }
    }
    private void gba(FileChannel f,GameProfile g)throws IOException{
        int base=switch(g){
            case EMERALD->0x57bca8;case FIRERED->0x3e58c8;case LEAFGREEN->0x3e5704;
            case RUBY->0x3bbd3c;case SAPPHIRE->0x3bbd98;
            default->throw new IOException("Edição GBA desconhecida");
        };
        entries=GbaDex.read(f,g);
        var index=block(f,base,440*5+24);
        for(int i=0;i<3;i++)palette(i,block(f,index.getInt(440*5+8*i)-0x08000000,32),0);
        var dex=block(f,g.layout().national(),824);
        for(int internal=1;internal<=411;internal++){
            if(internal>251 && internal<277)continue;
            int id=dex.getShort(internal*2)&65535;
            if(id==0 || id>=tiles.length)throw new IOException("Índice de espécie inválido");
            palettes[id]=index.get(440*4+internal)&255;
            tiles[id]=block(f,index.getInt(internal*4)-0x08000000,1024).array();
        }
    }
    // Reverse LZ stream in the DS program section containing the icon palette indices.
    private static byte[] expand(ByteBuffer packed)throws IOException{
        int end=packed.limit(),p=end-(packed.get(end-5)&255),start=end-(packed.getInt(end-8)&0xffffff);
        int extra=packed.getInt(end-4);
        if(extra<1||extra>2_000_000||start<0||p>end-8||p<=start)throw new IOException("Cabeçalho BLZ inválido");
        byte[] b=Arrays.copyOf(packed.array(),end+extra);
        int dest=b.length;
        while(p>start){
            int flags=b[--p];
            for(int mask=128;mask>0 && p>start;mask>>=1){
                if((flags&mask)==0){b[--dest]=b[--p];continue;}
                if(p-start<2)throw new IOException("BLZ truncado");
                int pair=((b[--p]&255)<<8)|(b[--p]&255),offset=(pair&4095)+3,count=(pair>>12)+3;
                if(dest+offset>b.length+1 || dest-count<start)throw new IOException("Sequência BLZ inválida");
                while(count-->0){dest--;b[dest]=b[dest+offset];}
            }
        }
        if(dest!=start)throw new IOException("Tamanho BLZ incorreto");
        return b;
    }
    private void ds(FileChannel f,GameProfile g)throws IOException{
        boolean sequel=g==GameProfile.BLACK2||g==GameProfile.WHITE2;
        int archive=g.gen4()?(g==GameProfile.PLATINUM?415:149):sequel?354:249;
        int offset=switch(g){
            case PLATINUM->0xf0780;case HEARTGOLD,SOULSILVER->0xffc10;
            case BLACK->0x9a474;case WHITE->0x9a48c;case BLACK2->0x8c54c;case WHITE2->0x8c578;
            default->throw new IOException("Edição DS desconhecida");
        };
        var header=block(f,0,0x50);
        var program=block(f,header.getInt(0x20),header.getInt(0x2c));
        var indices=g==GameProfile.PLATINUM?program.array():expand(program);
        var entry=block(f,header.getInt(0x48)+8*archive,8);
        var n=block(f,entry.getInt(0),entry.getInt(4)-entry.getInt(0));
        if(n.getInt(0)!=0x4352414e)throw new IOException("Arquivo de ícones ausente");
        int names=16+n.getInt(20),data=names+n.getInt(names+4)+8;
        for(int i=0;i<3;i++)palette(i,n,data+n.getInt(28)+40+32*i);
        for(int id=1;id<tiles.length;id++){
            int pos=28+8*((sequel?8:7)+id*(g.gen4()?1:2)),at=data+n.getInt(pos);
            if(n.getInt(at)!=0x4e434752 || n.getInt(pos+4)-n.getInt(pos)!=1072)
                throw new IOException("Ícone de DS incompatível "+id);
            palettes[id]=indices[offset+id]&15;
            n.get(at+48,tiles[id]=new byte[1024]);
        }
    }
    // Returns -1 for a transparent pixel. Both frames stay packed until drawn.
    int pixel(int dex,int frame,int x,int y){
        int p=frame*512+((y>>>3)*4+(x>>>3))*32+(y&7)*4+((x&7)>>>1);
        int index=(tiles[dex][p]>>>((x&1)*4))&15;
        return index==0?-1:colors[palettes[dex]][index];
    }
}
