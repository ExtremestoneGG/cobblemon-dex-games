package io.github.extremestonegg.cobbleverse;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

public final class DexboyRenderer {
    private static long raised,previous;
    private static float zoom=1,target=1;
    private static long dropping;
    private static boolean fromGame;
    private static float fromScale,fromLift;
    static void raise(){raised=System.nanoTime();dropping=0;}
    static void lower(boolean game){
        dropping=System.nanoTime();fromGame=game;
        fromLift=game?1:Math.clamp((dropping-raised)/320000000f,0,1);
        fromScale=game?.98f*zoom:menuScale(MinecraftClient.getInstance());
    }
    private static float menuScale(MinecraftClient mc){
        var win=mc.getWindow();
        return Math.clamp(.785f*win.getFramebufferWidth()/Math.max(1,win.getFramebufferHeight()),.86f,1.33f);
    }
    static void zoom(double amount){target=Math.clamp(target+(float)amount*.09f,.65f,1.5f);}
    public static boolean needsHand(){return MinecraftClient.getInstance().currentScreen instanceof ConsoleTransition || DexScanner.active() || portable() || DexDsRenderer.menu() || MinecraftClient.getInstance().currentScreen instanceof CampaignScreen;}
    public static boolean portable(){return ViewerClient.handheld();}

    /** Print actual Minecraft glyphs on the keycaps in model space, including during zoom. */
    static void label(MatrixStack m,VertexConsumerProvider out,String mark,float x,float y,float z,float height){
        var font=MinecraftClient.getInstance().textRenderer;
        float scale=height/(7*16);
        m.push();
        m.translate((x-8)/16,(y-8)/16,(z-8)/16);
        m.scale(scale,-scale,scale);
        font.draw(mark,-(font.getWidth(mark)-1)*.5f,-3.5f,0xffffffff,false,
                m.peek().getPositionMatrix(),out,net.minecraft.client.font.TextRenderer.TextLayerType.NORMAL,0,
                LightmapTextureManager.MAX_LIGHT_COORDINATE);
        m.pop();
    }

    public static void draw(ClientPlayerEntity player,MatrixStack m,VertexConsumerProvider out,int light){
        var mc=MinecraftClient.getInstance();
        long now=System.nanoTime();
        float dt=Math.min(.1f,(now-previous)*1e-9f);
        previous=now;
        zoom+=(target-zoom)*(1-(float)Math.exp(-15*dt));
        CampaignScreen menu=mc.currentScreen instanceof CampaignScreen screen?screen:null;
        boolean loading=mc.currentScreen instanceof ConsoleTransition;
        boolean scanning=DexScanner.active();
        boolean playing=!scanning && portable();
        if(playing)dropping=0;
        float remaining=dropping==0?0:Math.clamp(1-(now-dropping)/460000000f,0,1);
        boolean closing=!loading && !scanning && remaining>0 && menu==null && !playing;
        float t=playing||scanning||loading?1:menu!=null?Math.clamp((now-raised)/320000000f,0,1):remaining*fromLift;
        float ease=t*t*(3-2*t);
        // Reserve room in GUI pixels, independently of the window's scale factor.
        int height=Math.max(1,mc.getWindow().getScaledHeight());
        float safe=Math.clamp((mc.interactionManager!=null && mc.interactionManager.hasStatusBars()?52f:31f)/height,.105f,.24f);
        float fit=Math.min(1f,(.475f-safe)/.343f);
        float rest=(.5f-safe-.178f*fit)*1.12f;
        float near=playing?.98f*zoom:closing?fromScale:menuScale(mc);
        float scale=.62f*fit*(1-ease)+near*ease;
        m.push();
        try{
            m.translate(0,-rest*(1-ease)-.025f*ease,-.83f+.12f*ease);
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-12*(1-ease)));
            m.scale(scale,scale,scale);
            if(scanning)DexScanner.lens(m,out);
            if(!player.isInvisible() && mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerEntityRenderer renderer){
                for(int s:new int[]{-1,1}){
                    m.push();
                    m.translate(s*.49f,-.19f,.065f);
                    m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(s*28));
                    m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-55));
                    m.scale(.92f,.92f,.92f);
                    m.translate(s*5f/16f,-.68f,0);
                    if(s==1)renderer.renderRightArm(m,out,light,player);
                    else renderer.renderLeftArm(m,out,light,player);
                    m.pop();
                }
            }
            mc.getItemRenderer().renderItem(player.getMainHandStack(),ModelTransformationMode.NONE,
                    light,OverlayTexture.DEFAULT_UV,m,out,mc.world,0);
            label(m,out,"A",15.08f,8.715f,9.41f,.53f);
            label(m,out,"B",13.90f,7.835f,9.41f,.53f);
            if(menu!=null)menu.project(m);
            if(mc.currentScreen instanceof ConsoleTransition transition)transition.paint();
            var id=loading || scanning || menu!=null || (closing && !fromGame)?DexboyLcd.ID:
                    playing || closing?ProjectionRenderer.screen(player.getUuid()):null;
            int step=closing?(int)(DisplayMesh.STEPS*Math.clamp(1-(now-dropping)/(float)ProjectionRenderer.CLOSE_NS,0,1)):
                    menu!=null?(int)(DisplayMesh.STEPS*Math.clamp((t-.15f)/.85f,0,1)):DisplayMesh.STEPS;
            if(id!=null && step>0){
                var pose=m.peek();
                int full=LightmapTextureManager.MAX_LIGHT_COORDINATE;
                if(step<DisplayMesh.STEPS){
                    // Mask the idle logo, then close the same phosphor aperture in reverse.
                    var bg=out.getBuffer(RenderLayer.getTextBackground());
                    float x=4.5f/16,y=3.25f/16,b=-2.75f/16,z=.098f;
                    bg.vertex(pose,-x,b,z).color(0xff103b46).light(full);
                    bg.vertex(pose,x,b,z).color(0xff103b46).light(full);
                    bg.vertex(pose,x,y,z).color(0xff103b46).light(full);
                    bg.vertex(pose,-x,y,z).color(0xff103b46).light(full);
                }
                var mesh=ProjectionRenderer.aperture(step);
                boolean beam=step<17;
                var vertices=out.getBuffer(beam?RenderLayer.getTextBackground():RenderLayer.getText(id));
                for(int i=0;i<mesh.length;i+=4){
                    var vertex=vertices.vertex(pose,mesh[i]*9/3840f,mesh[i+1]*6/2560f+.25f/16,.1f);
                    if(beam)vertex.color(0xffdcfff1).light(full);
                    else vertex.color(-1).texture(mesh[i+2],mesh[i+3]).light(full);
                }
            }
        }finally{m.pop();}
    }
}
