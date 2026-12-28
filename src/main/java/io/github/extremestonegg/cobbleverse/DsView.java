package io.github.extremestonegg.cobbleverse;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import org.joml.Quaternionf;
import static io.github.extremestonegg.cobbleverse.DsBridge.*;

final class DsView {
    static final int OUTSIDE=-2,TOP=-1;
    private static final Identifier ID=Identifier.of("cobblegames","ds/black");
    private static final float WIDTH=1.84f,HEIGHT=WIDTH*.75f,GAP=.038f;
    static final float ANGLE=-31;
    private static final double SIN=Math.sin(Math.toRadians(ANGLE)),COS=Math.cos(Math.toRadians(ANGLE));
    private static final int COLOR=0xffc1bcff,LIGHT=LightmapTextureManager.MAX_LIGHT_COORDINATE;
    private static final long OPEN=480_000_000L,CLOSE=350_000_000L;
    private static final float[][] SHAPE=new float[DisplayMesh.STEPS+1][];
    static {
        for(int i=0;i<SHAPE.length;i++)SHAPE[i]=ProjectionRenderer.aperture(i);
    }
    private static final Quaternionf TILT=RotationAxis.POSITIVE_X.rotationDegrees(ANGLE);
    private static final Quaternionf REAR=RotationAxis.POSITIVE_Y.rotationDegrees(180);
    private final GameVideo video=new GameVideo();
    private short[] rgb,indicator;
    private long lastProgress,lastDraw;
    private int lastTick,phase=-1;
    private int factor;
    private Box bounds;
    private EngineSettings.Profile applied;
    private NativeImageBackedTexture texture;
    private Vec3d hinge,forward,right;
    private Quaternionf orientation;
    private int last;
    private long opened,closing;
    private boolean controlling,notified;
    boolean portable,restartPending;
    void restoreProjection(DsView previous){
        if(!previous.visible())return;
        hinge=previous.hinge;forward=previous.forward;right=previous.right;
        orientation=previous.orientation;bounds=previous.bounds;
        session.mode(VIEW);
    }
    Identifier handheldFrame(){
        if(!portable || !session.ready())return null;
        update();
        return texture==null?null:ID;
    }
    final DsSession session;
    DsView(DsSession session){
        this.session=session;
        factor=session.bridge.get(SCALE);
        rgb=new short[(session.ctr!=null?CtrCore.PIXELS:DsCore.PIXELS)*factor*factor];
    }
    static DsView current;
    static void register(){
        WorldRenderEvents.AFTER_ENTITIES.register(ctx->{if(current!=null)current.draw(ctx);});
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            var v=current;
            if(v==null || mc.player==null)return;
            if(!v.session.live()){
                CobbleverseClient.stopDs(mc);
                CampaignNotice.show(v.session.ctr==null?"O DS parou. Confira o registro em ds/runtime.":"O 3DS parou. Confira 3ds/runtime.");
                return;
            }
            v.configure();
            if(v.hinge!=null && (!mc.player.isAlive() || mc.player.getEyePos().squaredDistanceTo(v.hinge)>144)){
                if(mc.currentScreen instanceof DsScreen screen)screen.close();
                v.retract();
            }
            if(v.closing!=0 && System.nanoTime()-v.closing>CLOSE){
                v.hinge=null;v.closing=v.opened=0;v.releaseTexture();
                v.session.mode(HIDDEN);
            }
            if(v.session.ready() && !v.notified){
                v.notified=true;
                if(v.session.bridge.get(STATE)==2)CampaignNotice.show("DS recuperado da cópia anterior.");
                else if(v.session.bridge.get(AUDIO)==0)CampaignNotice.show("DS sem saída de som.");
            }
        });
        HudRenderCallback.EVENT.register((ctx,t)->{
            var mc=MinecraftClient.getInstance();
            if(current!=null && mc.currentScreen==null && !mc.options.hudHidden && current.hit(mc,true)!=OUTSIDE)
                ControlHints.interact(ctx,mc.textRenderer);
        });
    }
    void configure(){
        var bridge=session.bridge;
        var options=session.ctr==null?EngineSettings.ds:EngineSettings.ctr;
        if(bridge.get(VOLUME)!=options.volume())bridge.set(VOLUME,options.volume());
        if(session.ctr!=null && bridge.get(TARGET)!=options.stick())bridge.set(TARGET,options.stick());
        if(session.ctr==null && bridge.get(TARGET)!=options.scale()/100)bridge.set(TARGET,options.scale()/100);
    }
    boolean visible(){return hinge!=null && closing==0;}
    void project(MinecraftClient mc,boolean handheld){
        portable=handheld && mc.player.getMainHandStack().isOf(session.device());
        if(portable){
            hinge=null;opened=closing=0;control(mc);return;
        }
        float yaw=mc.player.getYaw();
        forward=Vec3d.fromPolar(0,yaw);
        right=new Vec3d(-forward.z,0,forward.x);
        hinge=mc.player.getEyePos().add(forward.multiply(2.85));
        bounds=Box.of(hinge,2.6,3.1,2.6);
        orientation=RotationAxis.POSITIVE_Y.rotationDegrees(180-yaw);
        closing=opened=0;
        control(mc);
    }
    void control(MinecraftClient mc){
        controlling=true;session.mode(PLAY);
        mc.setScreen(new DsScreen(this));
    }
    void release(){
        controlling=false;
        if(portable){
            session.mode(HIDDEN);releaseTexture();portable=false;
        }else session.mode(VIEW);
    }
    void retract(){
        if(hinge!=null && closing==0)closing=System.nanoTime();
    }
    void releaseTexture(){
        video.close(ID);
        texture=null;last=0;indicator=null;phase=-1;lastProgress=0;
    }
    // Intersect each finite panel with the eye ray using the same hinge and tilt as draw().
    private float width(int panel){return session.ctr!=null&&panel==0?WIDTH*1.25f:WIDTH;}
    int hit(MinecraftClient mc,boolean reach){
        if(hinge==null || closing!=0 || mc.player==null)return OUTSIDE;
        var eye=mc.player.getEyePos();
        var delta=eye.subtract(hinge);var ray=mc.player.getRotationVec(1);
        double z=-delta.dotProduct(forward),dz=-ray.dotProduct(forward);
        if(z<=0 || dz>=-1e-5)return OUTSIDE;
        for(int panel=0;panel<2;panel++){
            double s=panel==0?0:SIN,c=panel==0?1:COS;
            double y=delta.y+(panel==0?-GAP:GAP);
            double denom=dz*c-ray.y*s;
            if(denom>=-1e-5)continue;
            double t=(y*s-z*c)/denom;
            if(t<=0 || (reach && t>Math.min(4.5,mc.player.getBlockInteractionRange())))continue;
            double u=(delta.dotProduct(right)+ray.dotProduct(right)*t)/width(panel)+.5;
            double v=(panel==0?1:0)-(y+ray.y*t)/(c*HEIGHT);
            if(u<0 || u>=1 || v<0 || v>=1)continue;
            var target=mc.crosshairTarget;
            if(target!=null && target.getType()!=HitResult.Type.MISS && target.getPos().squaredDistanceTo(eye)<t*t-.01)return OUTSIDE;
            return panel==0?TOP:((int)(v*192)<<8)|(int)(u*256);
        }
        return OUTSIDE;
    }
    private void update(){
        long start=System.nanoTime();
        var bridge=session.bridge;
        var options=session.ctr==null?EngineSettings.ds:EngineSettings.ctr;
        int tick=bridge.get(NUMBER);
        // Some games show the same image for minutes. Measure the core, not the pixels.
        if(lastProgress==0 || tick!=lastTick || start-lastProgress>350_000_000L && start-lastDraw>350_000_000L){
            lastTick=tick;lastProgress=start;
        }
        lastDraw=start;
        int size=bridge.get(SCALE);
        if(texture!=null && size==factor && start-lastProgress>=350_000_000L){
            int next=(int)((start-lastProgress)/160_000_000L%4);
            if(next!=phase){
                phase=next;
                if(indicator==null || indicator.length!=rgb.length)indicator=new short[rgb.length];
                DelayBadge.paint(rgb,indicator,session.ctr!=null,factor,phase);
                texture=video.upload(ID,null,indicator,options,factor);
            }else video.advance();
            ViewerClient.videoTime(System.nanoTime()-start);
            return;
        }
        if(phase>=0){phase=-1;last=0;}
        if(size!=factor){
            if(size<1 || size>3)return;
            // Only replace the current pair of LCDs after a complete frame at the new scale.
            short[] fresh=new short[(session.ctr!=null?CtrCore.PIXELS:DsCore.PIXELS)*size*size];
            int n=bridge.read(fresh,0,size);
            if(n==0)return;
            rgb=fresh;factor=size;last=n;
        }else{
            int n=bridge.read(rgb,options==applied?last:0,factor);
            if(n==0 || (n==last && options==applied)){
                video.advance();
                ViewerClient.videoTime(System.nanoTime()-start);
                return;
            }
            last=n;
        }
        applied=options;
        texture=video.upload(ID,null,rgb,options,factor);
        ViewerClient.videoTime(System.nanoTime()-start);
    }
    private void draw(WorldRenderContext ctx){
        if(hinge==null || ctx.matrixStack()==null || ctx.consumers()==null || !ctx.frustum().isVisible(bounds))return;
        if(closing==0)update();
        if(texture==null)return;
        long now=System.nanoTime();
        if(opened==0)opened=now;
        int step=(int)Math.clamp((now-opened)*DisplayMesh.STEPS/OPEN,0,DisplayMesh.STEPS);
        if(closing!=0)step=Math.min(step,(int)Math.clamp((CLOSE-now+closing)*DisplayMesh.STEPS/CLOSE,0,DisplayMesh.STEPS));
        var rel=hinge.subtract(ctx.camera().getPos());var stack=ctx.matrixStack();
        stack.push();
        stack.translate(rel.x,rel.y,rel.z);stack.multiply(orientation);
        for(int panel=0;panel<2;panel++){
            stack.push();
            stack.translate(0,panel==0?GAP:-GAP,0);
            if(panel!=0)stack.multiply(TILT);
            stack.translate(0,panel==0?HEIGHT/2:-HEIGHT/2,0);
            // The bottom LCD is tilted. Decide which face is visible for each plane independently.
            double facing=rel.dotProduct(forward);
            if(panel!=0)facing=facing*COS+(rel.y-GAP)*SIN;
            if(facing<0)stack.multiply(REAR);
            stack.scale(width(panel)/240,HEIGHT/160,1);
            var pose=stack.peek();var mesh=SHAPE[step];
            if(controlling && closing==0)solid(ctx.consumers(),pose,mesh,1.022f,1.03f,COLOR,-.002f);
            if(step<17)solid(ctx.consumers(),pose,mesh,1,1,0xffe0fff1,0);
            else{
                var out=ctx.consumers().getBuffer(RenderLayer.getText(ID));
                for(int j=0;j<mesh.length;j+=4){
                    float edge=.5f/(session.ctr!=null?240:192*factor);
                    float v=Math.clamp(mesh[j+3],edge,1-edge);
                    out.vertex(pose,mesh[j],mesh[j+1],0).color(-1).texture(session.ctr!=null&&panel==1?.1f+mesh[j+2]*.8f:mesh[j+2],(panel+v)*.5f).light(LIGHT);
                }
            }
            stack.pop();
        }
        stack.pop();
    }
    private static void solid(VertexConsumerProvider out,MatrixStack.Entry pose,float[] mesh,float sx,float sy,int rgba,float z){
        var buffer=out.getBuffer(RenderLayer.getTextBackground());
        for(int j=0;j<mesh.length;j+=4)
            buffer.vertex(pose,mesh[j]*sx,mesh[j+1]*sy,z).color(rgba).light(LIGHT);
    }
}
