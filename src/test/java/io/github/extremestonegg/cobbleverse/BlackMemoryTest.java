package io.github.extremestonegg.cobbleverse;

import com.sun.jna.Memory;

/** Synthetic Gen IV memory. Covers both observed Platinum layouts, without any game assets. */
public final class BlackMemoryTest {
    public static void main(String[] args)throws Exception{
        try(var ram=new Memory(4<<20)){
            var memory=new BlackMemory(ram,GameProfile.PLATINUM);
            for(int delta:new int[]{0,16,0}){
                ram.clear();
                int owner=0x27e18c+delta;
                int mode=0x29f8f8+delta;
                int pc=0x28b054+delta;
                ram.setInt(mode,0x02000000+owner-0x7c);
                ram.setInt(mode-8,1);
                ram.setByte(owner+28,(byte)12);
                ram.setByte(owner+25,(byte)2);
                ram.setInt(owner+48,6);ram.setInt(owner+52,1);
                ram.setShort(owner,(short)22);
                if(memory.sample()!=null)throw new AssertionError("Missing Pokédex signature");
                ram.setInt(owner+0x12c0,0xbeefcafe);
                ram.setInt(mode+4,1);
                if(memory.sample()!=null)throw new AssertionError("Busy");
                ram.setInt(mode+4,0);
                ram.setByte(pc+4080*17,(byte)33);
                var before=memory.sample();
                if(before==null || before.party()[0]!=1 || before.boxes()[4080*17]!=33)throw new AssertionError("Layout");
                ram.setByte(owner+37,(byte)19);
                if(!before.same(memory.sample()))throw new AssertionError("Play time invalidated a stable read");
                ram.setInt(owner+16,12345);
                if(before.same(memory.sample()))throw new AssertionError("Changed OT identifier accepted");
                ram.setInt(owner+16,0);
                // Viewing a species never promotes it to caught.
                ram.setByte(owner+0x12c0+0x44+2,(byte)4);
                if(!memory.discovered().known().get(19)||memory.discovered().owned().get(19))
                    throw new AssertionError("Seen and owned must differ");
                if(memory.scan(new DexFlags.Scan(19,true,false)).count!=0)throw new AssertionError("Repeated scan");
                var scan=new DexFlags.Scan(20,true,false);
                var changes=memory.scan(scan);
                changes.apply();
                if(!memory.discovered().known().get(20)||memory.discovered().owned().get(20) || memory.scan(scan).count!=0 || !before.same(memory.sample()))
                    throw new AssertionError("Scan");
                changes.revert();
                if(memory.discovered().known().get(20))throw new AssertionError("Rollback");
                ram.setByte(owner+0x12c0+4+2,(byte)8);
                memory.scan(scan).apply();
                if(!memory.discovered().owned().get(20))throw new AssertionError("Lost original catch");
                var after=memory.sample();
                after.party()[10]=72;after.boxes()[4080*17]=44;
                memory.commit(before,after);
                if(ram.getByte(owner+37)!=19)throw new AssertionError("Trainer data overwritten");
                if(ram.getByte(owner+62)!=72 || ram.getByte(pc+4080*17)!=44)throw new AssertionError("Write");
                ram.setByte(owner+25,(byte)0);
                if(memory.sample()!=null)throw new AssertionError("Language guard");
            }
            System.out.println("Platinum OK | dois layouts, PC, registro e reversão");
        }
    }
}
