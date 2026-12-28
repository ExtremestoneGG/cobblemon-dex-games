package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.file.Path;
import java.util.Arrays;

/** Between-frame GBA bag operations. Strictly limited to the Items and Balls pockets. */
final class GbaBag implements BagPort,AutoCloseable {
    private static final int CANDY=68;
    // Ordinary balls except Safari, medicine from Potion to Lava Cookie, and Rare Candy.
    private static final int[] IDS={1,2,3,4,6,7,8,9,10,11,12,13,14,15,16,17,18,19,
            20,21,22,23,24,25,26,27,28,29,30,31,32,33,34,35,36,37,38,CANDY};
    private final GameRuntime core;
    private final GameProfile game;
    private Process process;
    private DataInputStream input;
    private DataOutputStream output;

    GbaBag(GameRuntime core,GameProfile game){this.core=core;this.game=game;}

    interface Reader {byte[] read(int at,int length)throws IOException;}
    record Snapshot(EmeraldLive.View roster,int itemsAt,int ballsAt,byte[] metadata,byte[] items,byte[] balls){
        boolean same(Snapshot other){
            return other!=null && itemsAt==other.itemsAt && ballsAt==other.ballsAt && roster.same(other.roster) &&
                    Arrays.equals(metadata,other.metadata) && Arrays.equals(items,other.items) && Arrays.equals(balls,other.balls);
        }
        int address(boolean ball){return ball?ballsAt:itemsAt;}
        byte[] pocket(boolean ball){return ball?balls:items;}
        Snapshot changed(boolean ball,byte[] data){
            return new Snapshot(roster,itemsAt,ballsAt,metadata,ball?items:data,ball?data:balls);
        }
    }
    static Snapshot capture(GameProfile game,EmeraldLive.View view,Reader ram)throws IOException{
        // roster() already checked overworld, controls, party size and the movable save pointers.
        if(view==null)return null;
        int storage=view.address()-0x02000004;
        int shift=storage-switch(game){
            case RUBY,SAPPHIRE -> 0x300a0;
            case EMERALD -> 0x29808;
            case FIRERED,LEAFGREEN -> 0x29330;
            default -> throw new IOException("Perfil de mochila GBA incorreto.");
        };
        if(shift<0||shift>0x7c||(shift&3)!=0||game.english()&&shift!=0)return null;
        int base=switch(game){
            case RUBY,SAPPHIRE -> 0x25734;
            case EMERALD -> 0x25a00+shift;
            default -> 0x25544+shift;
        };
        int items=base+(game.kanto()?0x310:0x560);
        int balls=base+(game.kanto()?0x430:game.english()?0x600:0x650);
        byte[] metadata=game.english()?new byte[0]:ram.read((game.kanto()?0x245a0:0x24a54)+shift,0xf80);
        return new Snapshot(view,items,balls,metadata,ram.read(items,4*(game.kanto()?42:game.english()?20:30)),
                ram.read(balls,4*(game.kanto()?13:16)));
    }
    private Snapshot snapshot()throws IOException{
        if(core instanceof MgbaRuntime mgba)return mgba.bagSnapshot(game);
        if(core instanceof Gen3Runtime legacy&&game==GameProfile.EMERALD)
            return capture(game,legacy.roster(),(at,n)->legacy.linkPort().readRam(0x02000000+at,n));
        return null;
    }
    // The older engine restores a complete frame atomically instead of exposing writable RAM.
    private boolean legacyChange(Gen3Runtime legacy,Snapshot before,boolean balls,byte[] data)throws IOException{
        var frame=legacy.protectRoster();
        var observed=capture(game,EmeraldLive.checkpoint(frame),(at,n)->Arrays.copyOfRange(frame,0xfc+at,0xfc+at+n));
        if(!before.same(observed)||data.length!=before.pocket(balls).length)return false;
        byte[] copy=frame.clone();
        System.arraycopy(data,0,copy,0xfc+before.address(balls),data.length);
        try{
            legacy.restoreRoster(copy);
            if(!before.changed(balls,data).same(snapshot()))throw new IOException("O Emerald não confirmou a mochila.");
            legacy.checkpoint();
            return true;
        }catch(IOException|RuntimeException error){
            try{legacy.restoreRoster(frame);}catch(IOException recovery){error.addSuppressed(recovery);}
            throw error;
        }
    }

