package io.github.extremestonegg.cobbleverse;

import java.util.Arrays;

/** Per-ROM level-up moves. Never edit the Cobblemon moveset when adapting to GBA. */
final class CampaignMoves {
    static boolean supported(EmeraldSave.Tables tables,int move){
        return move>0 && move<tables.pp.length && tables.pp[move]>0;
    }
    private static boolean used(int[] moves,int id){
        for(int move:moves)if(move==id)return true;
        return false;
    }
    static int[] adapt(EmeraldSave.Tables t,int species,int level,int[] moves,int[] existing){
        int[] result=Arrays.copyOf(moves,4);
        for(int i=0;i<4;i++)if(!supported(t,result[i]))result[i]=0;
        var learn=t.learnsets[species];
        int bits=t.black==null?9:10,mask=(1<<bits)-1;
        for(int i=0;i<moves.length;i++){
            if(moves[i]==0 || result[i]!=0)continue;
            if(existing!=null && supported(t,existing[i]) && !used(result,existing[i])){
                result[i]=existing[i];
                continue;
            }
            if(learn!=null)for(int j=learn.length-1;j>=0;j--){
                int entry=learn[j],move=entry&mask;
                if((entry>>>bits)<=level && supported(t,move) && !used(result,move)){
                    result[i]=move;
                    break;
                }
            }
        }
        // Some evolved forms only learn their first move above the current level.
        if(learn!=null && moves.length>0 && (result[0]|result[1]|result[2]|result[3])==0){
            for(int entry:learn)if(supported(t,entry&mask)){
                result[0]=entry&mask;
                break;
            }
        }
        return result;
    }
}
