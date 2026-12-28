package io.github.extremestonegg.cobbleverse;

import com.sun.jna.*;
import java.nio.file.Path;
import static io.github.extremestonegg.cobbleverse.DsBridge.*;

/** Calls the optional, version-pinned Azahar extension between retro_run calls only. */
final class CtrRoster implements AutoCloseable {
    interface Api extends Library {
        int dex_party(long title,Pointer result,Pointer expected,Pointer proposed,int length);
    }
    private static final int HEADER=96,COUNT=HEADER+6*260,PC=COUNT+1;
    private final Memory current,expected,proposal;
    private final Api api;
    private final int size;
    private final long title;
    private final boolean six;
    private EmeraldLive.View last;

    CtrRoster(Path root,CtrGame game){
        api=Native.load(CtrGame.linkLibrary(root).toString(),Api.class);
        title=0x0004000000000000L|Long.parseLong(game.titleId,16);
        size=PC+GameProfile.of(game).pcBytes();
        current=new Memory(size);expected=new Memory(size);proposal=new Memory(size);
        six=game.species==721;
    }
    EmeraldLive.View read(){
        last=null;
        if(api.dex_party(title,expected,null,null,size)!=1)return null;
        var party=new byte[1564];
        party[0]=expected.getByte(COUNT);
        expected.read(HEADER,party,4,1560);
        var trainer=new byte[BlackRoster.TRAINER];
        expected.read(six?72:56,trainer,0,16);
        expected.read(0,trainer,16,4);
        trainer[26]=expected.getByte(six?45:53);
        trainer[27]=expected.getByte(4);
        trainer[29]=expected.getByte(5);
        if(trainer[26]<1||trainer[26]>10)return null;
        // In .23 the old serialization buffer could contain Cobblemon additions that
        // never reached the field. Carry the inactive tail only as migration evidence.
        // BlackRoster never counts it, and apply() never writes those bytes to empty slots.
        int active=party[0]&255;
        if(active>0&&active<6&&api.dex_party(title,current,null,null,1561)==1){
            int old=current.getByte(1560)&255;
            if(old>active&&old<=6){
                current.read(260L*active,party,4+260*active,(old-active)*260);
                trainer[30]=(byte)old;
            }
        }
        last=new EmeraldLive.View(BlackMemory.PARTY,party,expected.getByteArray(PC,size-PC),trainer);
        return last;
    }
    boolean apply(EmeraldLive.View before,EmeraldLive.View after){
        if(last==null || !last.same(before))return false;
        last=null;
        if(!java.util.Arrays.equals(before.trainer(),after.trainer()) ||
                after.party().length!=1564 || after.boxes().length!=size-PC)return false;
        int n=EmeraldLive.le(after.party()).getInt();
        if(n<1||n>6)return false;
        proposal.write(0,expected.getByteArray(0,HEADER),0,HEADER);
        int end=Math.max(n,before.party()[0]&255)*260;
        proposal.write(HEADER,after.party(),4,end);
        if(end<1560)proposal.write(HEADER+end,expected.getByteArray(HEADER+end,1560-end),0,1560-end);
        proposal.setByte(COUNT,(byte)n);
        proposal.write(PC,after.boxes(),0,size-PC);
        int result=api.dex_party(title,current,expected,proposal,size);
        if(result<0)throw new IllegalStateException("A equipe do 3DS não confirmou a gravação. Alteração revertida.");
        return result==1;
    }
    void poll(DsBridge bridge){
        int request=bridge.get(REQUEST);
        if(request==bridge.get(RESPONSE))return;
        int result=0;
        switch(bridge.get(ACTION)){
            case 1 -> {
                var snapshot=read();
                if(snapshot!=null){bridge.roster(FIRST,snapshot);result=1;}
            }
            case 2 -> {
                if(apply(bridge.roster(FIRST),bridge.roster(SECOND)))result=1;
            }
        }
        bridge.set(RESULT,result);
        bridge.set(RESPONSE,request);
    }
    public void close(){proposal.close();expected.close();current.close();}
}
