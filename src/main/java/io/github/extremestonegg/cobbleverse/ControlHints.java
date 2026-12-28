package io.github.extremestonegg.cobbleverse;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Small pixel keycaps. The hint belongs to the player, never to the shared video. */
final class ControlHints {
    private static final long DURATION_MS = 20_000;
    private static final int INK = 0xff132134, WHITE = 0xfff1f9ff, MINT = 0xff9af5c6;
    private static final int ROSE = 0xffffabab, SHADOW = 0xff688398;
    private ControlHints() {}

    static void crosshair(DrawContext c) {
        var mc=net.minecraft.client.MinecraftClient.getInstance();
        ((io.github.extremestonegg.cobbleverse.mixin.VanillaAim)mc.inGameHud)
                .cobblegames$aim(c,mc.getRenderTickCounter());
    }

    // 7 GUI units. Mirrored one-pixel arcs, a split seam and a clear centre.
    private static final String[] SIGHT={
        ".....####.....",
        "...##....##...",
        "..#........#..",
        ".#..........#.",
        ".#....##....#.",
        "#....#..#....#",
        "#####....#####"
    };
    static void pointer(DrawContext c,int cx,int cy,boolean pressed){
        int tint=pressed?0xf161ffcd:0xc4ffffff;
        if(net.minecraft.client.MinecraftClient.getInstance().getWindow().getScaleFactor()<2){
            // Avoid rounding away half-pixel strokes at GUI scale 1.
            for(int s:new int[]{-1,1}){
                int y=cy+3*s;
                c.fill(cx-1,y,cx+2,y+1,tint);
                for(int i=1;i<=2;i++){
                    int x=cx+(i+1)*s;
                    c.fill(x,cy-3+i,x+1,cy-2+i,tint);
                    c.fill(x,cy+3-i,x+1,cy+4-i,tint);
                }
            }
            c.fill(cx-3,cy,cx-1,cy+1,tint);
            c.fill(cx+2,cy,cx+4,cy+1,tint);
            c.fill(cx,cy,cx+1,cy+1,tint);
            return;
        }
        var m=c.getMatrices();m.push();
        m.translate(cx,cy,0);m.scale(.5f,.5f,1);
        for(int i=0;i<SIGHT.length;i++){
            String row=SIGHT[i];
            for(int x=0;x<14;){
                if(row.charAt(x++)!='#')continue;
                int left=x-1;
                while(x<14 && row.charAt(x)=='#')x++;
                c.fill(left-6,i-6,x-6,i-5,0x69132134);
                c.fill(left-6,7-i,x-6,8-i,0x69132134);
                c.fill(left-7,i-7,x-7,i-6,tint);
                c.fill(left-7,6-i,x-7,7-i,tint);
            }
        }
        m.pop();
    }
    private static void key(DrawContext c, TextRenderer font, int x, int y, int w, String text, boolean down) {
        if (down) y++;
        int face = down ? MINT : WHITE;
        c.fill(x+1, y+2, x+w-1, y+13, down ? INK : SHADOW);
        c.fill(x, y+1, x+w, y+11, face);
        c.fill(x+1, y, x+w-1, y+12, face);
        c.drawText(font, text, x+(w-font.getWidth(text))/2, y+2, INK, false);
    }

    private static void mouse(DrawContext c, int x, int y, boolean right, boolean down) {
        if (down) y++;
        c.fill(x+3, y+14, x+10, y+19, 0x80222d3f);
        c.fill(x+1, y+12, x+12, y+17, 0x80222d3f);
        c.fill(x+3, y, x+10, y+18, WHITE);
        c.fill(x+1, y+2, x+12, y+16, WHITE);
        c.fill(x, y+4, x+13, y+14, WHITE);
        c.fill(x+1, y+8, x+12, y+9, INK);
        c.fill(x+6, y, x+7, y+8, INK);
        int l = x + (right ? 7 : 1);
        c.fill(l, y+2, l+5, y+8, down ? INK : (right ? 0xffff758e : 0xff16b884));
        c.fill(x+5, y+3, x+8, y+7, INK);
        c.fill(x+6, y+4, x+7, y+6, WHITE);
        c.fill(x+3, y+16, x+10, y+17, SHADOW);
    }

    static void interact(DrawContext c, TextRenderer font) {
        var m = c.getMatrices();
        m.push();
        m.translate(c.getScaledWindowWidth()/2 - 31, c.getScaledWindowHeight()/2 + 18, 0);
        mouse(c, 8, 3, true, false);
        c.drawText(font, "Jogar", 27, 8, WHITE, true);
        m.pop();
    }

    private static void stylus(DrawContext c,int x,int y,boolean down) {
        if(down)y++;
        for(int i=0;i<=11;i++){
            int dx=x+i,dy=y+11-i;
            c.fill(dx-1,dy-1,dx+3,dy+3,INK);
        }
        for(int i=1;i<=10;i++){
            int dx=x+i,dy=y+11-i;
            c.fill(dx,dy,dx+2,dy+2,i>=9?ROSE:down?MINT:WHITE);
        }
        c.fill(x-1,y+12,x+1,y+14,WHITE);
        c.fill(x-3,y+15,x+4,y+16,MINT);
    }

