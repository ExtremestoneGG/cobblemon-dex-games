package io.github.extremestonegg.cobbleverse;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.math.MatrixStack;
import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import io.github.extremestonegg.cobbleverse.mixin.MouseAccess;
import static org.lwjgl.glfw.GLFW.*;

final class DsScreen extends Screen {
    private final DsView view;
    private final DirectionPad keys=new DirectionPad();
    private boolean entered,hud,drag,focused;
    private int mouse,shifts;
    private long opened=-1;
    private final Matrix4f inverse=new Matrix4f();
    private final Vector4f a=new Vector4f(),b=new Vector4f();
    private boolean mapped,hidden;
    private double px,py;
    private Perspective perspective;
    boolean portable(){return view.portable;}
    void project(MatrixStack m,float t){
        inverse.set(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix())
                .mul(m.peek().getPositionMatrix()).invert();
        mapped=t>.82f;
    }
    private int hit(){
        if(!portable())return view.hit(client,false);
        if(!mapped || width==0 || height==0)return DsView.OUTSIDE;
        float u=(float)(2*px/width-1),v=(float)(1-2*py/height);
        inverse.transform(a.set(u,v,-1,1));inverse.transform(b.set(u,v,1,1));
        a.div(a.w);b.div(b.w);
        if(Math.abs(b.z-a.z)<.0001f)return DsView.OUTSIDE;
        a.lerp(b,(DexDsRenderer.LCD-a.z)/(b.z-a.z));
        double x=128+a.x*4096/9,y=96-(a.y+DexDsRenderer.CENTER)*3072/6.75;
        if(x<0 || x>=256 || y<0 || y>=192)return DsView.OUTSIDE;
        return ((int)y<<8)|(int)x;
    }
    @Override public void mouseMoved(double x,double y){px=x;py=y;}
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
        if(portable()){px=x;py=y;submit();return true;}
        return false;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if(portable())DexDsRenderer.adjust(vertical,shifts!=0 || hasShiftDown());
        return true;
    }
    DsScreen(DsView view){super(Text.literal(view.session.title()));this.view=view;}
    @Override protected void init(){
        if(entered)return;
        entered=true;focused=client.isWindowFocused();
        hud=client.options.hudHidden;
        client.options.hudHidden=true;
        if(portable()){
            px=client.mouse.getX()*width/client.getWindow().getWidth();
            py=client.mouse.getY()*height/client.getWindow().getHeight();
            perspective=client.options.getPerspective();
            client.options.setPerspective(Perspective.FIRST_PERSON);
            DexDsRenderer.setOpen(true);
        }
        look();
    }
    private void look(){
        if(!client.isWindowFocused())return;
        if(!portable() && client.mouse.isCursorLocked())return;
        var w=client.getWindow();
        if(glfwGetWindowAttrib(w.getHandle(),GLFW_VISIBLE)==0 || glfwGetWindowAttrib(w.getHandle(),GLFW_FOCUSED)==0)return;
        if(portable()){
            if(client.mouse.isCursorLocked())client.mouse.unlockCursor();
            if(!hidden){glfwSetInputMode(w.getHandle(),GLFW_CURSOR,GLFW_CURSOR_HIDDEN);hidden=true;}
            return;
        }
        InputUtil.setCursorParameters(w.getHandle(),GLFW_CURSOR_DISABLED,w.getWidth()/2.,w.getHeight()/2.);
        client.mouse.setResolutionChanged();
        ((MouseAccess)client.mouse).cobblegames$setLooking(true);
    }
    @Override public boolean shouldPause(){return false;}
    @Override public void tick(){
        if(client.player==null || !client.player.isAlive() || DsView.current!=view || (portable() && !client.player.getMainHandStack().isOf(view.session.device())))close();
        else look();
    }
    private int actions(){return (mouse&2)|((mouse&5)!=0?1:0);}
    private void submit(){
        int target=drag?hit():-1;
        view.session.input(keys.value()|actions(),target>=0?target:-1);
    }
    @Override public void render(DrawContext c,int mx,int my,float tick){
        if(focused && !client.isWindowFocused()){keys.clear();mouse=shifts=0;drag=false;}
        focused=client.isWindowFocused();
        submit();
        if(!view.session.ready() || view.session.bridge.get(DsBridge.SEQ)==0){
            return;
        }
        if(opened<0)opened=System.nanoTime();
        int hit=hit(),cx=portable()?(int)Math.round(px):width/2,cy=portable()?(int)Math.round(py):height/2;
        long age=(System.nanoTime()-opened)/1000000;
        ControlHints.ds(c,textRenderer,width,height,keys.value()|actions(),age,hit>=0,drag,portable(),shifts!=0);
        if(hit==DsView.OUTSIDE && !portable())ControlHints.crosshair(c);
        else if(hit>=0 || portable())ControlHints.pointer(c,cx,cy,drag && hit>=0);
    }
    private int button(int k){
        if(portable() && k==GLFW_KEY_TAB)return 4;
        return switch(k){
            case GLFW_KEY_E->1024;
            case GLFW_KEY_Q->2048;
            case GLFW_KEY_1,GLFW_KEY_KP_1->512;
            case GLFW_KEY_3,GLFW_KEY_KP_3->256;
            default->EmeraldScreen.button(k);
        };
    }
    private boolean zDown;
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW_KEY_Z){
            if(!zDown){
                var bridge=view.session.bridge;
                boolean fast=bridge.get(DsBridge.SPEED)!=2;
                bridge.set(DsBridge.SPEED,fast?2:1);
                CampaignNotice.show(fast?"Velocidade 2× • áudio pausado":"Velocidade 1×");
            }
            zDown=true;return true;
        }
        if(key==GLFW_KEY_ESCAPE){
            if(portable())CobbleverseClient.returnToConsole(client,view.session.device());
            else close();
            return true;
        }
        if(portable() && (key==GLFW_KEY_LEFT_SHIFT || key==GLFW_KEY_RIGHT_SHIFT)){
            shifts|=key==GLFW_KEY_LEFT_SHIFT?1:2;
            return true;
        }
        keys.press(key,button(key));submit();return true;
    }
    @Override public boolean keyReleased(int key,int scan,int mods){
        if(key==GLFW_KEY_Z){zDown=false;return true;}
        if(key==GLFW_KEY_LEFT_SHIFT)shifts&=~1;
        if(key==GLFW_KEY_RIGHT_SHIFT)shifts&=~2;
        keys.release(key);submit();return true;
    }
    @Override public boolean mouseClicked(double x,double y,int which){
        px=x;py=y;
        if(which==0 && hit()>=0)drag=true;
        else if(which==0 || which==1 || (which==2 && hit()>=0))mouse|=1<<which;
        submit();return true;
    }
    @Override public boolean mouseReleased(double x,double y,int which){
        if(which==0)drag=false;
        if(which>=0 && which<=2)mouse&=~(1<<which);
        submit();return true;
    }
    @Override public void removed(){
        if(perspective!=null){
            if(hidden)glfwSetInputMode(client.getWindow().getHandle(),GLFW_CURSOR,GLFW_CURSOR_NORMAL);
            client.options.setPerspective(perspective);
            DexDsRenderer.setOpen(false);
        }
        view.release();
        if(entered){
            client.options.hudHidden=hud;
            if(client.mouse.isCursorLocked())client.mouse.unlockCursor();
        }
    }
}