    // Lazily reuse the bundled, pinned PKHeX helper. Its stdin receives no paths or complete saves.
    private void open(Snapshot view)throws IOException{
        if(process!=null&&process.isAlive())return;
        close();
        Path root=core instanceof MgbaRuntime m?m.bagRoot():((Gen3Runtime)core).bagRoot();
        var exe=EngineBundle.BLACK.prepare(root);
        var builder=new ProcessBuilder(exe.toString(),"gba-bag",game.name()).directory(exe.getParent().toFile());
        builder.environment().put("DOTNET_BUNDLE_EXTRACT_BASE_DIR",exe.getParent().resolve("runtime").toString());
        process=builder.redirectError(ProcessBuilder.Redirect.DISCARD).start();
        input=new DataInputStream(new BufferedInputStream(process.getInputStream()));
        output=new DataOutputStream(new BufferedOutputStream(process.getOutputStream()));
        if(input.readInt()!=0x42414733 || Integer.reverseBytes(input.readInt())!=view.items.length ||
                Integer.reverseBytes(input.readInt())!=view.balls.length ||
                Integer.reverseBytes(input.readInt())!=IDS.length)throw new IOException("Mochila incompatível com esta edição.");
        for(int id:IDS)if(input.readUnsignedByte()!=id)throw new IOException("Catálogo GBA incompatível.");
    }
    private record Result(int[] counts,byte[] data){}
    private Result request(Snapshot view,int id,int expected,int delta)throws IOException{
        try{
            open(view);
            output.writeByte(id);
            output.writeInt(Integer.reverseBytes(expected));
            output.writeInt(Integer.reverseBytes(delta));
            output.write(view.metadata);output.write(view.items);output.write(view.balls);
            output.flush();
            if(input.readUnsignedByte()!=1)return null;
            int[] counts=new int[LIMIT];
            Arrays.fill(counts,-1);
            for(int supported:IDS)counts[supported]=Short.toUnsignedInt(Short.reverseBytes(input.readShort()));
            var data=new byte[id==0?0:view.pocket(id<13).length];
            input.readFully(data);
            return new Result(counts,data);
        }catch(IOException error){close();throw error;}
    }
    @Override public int[] counts()throws IOException{
        var before=snapshot();
        if(before==null)return null;
        var result=request(before,0,0,0);
        return result==null?null:result.counts;
    }
    @Override public boolean change(int id,int expected,int delta)throws IOException{
        if(Arrays.binarySearch(IDS,id)<0 || expected<0 || expected>999 || delta==0 ||
                delta>64 || delta< -64 || expected+delta<0 || expected+delta>999)return false;
        var before=snapshot();
        if(before==null)return false;
        var result=request(before,id,expected,delta);
        if(result==null || result.counts[id]!=expected+delta)return false;
        boolean balls=id<13;
        if(Arrays.equals(before.pocket(balls),result.data))return false;
        // Verify the serialized pocket independently before modifying the running game.
        var check=request(before.changed(balls,result.data),0,0,0);
        if(check==null || !Arrays.equals(check.counts,result.counts))return false;
        return core instanceof MgbaRuntime mgba ? mgba.applyBag(before,balls,result.data)
                :legacyChange((Gen3Runtime)core,before,balls,result.data);
    }
    @Override public void close(){
        if(process==null)return;
        try{output.close();}catch(IOException ignored){}
        try{input.close();}catch(IOException ignored){}
        process.destroy();process=null;
    }
}
