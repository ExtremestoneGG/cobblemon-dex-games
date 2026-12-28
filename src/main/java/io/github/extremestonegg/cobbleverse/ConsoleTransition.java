package io.github.extremestonegg.cobbleverse;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.Perspective;
import net.minecraft.text.Text;
import java.util.Locale;

/** Progress belongs to the console LCDs, including when the destination is a projection. */
final class ConsoleTransition extends Screen {
    private final Lcd ui;
    private final String game,previous;
    final boolean ctr;
    private boolean hud,entered;
    private Perspective perspective;
    private long last=-1;
    volatile int stage;
    ConsoleTransition(GameProfile next,GameProfile old){
        this(next.title(),old==null?null:old.title(),next.ds(),false);
    }
    ConsoleTransition(String next,String old,boolean dual,boolean ctr){
        super(Text.literal(ctr?"Dex3DS":dual?"DexDS":"DexBoy"));
        ui=new Lcd(dual);
        this.ctr=ctr;
        game=next;previous=old;stage=old==null?2:0;
    }
    @Override protected void init(){
        if(entered)return;
        entered=true;hud=client.options.hudHidden;client.options.hudHidden=true;
        perspective=client.options.getPerspective();
        client.options.setPerspective(Perspective.FIRST_PERSON);
        if(ui.ds)DexDsRenderer.setOpen(true);else DexboyRenderer.raise();
    }
    @Override public void removed(){
        if(!entered)return;
        entered=false;client.options.hudHidden=hud;
        client.options.setPerspective(perspective);
        if(ui.ds)DexDsRenderer.setOpen(false);else DexboyRenderer.lower(false);
    }
    private EmeraldSession waiting;
    private boolean portable;
    void waitFor(EmeraldSession engine,boolean hand){
        stage=2;waiting=engine;portable=hand;
    }
    @Override public void tick(){
        if(client.player==null||!client.player.isAlive()||
                !client.player.getMainHandStack().isOf(ctr?Dexboy.CTR:ui.ds?Dexboy.DS:Dexboy.ITEM)){close();return;}
        if(waiting!=null){
            if(waiting.error!=null||waiting.stopped()){close();return;}
            if(waiting.frame>=0)CobbleverseClient.show(client,waiting,portable);
        }
    }
    @Override public boolean shouldPause(){return false;}
    @Override public void render(DrawContext c,int x,int y,float tick){}
    void paint(){
        long time=System.nanoTime()/55_000_000L;
        if(time==last)return;
        last=time;int step=stage;
        ui.clear();
        String title=(step<2?previous:game).toUpperCase(Locale.ROOT);
        if(!ui.ds){
            ui.tile(8,9,224,142,ui.ink);ui.tile(10,11,220,138,ui.card);
            ui.text(title,120-title.length()*6,25,ui.ink,2);
            balls(time,120,78);
            ui.center(step<2?"SALVANDO PARTIDA":"ABRINDO CARTUCHO",120,105,ui.ink);
            ui.tile(38,124,164,6,ui.shade);
            ui.tile(39+(int)(time*4%141),125,22,4,ui.ink);
            ui.commit();return;
        }
        if(ctr)ui.fill(-32,0,320,192,ui.paper);
        ui.fill(0,0,256,384,ui.paper);
        for(int j=0;j<384;j+=8)ui.fill(0,j,256,1,0xd9e6ef);
        ui.tile(12,16,232,160,ui.card);
        ui.center(ctr?"DEX3DS":"DEXDS",128,34,ui.muted);
        balls(time,128,95);
        ui.text(title,128-title.length()*6,132,ui.ink,2);
        ui.tile(12,218,232,136,ui.card);
        ui.center(switch(step){
            case 0->"CONFERINDO EQUIPE";
            case 1->"SALVANDO PARTIDA";
            case 2->"ABRINDO CARTUCHO";
            default->ctr?"PREPARANDO TELAS":"VINCULANDO EQUIPE";
        },128,247,ui.ink);
        int first=previous==null?2:0,size=180/(4-first);
        for(int n=first;n<4;n++){
            int x=38+(n-first)*size;
            ui.tile(x,283,size-3,9,n<step?0x26779f:ui.paper);
            if(n==step)ui.tile(x+(int)(time*3%(size-18)),283,15,9,0x3683c7);
        }
        ui.center("ETAPA "+(step+1-first)+" / "+(4-first),128,313,ui.muted);
        ui.commit();
    }
    private void balls(long time,int cx,int cy){
        for(int n=0;n<3;n++){
            int x=cx+37*(n-1),y=cy-(int)(11*Math.max(0,Math.sin((time-3*n)*.45)));
            for(int a=-12;a<=12;a++)for(int b=-12;b<=12;b++){
                int r=a*a+b*b;if(r>150)continue;
                int color=r<=7?ui.card:r<=23||r>108||Math.abs(b)<2?ui.ink:b>0?ui.paper:ui.ds?0xe84359:ui.shade;
                ui.fill(x+a,y+b,1,1,color);
            }
        }
    }
}
