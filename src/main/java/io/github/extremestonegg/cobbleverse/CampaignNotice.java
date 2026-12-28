package io.github.extremestonegg.cobbleverse;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

/** World and screen notices share a single timer. Do not write synchronization warnings to chat. */
final class CampaignNotice {
    private static void box(DrawContext c,int x,int y,int w,int h,int color){
        c.fill(x+2,y,x+w-2,y+h,color);
        c.fill(x,y+2,x+w,y+h-2,color);
        c.fill(x+1,y+1,x+w-1,y+h-1,color);
    }
    private static String message="";
    private static long started;
    static void register(){
        HudRenderCallback.EVENT.register((ctx,time)->{
            if(MinecraftClient.getInstance().currentScreen==null)draw(ctx);
        });
        ScreenEvents.AFTER_INIT.register((client,screen,w,h)->
                ScreenEvents.afterRender(screen).register((s,ctx,x,y,time)->draw(ctx)));
    }
    static void show(String text){
        if(text==null || text.isBlank())return;
        long now=System.nanoTime();
        if(message.equals(text) && now-started<5_000_000_000L)return;
        message=text;started=now;
    }
    private static void draw(DrawContext ctx){
        var mc=MinecraftClient.getInstance();
        long elapsed=(System.nanoTime()-started)/1_000_000;
        if(mc.player==null || elapsed>=4400 || message.isEmpty())return;
        var font=mc.textRenderer;
        int width=Math.min(213,ctx.getScaledWindowWidth()-16);
        var lines=font.wrapLines(Text.literal(message),width-29);
        int x=(ctx.getScaledWindowWidth()-width)/2,y=8-Math.max(0,140-(int)elapsed)/6-Math.max(0,(int)elapsed-4240)/5;
        var m=ctx.getMatrices();m.push();m.translate(0,0,480);
        int h=23+lines.size()*10;
        int ink=0xff103b46,lcd=0xff88dfc1;
        box(ctx,x,y,width,h+2,ink);
        box(ctx,x+2,y+2,width-4,h-2,lcd);
        ctx.fill(x+2,y+2,x+width-2,y+4,0xff51ac98);
        box(ctx,x+6,y+6,12,12,ink);
        ctx.drawText(font,"!",x+11,y+8,lcd,false);
        ctx.drawText(font,"§lDEXBOY",x+22,y+7,ink,false);
        ctx.fill(x+69,y+10,x+width-8,y+11,0xff51ac98);
        int lineY=y+18;
        for(var line:lines){ctx.drawText(font,line,x+22,lineY,ink,false);lineY+=10;}
        m.pop();
    }
}