    static void ds(DrawContext c,TextRenderer f,int w,int h,int mask,long age,boolean touch,boolean pen,boolean portable,boolean shift){
        String change=portable?DexDsRenderer.adjustment():null;
        if(change!=null)c.drawText(f,change,9,h-18,MINT,true);
        if(age>=DURATION_MS)return;
        float scale=Math.min(1,Math.min((h-18)/206f,Math.max(.62f,(w-h*.99f-12)/194f)));
        float leave=Math.clamp(1-(DURATION_MS-age)/380f,0,1);
        var m=c.getMatrices();
        m.push();
        m.translate(8-110*leave*leave-25*Math.max(0,1-age/220f),8,0);
        m.scale(scale,scale,1);
        key(c,f,13,0,12,"W",(mask&64)!=0);
        key(c,f,0,14,12,"A",(mask&32)!=0);
        key(c,f,13,14,12,"S",(mask&128)!=0);
        key(c,f,26,14,12,"D",(mask&16)!=0);
        c.drawText(f,"Mover",44,17,WHITE,true);
        mouse(c,1,34,false,touch?pen:(mask&1)!=0);
        if(touch){
            stylus(c,20,35,pen);
            mouse(c,39,34,false,false);
            c.fill(40,36,45,41,WHITE);
            c.fill(43,35,48,42,INK);
            c.fill(44,36,47,41,(mask&1)!=0?WHITE:MINT);
        }
        c.drawText(f,"A",touch?56:19,39,MINT,true);
        mouse(c,68,34,true,(mask&2)!=0);
        c.drawText(f,"B",85,39,ROSE,true);
        key(c,f,1,60,15,"E",(mask&1024)!=0);
        c.drawText(f,"X",21,63,WHITE,true);
        key(c,f,39,60,15,"Q",(mask&2048)!=0);
        c.drawText(f,"Y",59,63,WHITE,true);
        key(c,f,1,77,15,"1",(mask&512)!=0);
        c.drawText(f,"L",21,80,WHITE,true);
        key(c,f,39,77,15,"3",(mask&256)!=0);
        c.drawText(f,"R",59,80,WHITE,true);
        key(c,f,1,96,40,"Espaço",(mask&8)!=0);
        c.drawText(f,"Start",46,99,WHITE,true);
        key(c,f,1,113,32,portable?"Tab":"Shift",(mask&4)!=0);
        c.drawText(f,"Select",38,116,WHITE,true);
        if(portable){
            key(c,f,1,132,32,"Roda",false);
            c.drawText(f,"Zoom",38,135,WHITE,true);
            key(c,f,1,149,29,"Shift",shift);
            c.drawText(f,"+ roda",34,152,WHITE,true);
            c.drawText(f,"Inclinar",2,166,MINT,true);
        }
        int y=portable?184:133;
        key(c,f,1,y,28,"Esc",false);
        c.drawText(f,portable?"Menu":"Sair",34,y+3,WHITE,true);
        m.pop();
    }

    static void draw(DrawContext c, TextRenderer font, int w, int h, int mask, long age, String status){
        if (status != null) c.drawCenteredTextWithShadow(font, status, w/2, age < DURATION_MS ? h-56 : h-17, WHITE);
        if (age >= DURATION_MS) return;
        int total=450;
        float scale = Math.min(1, (w - 10f) / total);
        float leave = Math.clamp(1 - (DURATION_MS - age) / 420f, 0, 1);
        float offset = Math.max(0, 1 - age / 220f) * 14 + 45 * leave * leave * (3 - 2 * leave);
        var m = c.getMatrices();
        m.push();
        m.translate(Math.round((w-total*scale)/2), Math.round(h + (offset - 43)*scale), 0);
        m.scale(scale, scale, 1);
        key(c,font,22,4,12,"W",(mask & 64)!=0);
        key(c,font,9,18,12,"A",(mask & 32)!=0);
        key(c,font,22,18,12,"S",(mask & 128)!=0);
        key(c,font,35,18,12,"D",(mask & 16)!=0);
        c.drawText(font,"Mover",53,14,WHITE,true);
        mouse(c,97,8,false,(mask & 1)!=0);
        c.drawText(font,"A",114,14,MINT,true);
        mouse(c,128,8,true,(mask & 2)!=0);
        c.drawText(font,"B",145,14,ROSE,true);
        key(c,font,166,11,40,"Espaço",(mask & 8)!=0);
        c.drawText(font,"Start",211,14,WHITE,true);
        key(c,font,252,11,30,"Shift",(mask & 4)!=0);
        c.drawText(font,"Select",287,14,WHITE,true);
        key(c,font,333,11,11,"Q",(mask & 512)!=0);
        key(c,font,346,11,11,"E",(mask & 256)!=0);
        c.drawText(font,"L/R",361,14,WHITE,true);
        key(c,font,388,11,27,"Esc",false);
        c.drawText(font,"Sair",420,14,WHITE,true);
        m.pop();
    }
}
