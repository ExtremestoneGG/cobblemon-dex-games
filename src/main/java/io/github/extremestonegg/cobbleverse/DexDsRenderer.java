package io.github.extremestonegg.cobbleverse;

import net.fabricmc.fabric.api.client.model.loading.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

/** Two independent shell meshes, one hinge. Never change the player's look angles. */
public final class DexDsRenderer {
    private static final Identifier BASE=Identifier.of("cobblegames","item/dex_ds_base");
    private static final Identifier LID=Identifier.of("cobblegames","item/dex_ds_lid");
    private static final Identifier BASE3=Identifier.of("cobblegames","item/dex_3ds_base");
    private static final Identifier LID3=Identifier.of("cobblegames","item/dex_3ds_lid");
    public static final Identifier CTR_ICON=Identifier.of("cobblegames","item/dex_3ds_icon");
    static final float LCD=.0525f,CENTER=4.35f/16;
    private static final float PIVOT=(8.875f-8)/16;
    public static final Identifier BOY_ICON=Identifier.of("cobblegames","item/dexboy_icon");
    public static final Identifier DS_ICON=Identifier.of("cobblegames","item/dex_ds_icon");
    private static long changed;
    private static float from,zoom=1,targetZoom=1,tilt,targetTilt;
    private static long showUntil;
    static void adjust(double wheel,boolean hinge){
        if(hinge)targetTilt=Math.clamp(targetTilt+(float)wheel*3,0,30);
        else targetZoom=Math.clamp(targetZoom+(float)wheel*.08f,.67f,1.18f);
        showUntil=System.nanoTime()+1_400_000_000L;
    }
    static String adjustment(){
        return System.nanoTime()<showUntil?Math.round(targetZoom*100)+"%   /   "+Math.round(targetTilt)+"°":null;
    }
    private static long previous;
    private static boolean open;
    static void register(){ModelLoadingPlugin.register(ctx->ctx.addModels(BASE,LID,BOY_ICON,DS_ICON,BASE3,LID3,CTR_ICON));}
    private static float phase(){
        float t=Math.clamp((System.nanoTime()-changed)/(open?720_000_000f:535_000_000f),0,1);
        return open?Math.min(1,from+t):Math.max(0,from-t);
    }
    static void setOpen(boolean next){
        from=phase();changed=System.nanoTime();open=next;
    }
    private static float smooth(float t){
        t=Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }
    public static boolean menu(){
        var screen=MinecraftClient.getInstance().currentScreen;
        return screen instanceof ConsoleTransition || screen instanceof DexDsMenu || screen instanceof CtrMenu || screen instanceof DsScreen ds && ds.portable();
    }

