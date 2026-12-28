package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.*;

/** One unfinished transfer per player and cartridge. File access is confined to BagAccess.IO. */
final class BagLedger {
    enum Decision { UNCONFIRMED, ACCEPTED, REFUSED }
    static final class Transfer {
        final int id,expected,delta,reservedCount;
        final String item;
        final AtomicBoolean settled=new AtomicBoolean();
        volatile Decision decision=Decision.UNCONFIRMED;

        // reservedCount is the number of matching plain items in the player inventory
        // and cursor AFTER reserving a deposit, BEFORE delivering a withdrawal.
        Transfer(int id,int expected,int delta,int reservedCount,String item){
            this.id=id;this.expected=expected;this.delta=delta;
            this.reservedCount=reservedCount;this.item=item;
        }
        boolean deliver(){return decision==Decision.ACCEPTED?delta<0:decision==Decision.REFUSED&&delta>0;}
    }
    private static final int VERSION=0x42414731;
    // On a fast reopen, both handlers can receive the same object. Only one may
    // return the held stack, even if the original menu closes before its IO reply.
    private static final Map<Path,Transfer> OPEN=new HashMap<>();
    private final Path file;
    private final String profile;

    BagLedger(Path root,UUID player,GameProfile game){
        file=root.toAbsolutePath().normalize().resolve("saves").resolve(player.toString())
                .resolve("bag-transfers").resolve(game.name()+".pending");
        profile=player+"/"+game.name()+"/"+game.sha256;
    }
    private void checkDirectory()throws IOException{
        Path folder=file.getParent(),player=folder.getParent(),saves=player.getParent();
        for(Path dir:List.of(saves.getParent(),saves,player,folder)){
            if(!Files.exists(dir,NOFOLLOW_LINKS))Files.createDirectory(dir);
            if(!Files.isDirectory(dir,NOFOLLOW_LINKS))throw new IOException("Pasta de mochila inválida.");
        }
    }
    Transfer current()throws IOException{
        var active=OPEN.get(file);
        if(active!=null)return active;
        if(Files.notExists(file,NOFOLLOW_LINKS))return null;
        checkDirectory();
        if(!Files.isRegularFile(file,NOFOLLOW_LINKS)||Files.size(file)>1024)throw invalid();
        try(var in=new DataInputStream(Files.newInputStream(file,READ,NOFOLLOW_LINKS))){
            if(in.readInt()!=VERSION||!profile.equals(in.readUTF()))throw invalid();
            var t=new Transfer(in.readInt(),in.readInt(),in.readInt(),in.readInt(),in.readUTF());
            int d=in.readUnsignedByte();
            if(!BagWire.valid(t.id,t.expected,t.delta)||t.reservedCount<0||t.reservedCount>64*48
                    ||d>=Decision.values().length||in.read()!=-1)throw invalid();
            t.decision=Decision.values()[d];
            OPEN.put(file,t);
            return t;
        }
    }
    private static IOException invalid(){return new IOException("Registro de transferência inválido.");}

    void begin(Transfer t)throws IOException{
        if(current()!=null)throw new IOException("Transferência anterior ainda pendente.");
        store(t);
        OPEN.put(file,t);
    }
    void decide(Transfer t,Decision decision)throws IOException{
        t.decision=decision;
        if(decision!=Decision.UNCONFIRMED)store(t);
    }
    // If the engine stopped after saving but before sending its ACK, do not issue
    // the change again. Only the two counts adjacent to this transfer can settle it.
    void reconcile(Transfer t,int[] counts)throws IOException{
        if(t.decision!=Decision.UNCONFIRMED||counts==null||counts.length!=BagPort.LIMIT)return;
        if(counts[t.id]==t.expected+t.delta)decide(t,Decision.ACCEPTED);
        else if(counts[t.id]==t.expected)decide(t,Decision.REFUSED);
    }
    void clear(Transfer t)throws IOException{
        if(OPEN.get(file)!=t)return;
        Files.deleteIfExists(file);
        OPEN.remove(file);
    }
    private void store(Transfer t)throws IOException{
        checkDirectory();
        Path temp=Files.createTempFile(file.getParent(),"bag-",".tmp");
        try{
            try(var channel=FileChannel.open(temp,WRITE,NOFOLLOW_LINKS);
                var out=new DataOutputStream(new BufferedOutputStream(Channels.newOutputStream(channel)))){
                out.writeInt(VERSION);out.writeUTF(profile);
                out.writeInt(t.id);out.writeInt(t.expected);out.writeInt(t.delta);
                out.writeInt(t.reservedCount);out.writeUTF(t.item);
                out.writeByte(t.decision.ordinal());out.flush();channel.force(true);
            }
            Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(temp);}
    }
}
