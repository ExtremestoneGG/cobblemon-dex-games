package io.github.extremestonegg.cobbleverse;

import java.nio.file.*;

/** Optional local check. Only cartridges present in the directory are read. */
public final class DexIconsTest {
    public static void main(String[] args)throws Exception{
        Path dir=Path.of(args[0]);
        int total=0;
        for(var game:GameProfile.CARTRIDGES){
            if(!Files.isRegularFile(dir.resolve(game.fileName)))continue;
            var icons=DexIcons.read(dir,game);
            if(game.ds()){
                if(icons.moves==null)throw new AssertionError(game+" move data");
                var tackle=icons.moves[33];var poison=icons.moves[40];
                if(tackle.category()!=0||tackle.power()!=(game.gen4()?35:50)||tackle.accuracy()!=(game.gen4()?95:100)
                        ||poison.type()!=3||poison.power()!=15||poison.chance()!=30||!poison.note().contains("30%")
                        ||icons.moves[52].type()!=9||icons.moves[52].category()!=1||icons.moves[45].category()!=2)
                    throw new AssertionError(game+" move effects");
                try(var f=java.nio.channels.FileChannel.open(dir.resolve(game.fileName))){
                    var found=DsHabitat.read(f,game);
                    if(found.cardinality()<100||found.length()>(game.gen4()?494:650)
                            ||!game.gen4()&&(found.get(627)==found.get(629)||!found.get(504))
                            ||game==GameProfile.HEARTGOLD && !found.get(58)
                            ||game==GameProfile.SOULSILVER && !found.get(37))
                        throw new AssertionError(game+" encounters");
                    System.out.println(game+" | moves "+(icons.moves.length-1)+" | wild "+found.cardinality());
                }
            }
            int n=game.gen4()?493:game.ds()?649:386,max=0;
            if(DexIcons.cover(game)<1 || DexIcons.cover(game)>n)throw new AssertionError(game);
            for(int i=1;i<=n;i++){
                for(int frame=0;frame<=1;frame++){
                    int visible=0;
                    for(int y=0;y<32;y++)for(int x=0;x<32;x++)if(icons.pixel(i,frame,x,y)>=0)visible++;
                    if(visible<16 || visible==1024)throw new AssertionError(game+" sprite "+i+" frame "+frame);
                }
                for(int side=0;side<(game.ds()?2:1);side++){
                    var art=icons.art.read(i,side==1);
                    int size=art.size(),visible=0;
                    for(int y=0;y<size;y++)for(int x=0;x<size;x++){
                        boolean normal=art.at(x,y,0,false)>=0;
                        if(normal!=(art.at(x,y,0,true)>=0))throw new AssertionError(game+" palette "+i);
                        if(normal)visible++;
                    }
                    if(visible<50 || visible>size*size*0.9)throw new AssertionError(game+" battle "+i+" side "+side);
                }
                if(!game.ds()){
                    String text=icons.entry(i);
                    int rows=1,col=0;
                    for(String word:text.split(" ")){
                        if(col+1+word.length()>36){rows++;col=0;}
                        col+=word.length()+(col==0?0:1);
                        if(col>36)throw new AssertionError(game+" line "+i);
                    }
                    if(rows>8||text.length()<40)throw new AssertionError(game+" text "+i+" rows "+rows);
                    max=Math.max(max,rows);
                }
            }
            total+=n;
            System.out.println(game+" OK | "+n+" entries, two frames, max text lines "+max);
        }
        if(total==0)throw new AssertionError("No local profiles found");
    }
}
