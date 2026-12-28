package io.github.extremestonegg.cobbleverse;

/** Last pressed axis wins. Opposite keys neutralize their own axis. */
final class DirectionPad {
    static final int MASK=0xf0;
    private final long[] order=new long[512];
    private final int[] buttons=new int[512];
    private long next;
    private int result;
    int value(){return result;}
    void clear(){
        java.util.Arrays.fill(order,0);
        next=result=0;
    }
    void press(int key,int button){
        if(key<0 || key>=order.length || order[key]!=0 || button==0)return;
        buttons[key]=button;
        order[key]=++next;
        resolve();
    }
    void release(int key){
        if(key>=0 && key<order.length && order[key]!=0){
            order[key]=0;resolve();
        }
    }
    private void resolve(){
        int mask=0;
        long horizontal=0,vertical=0;
        for(int i=0;i<order.length;i++)if(order[i]!=0){
            mask|=buttons[i];
            if((buttons[i]&48)!=0)horizontal=Math.max(horizontal,order[i]);
            if((buttons[i]&192)!=0)vertical=Math.max(vertical,order[i]);
        }
        if((mask&48)==48){mask&=~48;horizontal=0;}
        if((mask&192)==192){mask&=~192;vertical=0;}
        result=mask&~(horizontal>vertical?192:48);
    }
    // Preserve a quick A/B tap between frames. Never emit two accumulated directions.
    static int queue(int pending,int before,int after){
        int actions=(pending | (after & ~before)) & ~MASK;
        return actions | (after & MASK);
    }
}
