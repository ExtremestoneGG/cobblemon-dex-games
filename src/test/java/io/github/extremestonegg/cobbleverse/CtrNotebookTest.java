package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.file.*;
import java.util.Arrays;

/** Synthetic reader tests. No ROM, game files or emulator needed. */
public final class CtrNotebookTest {
    private static void verify(boolean ok){if(!ok)throw new AssertionError();}
    private static byte[] catalog(int max)throws IOException{
        var out=new ByteArrayOutputStream();
        try(var data=new DataOutputStream(out)){
            data.writeInt(0x43545232);
            data.writeShort(Short.reverseBytes((short)max));
            for(int i=1;i<=max;i++){
                data.writeByte(3);data.writeBytes("Mon");
                data.writeBoolean(i==1);data.writeBoolean(i==2);
                data.writeByte(10);data.writeByte(10);data.write(new byte[11]);
            }
            data.writeByte(0);data.writeByte(0);
        }
        return out.toByteArray();
    }
    private static CtrNotebook parse(byte[] data,CtrGame game,Path folder)throws IOException{
        return new CtrNotebook(new DataInputStream(new ByteArrayInputStream(data)),game,folder,false);
    }
    private static void reject(byte[] data,Path folder)throws IOException{
        try{parse(data,CtrGame.OMEGA,folder);throw new AssertionError();}
        catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        var folder=Files.createTempDirectory("ctr-guide");
        var file=folder.resolve("observations.bin");
        try{
            Files.write(file,new byte[]{9});
            var data=catalog(721);
            var book=parse(data,CtrGame.OMEGA,folder);
            verify(book.entries.length==722 && book.entries[721].types().equals("AGUA"));
            verify(book.seen.cardinality()==3 && book.seen.get(1)&&book.seen.get(2)&&book.seen.get(3));
            verify(book.caught.cardinality()==1 && book.caught.get(2));
            verify(book.team.length==0 && book.boxes.length==0);
            for(var g:CtrGame.values()){
                verify(parse(catalog(g.species),g,folder).entries.length==g.species+1);
                verify(CtrGame.nativeFile(folder,g).toString().contains(g.titleId));
            }
            var moon=catalog(802);
            verify(parse(moon,CtrGame.MOON,folder).entries.length==803);
            reject(moon,folder);
            reject(Arrays.copyOf(data,data.length-1),folder);
            reject(Arrays.copyOf(data,data.length+1),folder);
            data[6+6]=99;reject(data,folder);
            System.out.println("3DS | Catálogo, edição, integridade e observações OK");
        }finally{Files.deleteIfExists(file);Files.deleteIfExists(folder);}
    }
}
