package io.github.extremestonegg.cobbleverse;

import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;

import static io.github.extremestonegg.cobbleverse.MultiplayerServer.*;
import static io.github.extremestonegg.cobbleverse.LinkRoom.*;
import static org.lwjgl.glfw.GLFW.*;

/** A room is attached to this live emulator instance, not just a cartridge name. */
final class MultiplayerClient {
    private final Supplier<EmeraldSession> gba;
    private Object source;
    private GameProfile game;
    private long pulse,timeout,expires;
    Reply state;
    boolean pending;

    private MultiplayerClient(Supplier<EmeraldSession> gba){this.gba=gba;}
    static void register(Supplier<EmeraldSession> gba){
        var link=new MultiplayerClient(gba);
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->{
            if(!(screen instanceof EmeraldScreen || screen instanceof DsScreen))return;
            ScreenKeyboardEvents.allowKeyPress(screen).register((s,key,scan,mods)->{
                int chord=mods&(GLFW_MOD_ALT|GLFW_MOD_CONTROL|GLFW_MOD_SHIFT|GLFW_MOD_SUPER);
                if(key!=GLFW_KEY_L || chord!=GLFW_MOD_ALT)return true;
                if(mc.currentScreen==screen && mc.player!=null && mc.player.isAlive() && !mc.player.isSpectator())
                    link.open(mc);
                return false;
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(Reply.ID,(reply,ctx)->link.receive(ctx.client(),reply));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc)->link.reset());
        ClientTickEvents.END_CLIENT_TICK.register(link::tick);
    }
    private void open(MinecraftClient mc){
        if(!ClientPlayNetworking.canSend(Request.ID)){
            CampaignNotice.show("Este servidor ainda não oferece o pareamento do Dex Games.");return;
        }
        Object current=mc.currentScreen instanceof DsScreen?DsView.current:gba.get();
        if(current==null)return;
        if(source!=current){
            leave();
            source=current;
            if(current instanceof DsView view)
                game=view.session.ctr==null?view.session.profile:GameProfile.of(view.session.ctr);
            else game=((EmeraldSession)current).profile;
        }
        if(!running(mc))return;
        var handheld=current instanceof DsView v?v.portable:((EmeraldSession)current).handheld;
        mc.setScreen(new MultiplayerScreen(this,game,handheld));
    }
    boolean running(MinecraftClient mc){
        if(mc.player==null||mc.world==null||mc.player.isSpectator()||!mc.player.isAlive())return false;
        if(source instanceof DsView v)return v==DsView.current&&v.session.live()&&v.session.ready();
        return source instanceof EmeraldSession g && g==gba.get()&&g.isAlive()&&!g.stopped()&&g.error==null;
    }
    void resume(MinecraftClient mc,boolean handheld){
        if(running(mc)){
            if(source instanceof DsView view){
                if(handheld && mc.player.getMainHandStack().isOf(view.session.device())){view.project(mc,true);return;}
                if(view.visible()){view.control(mc);return;}
            }else if(source instanceof EmeraldSession g){
                if(handheld && mc.player.getMainHandStack().isOf(Dexboy.ITEM)){CobbleverseClient.show(mc,g,true);return;}
                if(ViewerClient.visible()){ViewerClient.resume(mc);return;}
            }
        }
        mc.setScreen(null);
    }
    int secondsLeft(){
        return (int)Math.max(0,(expires-Util.getMeasuringTimeMs()+999)/1000);
    }
    private void reset(){state=null;pending=false;source=null;game=null;pulse=timeout=expires=0;}
    private void leave(){
        if(state!=null&&state.room()!=0&&ClientPlayNetworking.canSend(Request.ID))
            ClientPlayNetworking.send(new Request(Action.LEAVE,state.game(),0,state.room()));
        reset();
    }
    private void tick(MinecraftClient mc){
        if(source==null)return;
        if(mc.getNetworkHandler()==null){reset();return;}
        if(!running(mc)){leave();return;}
        long now=Util.getMeasuringTimeMs();
        if(pending && now>=timeout){
            pending=false;
            CampaignNotice.show("O servidor demorou para responder ao pareamento.");
        }
        if(state!=null && state.state()==State.PAIRED && now>=pulse && ClientPlayNetworking.canSend(Request.ID)){
            pulse=now+10_000;
            ClientPlayNetworking.send(new Request(Action.PULSE,state.game(),0,state.room()));
        }
        if(state==null && !pending && !(mc.currentScreen instanceof MultiplayerScreen))reset();
    }
    void send(Action action,int pin){
        if(pending||game==null||!ClientPlayNetworking.canSend(Request.ID))return;
        long room=state==null?0:state.room();
        pending=true;timeout=Util.getMeasuringTimeMs()+8000;
        ClientPlayNetworking.send(new Request(action,game.name(),pin,room));
    }
    private void receive(MinecraftClient mc,Reply message){
        boolean initial=message.state()==State.INVITE||message.state()==State.WAITING;
        if(!running(mc)||!game.name().equals(message.game())||initial&&!pending){
            if(initial&&ClientPlayNetworking.canSend(Request.ID))
                ClientPlayNetworking.send(new Request(Action.LEAVE,message.game(),0,message.room()));
            return;
        }
        if(!initial && message.room()!=0 && (state==null||message.room()!=state.room()))return;
        pending=false;
        state=message;
        expires=Util.getMeasuringTimeMs()+(state.state()==State.INVITE?INVITE_MS:REQUEST_MS);
        pulse=Util.getMeasuringTimeMs()+10_000;
        if(message.state()==State.CLOSED||message.state()==State.EXPIRED||
                message.state()==State.INVALID||message.state()==State.SLOW)
            state=null;
        if(mc.currentScreen instanceof MultiplayerScreen screen)screen.changed(message.state());
        else CampaignNotice.show(switch(message.state()){
            case REQUEST->"Pedido recebido. Use Alt + L para conferir.";
            case PAIRED->"Pareamento confirmado. Batalha ainda indisponível.";
            case EXPIRED->"O convite ou pareamento expirou.";
            case CLOSED->"Pareamento encerrado.";
            case INVALID,SLOW->"Não foi possível parear. Use Alt + L para tentar de novo.";
            default->"Abra Alt + L para acompanhar o convite.";
        });
    }
}
