package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static io.github.extremestonegg.cobbleverse.DexIcons.block;

/** A page at a time, from the same verified cartridge as the menu icons. */
final class BattleArt {
    record Frame(int size,byte[] pixels,int[] normal,int[] shiny){
        int at(int x,int y,int phase,boolean rare){
            int count=pixels.length/(size*size);
            int color=pixels[((phase%count)*size+y)*size+x];
            return color==0?-1:(rare?shiny:normal)[color];
        }
    }
    private final Path path;
    private final GameProfile game;
    private final int archive;
    private final int stride;
    private final int first;
    private final int[] ids;
    private final Map<Integer,CompletableFuture<Frame>> cache=new LinkedHashMap<>(24,.75f,true);
    private final ExecutorService worker=Holder.LOADER;
    private static class Holder{
        static final ExecutorService LOADER=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Dex Games - sprites").factory());
    }
    BattleArt(FileChannel f,Path path,GameProfile game)throws IOException{
        this.game=game;this.path=path;
        if(game.ds()){
            ids=null;
            int file=switch(game){
                case BLACK,WHITE->246;case BLACK2,WHITE2->351;
                case PLATINUM->434;case HEARTGOLD,SOULSILVER->133;
                default->throw new IOException();
            };
            int fat=block(f,0x48,4).getInt();
            archive=block(f,fat+8*file,4).getInt();
            var header=block(f,archive,28);
            if(header.getInt()!=0x4352414e)throw new IOException("NARC");
            int names=archive+16+header.getInt(20);
            first=names+block(f,names+4,4).getInt()+8;
            stride=game.gen4()?6:20;
        }else{
            archive=first=stride=0;
            ids=new int[387];
            var table=block(f,game.layout().national(),824);
            for(int i=1;i<412;i++)if(i<=251||i>=277)ids[table.getShort(2*i)&65535]=i;
        }
    }
    synchronized CompletableFuture<Frame> request(int id,boolean back){
        int key=back?-id:id;
        var task=cache.get(key);
        if(task!=null)return task;
        if(cache.size()>=16){
            var old=cache.remove(cache.keySet().iterator().next());
            if(!old.isDone())old.cancel(false);
        }
        var job=CompletableFuture.supplyAsync(()->{
            try{return read(id,back);}
            catch(IOException|RuntimeException ex){
                System.err.println("Dex Games | sprite "+game+" "+id+" | "+ex.getMessage());return null;
            }
        },worker);
        cache.put(key,job);return job;
    }
    private ByteBuffer entry(FileChannel f,int i)throws IOException{
        var record=block(f,archive+28+8*i,8);
        int at=record.getInt(),end=record.getInt();
        if(game.gen4() && end==at && (i%6==1||i%6==3))return entry(f,i-1);
        if(at<0||end-at>65536)throw new IOException("Tamanho do sprite");
        return block(f,Math.addExact(first,at),end-at);
    }
    private byte[] gba(FileChannel f,int table,int id)throws IOException{
        int addr=block(f,table+id*8,4).getInt()-0x08000000;
        return unpack(block(f,addr,(int)Math.min(f.size()-addr,6144)));
    }
    private static byte[] unpack(ByteBuffer b)throws IOException{
        int header=b.getInt(),fmt=header&255,size=header>>>8;
        if((fmt!=16&&fmt!=17)||size<32||size>32768)throw new IOException("LZ inválido");
        byte[] out=new byte[size];
        int dest=0;
        while(dest<size){
            int flags=b.get()&255;
            for(int bit=128;bit!=0 && dest<size;bit>>=1){
                if((flags&bit)==0){out[dest++]=b.get();continue;}
                int h=b.get()&255,n=h>>4;
                if(fmt==16)n+=3;
                else if(n==0){int v=b.get()&255;n=((h&15)<<4)+(v>>4)+17;h=v;}
                else if(n==1){
                    int v=b.get()&255,w=b.get()&255;n=((h&15)<<12)+(v<<4)+(w>>4)+273;h=w;
                }else n++;
                int distance=((h&15)<<8)+(b.get()&255)+1;
                if(distance>dest || dest+n>size)throw new IOException("Imagem truncada");
                while(n-->0){out[dest]=out[dest-distance];dest++;}
            }
        }
        return out;
    }
    private static int[] palette(byte[] src){
        int[] p=new int[16];
        for(int i=1;i<16;i++){
            int value=(src[i*2]&255)|((src[i*2+1]&127)<<8);
            int c=((value&31)<<19)|((value&992)<<6)|((value&31744)>>7);
            p[i]=c|((c>>>5)&0x070707);
        }
        return p;
    }
    private static byte[] tiles(byte[] raw,int offset,int width,int count){
        byte[] pixels=new byte[count*width*width];
        for(int k=0;k<count;k++)for(int y=0;y<width;y++)for(int x=0;x<width;x++){
            int u=x/8,v=y/8;
            int tile=width==64?v*8+u:
                v<8?(u<8?v*8+u:64+v*4+u-8):
                    (u<8?96+(v-8)*8+u:128+(v-8)*4+u-8);
            int value=raw[offset+k*width*width/2+tile*32+(y&7)*4+(x&7)/2];
            pixels[(k*width+y)*width+x]=(byte)((value>>((x&1)*4))&15);
        }
        return pixels;
    }
    Frame read(int id,boolean back)throws IOException{
        if(id<1 || id>(game.gen4()?493:game.ds()?649:386) || back&&!game.ds())throw new IOException("Posição inválida");
        try(var f=FileChannel.open(path,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){
            if(f.size()!=game.size)throw new IOException("O arquivo mudou");
            if(!game.ds()){
                int normal=switch(game){
                    case EMERALD->0x303678;case FIRERED->0x2487f4;case LEAFGREEN->0x2487d0;
                    case RUBY->0x1ea5cc;case SAPPHIRE->0x1ea55c;
                    default->throw new IOException();
                };
                int front=game==GameProfile.EMERALD?0x30a18c:normal-0x2260;
                byte[] raw=gba(f,front,ids[id]);
                return new Frame(64,tiles(raw,0,64,Math.min(2,raw.length/2048)),
                        palette(gba(f,normal,ids[id])),palette(gba(f,normal+0xdc0,ids[id])));
            }
            int base=id*stride,slot=base+(game.gen4()?4:18);
            int[] normal=palette(colors(f,slot));
            int[] shiny=palette(colors(f,slot+1));
            if(game.gen4()){
                var data=entry(f,base+(back?1:3));
                return new Frame(80,gen4Pixels(data),normal,shiny);
            }
            var raw=unpack(entry(f,base+(back?9:0)));
            return new Frame(96,tiles(raw,48,96,1),normal,shiny);
        }
    }
    private byte[] colors(FileChannel f,int slot)throws IOException{
        byte[] bytes=new byte[32];entry(f,slot).get(40,bytes);return bytes;
    }
    // Generation IV uses a pair of 80 x 80 poses in one 160-wide linear 4bpp surface.
    private static byte[] gen4Pixels(ByteBuffer ncgr)throws IOException{
        if(ncgr.limit()!=6448 || ncgr.getInt(0)!=0x4e434752)throw new IOException("NCGR inválido");
        byte[] pixels=new byte[12800];
        int state=ncgr.getShort(48)&65535;
        for(int i=0;i<3200;i++){
            int four=ncgr.getShort(48+2*i)^state;
            state=state*1103515245+24691;
            int x=(i%40)*4,at=x/80*6400+i/40*80+x%80;
            for(int j=0;j<4;j++)pixels[at+j]=(byte)((four>>>(4*j))&15);
        }
        return pixels;
    }
}
