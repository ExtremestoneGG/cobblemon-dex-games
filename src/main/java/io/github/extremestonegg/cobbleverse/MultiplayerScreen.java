package io.github.extremestonegg.cobbleverse;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import static io.github.extremestonegg.cobbleverse.LinkRoom.*;
import static org.lwjgl.glfw.GLFW.*;

/** This local overlay never enters a game texture, server chat, stream or emulator input. */
final class MultiplayerScreen extends Screen {
    private static final int INK=0xff102c38,MUTED=0xff9abac6,WHITE=0xfff2f9ff,MINT=0xff88dfc1;
    private final MultiplayerClient pairing;
    private final GameProfile game;
    private final boolean handheld;
    private String digits="",feedback="";
    private int x,y;
    private ButtonWidget primary,secondary;

    MultiplayerScreen(MultiplayerClient pairing,GameProfile game,boolean handheld){
        super(Text.literal("Parear consoles"));
        this.pairing=pairing;this.game=game;this.handheld=handheld;
    }

    @Override public boolean shouldPause(){return false;}
    @Override public void close(){pairing.resume(client,handheld);}
    @Override public void tick(){if(!pairing.running(client))client.setScreen(null);}
    private ButtonWidget button(String label,int left,int top,int w,Runnable action){
        return addDrawableChild(ButtonWidget.builder(Text.literal(label),b->action.run())
                .dimensions(left,top,w,20).build());
    }
    @Override protected void init(){
        x=(width-266)/2;y=(height-172)/2;
        primary=button("Criar PIN",x+12,y+97,118,this::primary);
        secondary=button("Usar PIN",x+136,y+97,118,this::secondary);
        button("Voltar ao jogo",x+12,y+122,242,this::close);
        refresh();
    }
    void changed(State state){
        digits="";
        feedback=switch(state){
            case INVALID -> "Confira o PIN e a edição dos dois jogos.";
            case SLOW -> "Aguarde um pouco antes de tentar de novo.";
            case CLOSED -> "Pareamento encerrado.";
            case EXPIRED -> "Convite ou pareamento expirado.";
            default -> "";
        };
        refresh();
    }
    private void refresh(){
        if(primary==null)return;
        var current=pairing.state;
        boolean invite=current!=null && current.state()==State.REQUEST;
        primary.visible=current==null || invite;
        primary.active=!pairing.pending;
        primary.setMessage(Text.literal(invite?"Aceitar":"Criar PIN"));
        secondary.setX(x+(primary.visible?136:12));
        secondary.setWidth(primary.visible?118:242);
        secondary.active=!pairing.pending && (current!=null || digits.length()==6);
        secondary.setMessage(Text.literal(current==null?"Usar PIN":switch(current.state()){
            case REQUEST -> "Recusar";
            case PAIRED -> "Desconectar";
            default -> "Cancelar";
        }));
    }
    private void primary(){
        if(pairing.state==null)pairing.send(Action.CREATE,0);
        else if(pairing.state.state()==State.REQUEST)pairing.send(Action.ACCEPT,0);
    }
    private void secondary(){
        if(pairing.state!=null)pairing.send(Action.LEAVE,0);
        else if(digits.length()==6)pairing.send(Action.JOIN,Integer.parseInt(digits));
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW_KEY_ESCAPE){close();return true;}
        if(pairing.state==null&&!pairing.pending){
            int digit=key>=GLFW_KEY_0&&key<=GLFW_KEY_9?key-GLFW_KEY_0:
                    key>=GLFW_KEY_KP_0&&key<=GLFW_KEY_KP_9?key-GLFW_KEY_KP_0:-1;
            if(digit>=0||key==GLFW_KEY_BACKSPACE){
                if(digit>=0){if(digits.length()<6)digits+=digit;}
                else if(!digits.isEmpty())digits=digits.substring(0,digits.length()-1);
                feedback="";refresh();return true;
            }
            if((key==GLFW_KEY_ENTER||key==GLFW_KEY_KP_ENTER)&&digits.length()==6){
                secondary();return true;
            }
        }
        return super.keyPressed(key,scan,mods);
    }
    private void line(DrawContext c,String text,int top,int color){
        String fit=textRenderer.trimToWidth(text,246);
        c.drawText(textRenderer,fit,x+133-textRenderer.getWidth(fit)/2,y+top,color,false);
    }
    @Override public void renderBackground(DrawContext c,int mx,int my,float delta){
        // The game may be running behind this overlay. Do not include the HUD in its pixels.
        c.fill(0,0,width,height,0xaa07171f);
        c.fill(x,y,x+266,y+172,INK);c.fill(x,y,x+266,y+2,MINT);
        c.drawText(textRenderer,"PAREAR  /  "+game.title(),x+12,y+11,WHITE,false);
        c.drawText(textRenderer,"ALT + L",x+254-textRenderer.getWidth("ALT + L"),y+11,MINT,false);
        c.fill(x+12,y+27,x+254,y+28,0xff2b505c);
        var current=pairing.state;
        if(current==null||current.state()==State.INVITE){
            boolean host=current!=null;
            line(c,host?"Passe o PIN ao seu amigo em particular":"Crie seu PIN ou digite o do seu amigo",35,WHITE);
            String number=host?Integer.toString(current.pin()):digits;
            for(int i=0;i<6;i++){
                int left=x+61+24*i;
                c.fill(left,y+50,left+20,y+73,0xff213f4d);
                boolean filled=i<number.length();
                if(filled)c.drawText(textRenderer,number.substring(i,i+1),left+7,y+58,WHITE,false);
                if(!host&&number.length()==i)c.fill(left,y+71,left+20,y+73,MINT);
            }
            line(c,pairing.pending?"Aguardando o servidor…":!feedback.isEmpty()?feedback:
                    host?"PIN válido por mais "+pairing.secondsLeft()+" s":"Os dois precisam estar na mesma edição.",81,MUTED);
        }else{
            line(c,switch(current.state()){
                case REQUEST -> "Aceitar pedido de pareamento?";
                case WAITING -> "Aguardando confirmação";
                case PAIRED -> "Consoles pareados";
                default -> "";
            },38,WHITE);
            c.fill(x+12,y+52,x+254,y+75,0xff213f4d);
            line(c,current.peer(),60,MINT);
            line(c,current.state()==State.PAIRED?"A projeção pública está desligada.":"O pedido expira em "+pairing.secondsLeft()+" s.",81,MUTED);
        }
        line(c,"Teste de conexão • batalha indisponível",153,MUTED);
        if(primary.active==pairing.pending)refresh();
    }
}
