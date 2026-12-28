package io.github.extremestonegg.cobbleverse;

public final class DirectionPadTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        var pad=new DirectionPad();
        for(int first:new int[]{16,32,64,128})for(int second:new int[]{16,32,64,128}){
            if(first==second)continue;
            pad.press(1,first);pad.press(2,second);pad.press(1,first);
            boolean opposite=(first|second)==48 || (first|second)==192;
            check(pad.value()==(opposite?0:second));
            int pending=DirectionPad.queue(first|1,first,pad.value());
            check(pending==(1|pad.value()));
            pad.release(2);check(pad.value()==first);
            pad.clear();check(pad.value()==0);
        }
        pad.press(87,64);pad.press(65,32);pad.press(265,64);check(pad.value()==64);
        pad.release(265);check(pad.value()==32);pad.release(65);check(pad.value()==64);
        pad.press(83,128);check(pad.value()==0);pad.press(68,16);check(pad.value()==16);
        pad.press(32,8);check(pad.value()==24);
        System.out.println("Direções, opostos, repetição e retomada OK");
    }
}
