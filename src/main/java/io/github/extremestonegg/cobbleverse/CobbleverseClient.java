package io.github.extremestonegg.cobbleverse;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public final class CobbleverseClient implements ClientModInitializer {
    static final Logger LOG = LoggerFactory.getLogger("CobbleGames");
    private static final Path ROOT = dataDirectory(FabricLoader.getInstance().getGameDir());
    private static volatile EmeraldSession session;
    private static EmeraldLink link;
    static EmeraldLink dexLink(GameProfile game){
        if(game==null || link==null || link.profile!=game || link.catalog()==null)return null;
        if(game.ctr!=null)return ds!=null && ds.ctr==game.ctr && ds.live()?link:null;
        if(game.ds())return ds!=null && ds.profile==game && ds.live()?link:null;
        return session!=null && session.profile==game && session.isAlive() && !session.stopped()?link:null;
    }
    private static boolean inspecting;
    static volatile boolean switching;

    private static Path dataDirectory(Path gameDir) {
        // Keep existing installations on their original data and checkpoint path.
        Path legacy = gameDir.resolve("cobbleverse");
        return Files.isDirectory(legacy) ? legacy : gameDir.resolve("cobblegames");
    }

    @Override public void onInitializeClient() {
        EngineSettings.load(ROOT);
        ProjectionRenderer.register();
        ViewerClient.register();
        DsView.register();
        MultiplayerClient.register(() -> switching ? null : session);
        LibraryScreen.register(ROOT);
        BagClient.register(ROOT);
        DexDsRenderer.register();
        net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry.ITEM.register(
                (stack,index)->index==1?Dexboy.caseColor(stack):-1,Dexboy.ITEM,Dexboy.DS,Dexboy.CTR);
        CampaignNotice.register();
        DexScanner.register();
        FrameMonitor.register(ROOT);
        ClientPlayConnectionEvents.JOIN.register((handler,sender,client)->{
            if(client.player!=null && client.getServer()!=null){
                var server=client.getServer();
                var id=client.player.getUuid();
                server.execute(()->{
                    var p=server.getPlayerManager().getPlayer(id);
                    if(p==null || !server.isHost(p.getGameProfile()))return;
                    Dexboy.supply(p);
                    var current=CampaignStorage.selected(p);
                    client.execute(()->{
                        if(client.getServer()!=server || client.player==null || link!=null)return;
                        if(current.ctr!=null)lastCtr=current.ctr;
                        else if(current.ds())lastDs=current;
                        link=new EmeraldLink(ROOT,client,current);
                        link.join();
                        if(current.ds() && Files.isRegularFile(ROOT.resolve("roms").resolve(current.fileName))){
                            var folder=DsCore.directory(ROOT,id,current);
                            if(Files.isRegularFile(folder.resolve("current.cv"))||Files.isRegularFile(folder.resolve("backup.cv")))
                                startDs(client,false,current,true);
                        }
                    });
                });
            }
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc->{
            // A paused integrated server cannot settle the party. Wait until the player leaves settings.
            var pending=DsView.current;
            if(pending!=null && pending.restartPending && !switching && mc.currentScreen==null
                    && mc.world!=null && mc.player!=null && !mc.isPaused() && pending.session==ds && ds.live()){
                pending.restartPending=false;
                startDual(mc,false,ds.profile,ds.ctr,true,pending);
            }
            if(link==null || mc.player==null)return;
            var data=com.cobblemon.mod.common.client.CobblemonClient.INSTANCE.getClientPlayerData();
            if(data!=null && data.getPromptStarter())data.setPromptStarter(false);
        });
        // Only select a tab after Cobblemon itself has opened a PC. Never open a PC remotely.
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->{
            if(!(screen instanceof com.cobblemon.mod.common.client.gui.pc.PCGUI gui)
                    || mc.getServer()==null || mc.player==null)return;
            var srv=mc.getServer();
            var id=mc.player.getUuid();
            var pc=gui.getPc().getUuid();
            var themes=new java.util.HashMap<Integer,GameProfile>();
            var wallpapers=new java.util.HashMap<Integer,net.minecraft.util.Identifier>();
            srv.execute(()->{
                var player=srv.getPlayerManager().getPlayer(id);
                if(player==null || !srv.isHost(player.getGameProfile()))return;
                var snapshot=CampaignStorage.themes(player,pc);
                mc.execute(()->{
                    if(mc.getServer()!=srv || mc.currentScreen!=gui)return;
                    var boxes=gui.getPc().getBoxes();
                    snapshot.forEach((page,game)->{
                        if(page<0||page>=boxes.size())return;
                        var texture=net.minecraft.util.Identifier.of("cobblegames","textures/gui/pc/wallpaper/campaign/"
                                +game.title().toLowerCase(java.util.Locale.ROOT)+".png");
                        themes.put(page,game);wallpapers.put(page,texture);
                        boxes.get(page).setWallpaper(texture);
                    });
                    if(link!=null && themes.get(link.page())==link.profile)gui.getStorage().setBox(link.page());
                });
            });
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.beforeRender(gui).register((s,ctx,x,y,t)->{
                int page=gui.getStorage().getBox();
                var image=wallpapers.get(page);
                if(image!=null && page<gui.getPc().getBoxes().size()){
                    var box=gui.getPc().getBoxes().get(page);
                    if(!image.equals(box.getWallpaper()))box.setWallpaper(image);
                }
            });
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(gui).register((screenView,ctx,x,y,t)->{
                var storage=gui.getStorage();
                var profile=themes.get(storage.getBox());
                if(profile==null)return;
                for(int dx:new int[]{52,121}){
                    int cx=storage.getX()+dx,cy=storage.getY()-8;
                    for(int row=-4;row<=4;row++){
                        int r=4-Math.abs(row);
                        ctx.fill(cx-r,cy+row,cx+r+1,cy+row+1,0xff133c37);
                        if(r>0)ctx.fill(cx-r+1,cy+row,cx+r,cy+row+1,row<=0?profile.tint():0xff000000|((profile.tint()&0xfefefe)>>>1));
                        if(r>1)ctx.fill(cx-r+1,cy+row,cx,cy+row+1,0xffdefcc2);
                    }
                }
            });
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            var main = dispatcher.register(literal("cobblegames")
                    .then(literal("menu").executes(ctx -> {
                        var mc = ctx.getSource().getClient();
                        mc.send(() -> menu(mc));
                        return 1;
                    }))
                    .then(literal("status").executes(ctx -> status(ctx.getSource().getClient())))
                    .then(literal("fechar").executes(ctx -> stop(ctx.getSource().getClient()))));
            dispatcher.register(literal("cobbleverse").redirect(main));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if(link!=null)link.close();
            link=null;
            ViewerClient.clear();
            stopDs(client);
            EmeraldSession active = session;
            if (active != null) active.stop();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            EmeraldSession active = session;
            if (active != null) active.shutdown();
            if(ds!=null)ds.shutdown();
            DexDsLcd.clear();
        });
    }

    private static int status(MinecraftClient client) {
        if (inspecting) return 0;
        inspecting = true;
        var player = client.player;
        Thread.ofPlatform().daemon().name("CobbleGames-profiles").start(() -> {
            var lines = new ArrayList<String>();
            try {
                var roms = Files.createDirectories(ROOT.resolve("roms"));
                String version=FabricLoader.getInstance().getModContainer("cobblegames").orElseThrow()
                        .getMetadata().getVersion().getFriendlyString();
                lines.add("Dex Games "+version+" | N • DS | Boxes no PC físico");
                var active = session;
                if (active != null && active.isAlive())
                    lines.add(active.profile.title()+" ativo • quadro " + active.frame + " • /cobblegames fechar");
                if (NativeBridge.load()) {
                    lines.add("Rust JNI ABI " + NativeBridge.abiVersion());
                    for (GameProfile profile : GameProfile.CARTRIDGES) {
                        try {
                            var description = profile.describe(roms);
                            String result = NativeBridge.inspect(roms.resolve(profile.fileName).toAbsolutePath().toString());
                            if (result == null || !result.startsWith(profile.code)) throw new IOException("JNI divergente");
                            lines.add(description);
                        } catch (IOException ex) { lines.add(profile.fileName + " | " + ex.getMessage()); }
                    }
                } else lines.add("Falha JNI | " + NativeBridge.error());
            } catch (Exception | LinkageError ex) { lines.add(ex.toString()); }
            client.execute(() -> {
                inspecting = false;
                if (player != null && player == client.player)
                    lines.forEach(line -> player.sendMessage(Text.literal(line), false));
            });
        });
        return 1;
    }

    static Path localRoot(){return ROOT;}
    public static boolean scanning(){return DexScanner.active();}
    static void openDex(MinecraftClient mc,int species){
        if(mc.player==null||mc.world==null||switching)return;
        var game=link==null?null:link.profile;
        if(dexLink(game)==null){
            CampaignNotice.show("Abra um jogo para consultar a Pokédex da campanha.");return;
        }
        var item=game.ctr!=null?Dexboy.CTR:game.ds()?Dexboy.DS:Dexboy.ITEM;
        var inv=mc.player.getInventory();
        if(!mc.player.getMainHandStack().isOf(item)){
            int i=0;while(i<9&&!inv.getStack(i).isOf(item))i++;
            if(i==9){CampaignNotice.show("Coloque o "+(game.ctr!=null?"Dex3DS":game.ds()?"DexDS":"DexBoy")+" na barra rápida.");return;}
            inv.selectedSlot=i;
        }
        if(game.ctr!=null){
            var handheld=new CtrMenu(ROOT,mc.player.getUuid(),game.ctr);
            mc.setScreen(handheld);handheld.access(false);return;
        }
        if(!game.ds())DexboyRenderer.raise();
        DeviceMenu menu=game.ds()?new DexDsMenu(ROOT,mc.player.getUuid(),game)
                :new CampaignScreen(ROOT,mc.player.getUuid(),game,ViewerClient.visible());
        mc.setScreen(menu);menu.browse(species);
    }
    public static boolean campaignKey(MinecraftClient mc,int key,int scan,boolean pressed){
        if(DexScanner.key(mc,key,pressed))return true;
        if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_P && mc.currentScreen==null && mc.player!=null && mc.world!=null
                && mc.getOverlay()==null && mc.player.getMainHandStack().isOf(Dexboy.CTR)){
            if(pressed){
                var menu=new CtrMenu(ROOT,mc.player.getUuid(),lastCtr);
                mc.setScreen(menu);menu.access(false);
            }
            return true;
        }
        if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_P && mc.currentScreen==null &&
                mc.player!=null && mc.world!=null && mc.getOverlay()==null && link!=null && dexLink(link.profile)!=null){
            if(pressed)openDex(mc,0);
            return true;
        }
        if(key!=org.lwjgl.glfw.GLFW.GLFW_KEY_N || mc.player==null || !mc.player.isAlive()
                || mc.world==null || mc.getOverlay()!=null || (mc.currentScreen!=null
                && !(mc.currentScreen instanceof CampaignScreen) && !(mc.currentScreen instanceof EmeraldScreen)
                && !(mc.currentScreen instanceof DsScreen)))return false;
        if(pressed && !switching){
            if(mc.currentScreen instanceof DsScreen current){current.close();if(DsView.current!=null)DsView.current.retract();}
            else {
                var inventory=mc.player.getInventory();
                if(!mc.player.getMainHandStack().isOf(Dexboy.DS))for(int i=0;i<9;i++){
                    if(inventory.getStack(i).isOf(Dexboy.DS)){inventory.selectedSlot=i;break;}
                }
                openDs(mc,false);
            }
        }
        return true;
    }

    private static volatile DsSession ds;
    static BagPort bagPort(GameProfile game){
        if(switching)return null;
        var active=session;
        if(active!=null&&game==active.profile&&active.isAlive()&&!active.stopped())return active.bagQueue;
        var d=ds;
        if(d!=null&&d.live()&&(d.ctr==null?d.profile:GameProfile.of(d.ctr))==game)
            return new BagWire(d.bridge,d::live);
        return null;
    }
    private static CtrGame lastCtr=CtrGame.OMEGA;
    static void returnToConsole(MinecraftClient mc,net.minecraft.item.Item device){
        if(mc.player==null||mc.world==null||!mc.player.getMainHandStack().isOf(device)){
            mc.setScreen(null);return;
        }
        var owner=mc.player.getUuid();
        if(device==Dexboy.CTR)mc.setScreen(new CtrMenu(ROOT,owner,lastCtr));
        else if(device==Dexboy.DS)mc.setScreen(new DexDsMenu(ROOT,owner,lastDs));
        else{
            mc.setScreen(new CampaignScreen(ROOT,owner,session==null?null:session.profile,false));
            DexboyRenderer.raise();
        }
    }
    private static GameProfile lastDs=GameProfile.BLACK;
    static void openDs(MinecraftClient mc,boolean handheld){
        openDs(mc,handheld,lastDs);
    }
    static void openDs(MinecraftClient mc,boolean handheld,GameProfile game){
        startDs(mc,handheld,game,false);
    }
    private static void startDs(MinecraftClient mc,boolean handheld,GameProfile game,boolean hidden){
        startDual(mc,handheld,game,null,hidden);
    }
    static void openCtr(MinecraftClient mc,boolean handheld,CtrGame ctr){
        startDual(mc,handheld,null,ctr,false);
    }
    private static void startDual(MinecraftClient mc,boolean handheld,GameProfile game,CtrGame ctr,boolean hidden){
        startDual(mc,handheld,game,ctr,hidden,null);
    }
    private static void startDual(MinecraftClient mc,boolean handheld,GameProfile game,CtrGame ctr,boolean hidden,DsView restarting){
        if(switching || mc.player==null || (ctr==null&&(game==null||!game.ds())))return;
        var device=ctr!=null?Dexboy.CTR:Dexboy.DS;
        String title=ctr==null?game.title():ctr.title;
        if(ctr!=null&&!ctr.installed(ROOT)){CampaignNotice.show("Cartucho ou motor de 3DS ausente.");return;}
        if(ctr==null&&!Files.isRegularFile(ROOT.resolve("roms").resolve(game.fileName))){
            CampaignNotice.show("Adicione "+title+" em Meus jogos.");
            return;
        }
        boolean restart=restarting!=null || (DsView.current!=null && DsView.current.restartPending);
        if(!restart && DsView.current!=null && DsView.current.session.profile==game && DsView.current.session.ctr==ctr && DsView.current.session.live()){
            if(!hidden){
                if(link!=null)link.released();
                DsView.current.project(mc,handheld);
            }
            return;
        }
        var world=mc.world;
        var id=mc.player.getUuid();
        var previous=session;
        var old=ds;
        var oldLink=link;
        var server=mc.getServer();
        var campaign=ctr==null?game:GameProfile.of(ctr);
        boolean linked=ctr==null?game.linked():ctr.hasLink(ROOT);
        var nextLink=server==null||!linked?null:new EmeraldLink(ROOT,mc,campaign);
        var loading=new ConsoleTransition(title,old!=null&&old.live()?old.title():previous!=null&&previous.isAlive()?previous.profile.title():null,true,ctr!=null);
        switching=true;
        ViewerClient.hide(mc);
        if(!hidden){
            if(mc.player.getMainHandStack().isOf(device))mc.setScreen(loading);
            else if(mc.currentScreen!=null)mc.currentScreen.close();
        }
        Thread.ofPlatform().daemon().name("CobbleGames-DS-start").start(()->{
            DsSession starting=null;
            try{
                if(server!=null)server.submit(()->{
                    var player=server.getPlayerManager().getPlayer(id);
                    if(player==null)throw new IllegalStateException("Mundo fechado.");
                    CampaignStorage.checkSwitch(player,linked?campaign:null);
                }).join();
                if(previous!=null && previous.isAlive()){loading.stage=1;previous.shutdown();}
                if(previous!=null && (previous.isAlive() || previous.error!=null))
                    throw new IOException("A campanha anterior ainda precisa confirmar o progresso.");
                if(old!=null){
                    if(old.live()&&oldLink!=null&&oldLink.profile==(old.ctr==null?old.profile:GameProfile.of(old.ctr)))oldLink.settle();
                    if(loading.stage!=2)loading.stage=1;
                    mc.submit(()->{
                        if(ds!=old || mc.world!=world)throw new IllegalStateException("Mundo fechado.");
                        if(oldLink!=null)oldLink.close();
                        stopDs(mc);ds=null;
                    }).join();
                    if(!old.shutdown()&&!old.exited())throw new IOException("O DS ainda não encerrou a sessão anterior.");
                    if(old.bridge.get(DsBridge.STATE)!=3 && (restart||old.profile!=game||old.ctr!=ctr) && loading.stage==1)
                        throw new IOException("A partida anterior não confirmou a gravação.");
                }
                loading.stage=2;
                starting=new DsSession(ROOT,id,game,ctr,true);
                var next=starting;
                long limit=System.nanoTime()+(ctr==null?45_000_000_000L:240_000_000_000L);
                while(next.live()&&!next.ready()&&System.nanoTime()<limit)Thread.sleep(30);
                if(!next.live()||!next.ready())throw new IOException("Não foi possível abrir "+title+".");
                loading.stage=3;
                if(nextLink!=null){
                    if(mc.getServer()!=server)throw new IOException("Mundo fechado.");
                    nextLink.follow(next);
                    long deadline=System.nanoTime()+15_000_000_000L;
                    while(next.live()&&!nextLink.attached.isDone()&&System.nanoTime()<deadline)Thread.sleep(20);
                    if(!next.live()||!nextLink.attached.isDone())throw new IOException("O DS não confirmou a equipe.");
                    nextLink.attached.join();
                }
                mc.execute(()->{
                    switching=false;
                    if(mc.world!=world || mc.player==null || !mc.player.getUuid().equals(id)){
                        if(nextLink!=null)nextLink.close();
                        next.stop();return;
                    }
                    ds=next;
                    if(ctr==null)lastDs=game;else lastCtr=ctr;
                    session=null;
                    if(link!=null)link.close();
                    link=nextLink;
                    DsView.current=new DsView(next);
                    if(restarting!=null)DsView.current.restoreProjection(restarting);
                    if(!hidden && (mc.currentScreen==loading || mc.currentScreen==null && !mc.player.getMainHandStack().isOf(device)))
                        DsView.current.project(mc,handheld);
                    LOG.info("CobbleGames {} | {} | vínculo {}",title,hidden?"DS em segundo plano":"duas telas locais",nextLink!=null);
                });
            }catch(Exception | LinkageError e){
                if(nextLink!=null)nextLink.close();
                if(starting!=null)starting.shutdown();
                LOG.error("Falha na troca para {}",title,e);
                mc.execute(()->{
                    switching=false;
                    if(mc.world!=world)return;
                    if(mc.currentScreen==loading)returnToConsole(mc,device);
                    var cause=e instanceof java.util.concurrent.CompletionException?e.getCause():e;
                    CampaignNotice.show(cause instanceof IllegalStateException?cause.getMessage():
                            cause instanceof java.util.concurrent.TimeoutException?"Aguarde o mapa livre para trocar de jogo.":
                            "Troca interrompida. Confira o registro do DS.");
                });
            }
        });
    }
    static void stopDs(MinecraftClient mc){
        if(mc.currentScreen instanceof DsScreen screen)screen.close();
        if(DsView.current!=null){DsView.current.releaseTexture();DsView.current=null;}
        if(ds!=null)ds.stop();
    }

    private static boolean equip(MinecraftClient mc){
        if(mc.player==null)return false;
        if(mc.player.getMainHandStack().isOf(Dexboy.ITEM))return true;
        var inv=mc.player.getInventory();
        for(int i=0;i<9;i++)if(inv.getStack(i).isOf(Dexboy.ITEM)){
            inv.selectedSlot=i;return true;
        }
        CampaignNotice.show("Coloque o Dexboy na barra rápida para abrir os jogos.");
        return false;
    }

    private static void menu(MinecraftClient mc){
        if(mc.player==null || mc.world==null || !equip(mc))return;
        if(mc.currentScreen instanceof EmeraldScreen current)current.close();
        DexboyRenderer.raise();
        var playing=session!=null && session.isAlive() && !session.stopped()?session.profile:null;
        mc.setScreen(new CampaignScreen(ROOT,mc.player.getUuid(),playing,ViewerClient.visible()));
    }

    static void playCampaign(MinecraftClient mc,GameProfile profile,boolean handheld){
        if(!equip(mc))return;
        if(handheld && !mc.options.getPerspective().isFirstPerson()){
            CampaignNotice.show("Use a primeira pessoa para jogar na tela do Dexboy.");
            return;
        }
        if(mc.currentScreen!=null)mc.currentScreen.close();
        if(session!=null && session.isAlive() && session.profile==profile && !session.stopped()){
            show(mc,session,handheld);
            return;
        }
        if(switching)return;
        var loading=new ConsoleTransition(profile.title(),ds!=null?ds.title():session!=null?session.profile.title():null,false,false);
        mc.setScreen(loading);
        if(ds!=null){
            var old=ds;
            var world=mc.world;
            switching=true;
            var oldLink=link;
            Thread.ofPlatform().daemon().name("CobbleGames-DS-stop").start(()->{
                try{
                    if(old.live()&&oldLink!=null)oldLink.settle();
                    loading.stage=1;
                    mc.submit(()->{
                        if(mc.world!=world||ds!=old)throw new IllegalStateException("Mundo fechado.");
                        if(oldLink!=null)oldLink.close();
                        stopDs(mc);
                    }).join();
                }catch(Exception failure){
                    mc.execute(()->{
                        switching=false;
                        if(mc.currentScreen==loading)loading.close();
                        if(mc.world==world)CampaignNotice.show("Aguarde o mapa livre para trocar de jogo.");
                    });
                    return;
                }
                boolean safe=old.shutdown();
                mc.execute(()->{
                    switching=false;ds=null;
                    if(mc.world!=world || mc.player==null)return;
                    if(!safe){
                        if(mc.currentScreen==loading)loading.close();
                        CampaignNotice.show("Confira o último ponto salvo no DS antes de retomar.");return;
                    }
                    launch(mc,profile,handheld,loading);
                });
            });
            return;
        }
        ViewerClient.hide(mc);
        var previous=session;
        if(previous!=null && previous.isAlive()){
            switching=true;
            var world=mc.world;
            loading.stage=1;
            previous.stop();
            Thread.ofPlatform().daemon().name("CobbleGames-troca").start(()->{
                previous.shutdown();
                mc.execute(()->{
                    switching=false;
                    if(mc.world!=world || mc.player==null)return;
                    if(previous.isAlive() || previous.error!=null){
                        if(mc.currentScreen==loading)loading.close();
                        CampaignNotice.show("A partida anterior ainda não confirmou o progresso.");return;
                    }
                    launch(mc,profile,handheld,loading);
                });
            });
        }else launch(mc,profile,handheld,loading);
    }

    private static void launch(MinecraftClient mc,GameProfile profile,boolean handheld,ConsoleTransition loading){
        if(mc.player==null || mc.world==null)return;
        if(link!=null)link.close();
        link=mc.getServer()==null?null:new EmeraldLink(ROOT,mc,profile);
        session=new EmeraldSession(ROOT,mc.player.getUuid(),error->mc.execute(()->CampaignNotice.show(error)),link,profile);
        loading.waitFor(session,handheld);
        session.start();
    }
    static void show(MinecraftClient mc,EmeraldSession game,boolean handheld){
        ViewerClient.hide(mc);
        game.handheld=handheld;
        mc.setScreen(new EmeraldScreen(game,!handheld,null));
    }
    static void retract(MinecraftClient mc){
        ViewerClient.hide(mc);
        if(mc.currentScreen!=null)mc.currentScreen.close();
    }
    public static boolean interact(MinecraftClient mc){
        if(switching)return false;
        if(DexScanner.active())return DexScanner.key(mc,org.lwjgl.glfw.GLFW.GLFW_KEY_P,true);
        if(mc.player==null || mc.currentScreen!=null || mc.world==null)return false;
        if(DsView.current!=null && DsView.current.hit(mc,true)!=DsView.OUTSIDE){DsView.current.control(mc);return true;}
        if(ViewerClient.targeted(mc)){ViewerClient.resume(mc);return true;}
        boolean dual=Dexboy.dual(mc.player.getMainHandStack());
        if(!dual && !mc.player.getMainHandStack().isOf(Dexboy.ITEM))return false;
        if(mc.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult hit
                && net.minecraft.registry.Registries.BLOCK.getId(mc.world.getBlockState(hit.getBlockPos()).getBlock())
                .equals(net.minecraft.util.Identifier.of("cobblemon","pc")))return false;
        if(dual)returnToConsole(mc,mc.player.getMainHandStack().getItem());
        else menu(mc);
        return true;
    }
    private static int stop(MinecraftClient client){
        ViewerClient.hide(client);
        if(DsView.current!=null){stopDs(client);return 1;}
        if(session==null || !session.isAlive())return 0;
        session.stop();return 1;
    }
}