    public static void draw(ClientPlayerEntity player,MatrixStack m,VertexConsumerProvider out,int light){
        var client=MinecraftClient.getInstance();
        boolean ctr=player.getMainHandStack().isOf(Dexboy.CTR);
        var screen=client.currentScreen instanceof DeviceMenu ds&&ds.ui.ds?ds:null;
        var play=client.currentScreen instanceof DsScreen s && s.portable()?s:null;
        long now=System.nanoTime();
        float easing=1-(float)Math.exp(-16*Math.min(.1f,(now-previous)*1e-9f));
        previous=now;
        zoom+=(targetZoom-zoom)*easing;
        tilt+=(targetTilt-tilt)*easing;
        float t=phase(),up=smooth(t/.87f),fold=smooth((t-.2f)/.68f);
        float angle=(1-fold)*180+fold*tilt*1.5f;
        float reach=smooth((t-.06f)/.16f)*(1-smooth((t-.84f)/.16f));
        var w=client.getWindow();
        float aspect=w.getFramebufferWidth()/(float)Math.max(1,w.getFramebufferHeight());
        float fit=Math.min(.864f,aspect*.85f);
        float scale=.60f+up*(fit*zoom-.60f);
        float safe=Math.min(.24f,(client.interactionManager!=null && client.interactionManager.hasStatusBars()?53f:33f)/w.getScaledHeight());
        m.push();
        m.translate(0,(-.24f+safe*.9f)*(1-up)+up*(-.00032f*tilt-.004f),-.99f+.145f*up-.0048f*tilt*up);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-30*(1-up)-tilt*up));
        m.scale(scale,scale,scale);
        // Capture the world before arms, shell and key labels enter the color attachment.
        if(t>.82f && DexScanner.active()){
            m.push();m.translate(0,0,PIVOT);m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(angle));
            m.translate(0,0,-PIVOT);DexScanner.lens(m,out);m.pop();
        }
        if(!player.isInvisible() && client.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerEntityRenderer renderer){
            float rad=(float)Math.toRadians(angle);
            for(int side:new int[]{-1,1}){
                float grip=side==1?reach:0;
                float y=-.305f+grip*(.305f+.365f*(float)Math.cos(rad));
                float z=.10f+grip*(.045f+.24f*(float)Math.sin(rad));
                m.push();
                m.translate(side*(.561f+.00055f*tilt*up-.130f*grip),y,z);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side*(29+grip*15)));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-53+grip*32));
                m.scale(.86f,.86f,.86f);
                m.translate(side*5f/16f,-.68f,0);
                if(side==1)renderer.renderRightArm(m,out,light,player);
                else renderer.renderLeftArm(m,out,light,player);
                m.pop();
            }
        }
        boolean loading=client.currentScreen instanceof ConsoleTransition;
        if(client.currentScreen instanceof ConsoleTransition transition)transition.paint();
        if(screen!=null)screen.update(m,t);
        if(play!=null)play.project(m,t);
        var id=loading||DexScanner.active()?DexDsLcd.ID:play!=null?DsView.current.handheldFrame():screen==null?null:DexDsLcd.ID;
        shell(player,m,out,light,ctr?BASE3:BASE);
        if(t>.4f){
            DexboyRenderer.label(m,out,"X",14.26f,5.395f,8.89f,.48f);
            DexboyRenderer.label(m,out,"Y",13.41f,4.515f,8.89f,.48f);
            DexboyRenderer.label(m,out,"A",15.11f,4.515f,8.89f,.48f);
            DexboyRenderer.label(m,out,"B",14.26f,3.635f,8.89f,.48f);
        }
        if(t>.82f && id!=null)display(m,out,false,id,ctr);
        m.translate(0,0,PIVOT);m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(angle));
        m.translate(0,0,-PIVOT);
        shell(player,m,out,light,ctr?LID3:LID);
        if(t>.82f && id!=null){
            display(m,out,true,id,ctr);
            if(ctr && screen instanceof CtrMenu shelf && shelf.inGuide()){
                if(out instanceof VertexConsumerProvider.Immediate buffer)buffer.draw();
                shelf.portrait(m);
            }
        }
        m.pop();
    }
    private static void shell(ClientPlayerEntity p,MatrixStack m,VertexConsumerProvider out,int light,Identifier id){
        var mc=MinecraftClient.getInstance();
        var model=((FabricBakedModelManager)mc.getBakedModelManager()).getModel(id);
        mc.getItemRenderer().renderItem(p.getMainHandStack(),ModelTransformationMode.NONE,false,m,out,light,OverlayTexture.DEFAULT_UV,model);
    }
    private static void display(MatrixStack m,VertexConsumerProvider out,boolean lid,Identifier source,boolean ctr){
        var pose=m.peek();
        int light=LightmapTextureManager.MAX_LIGHT_COORDINATE;
        var buf=out.getBuffer(RenderLayer.getText(source));
        float margin=ctr&&!lid&&(!source.equals(DexDsLcd.ID)||DexDsLcd.wide)?.1f:0;
        float x=(ctr&&lid?5.625f:4.5f)/16,h=3.375f/16,y=lid?CENTER:-CENTER,v=lid?0:.5f;
        buf.vertex(pose,-x,y-h,LCD).color(-1).texture(margin,v+.5f).light(light);
        buf.vertex(pose,x,y-h,LCD).color(-1).texture(1-margin,v+.5f).light(light);
        buf.vertex(pose,x,y+h,LCD).color(-1).texture(1-margin,v).light(light);
        buf.vertex(pose,-x,y+h,LCD).color(-1).texture(margin,v).light(light);
    }
}
