package io.github.extremestonegg.cobbleverse;

import net.minecraft.client.MinecraftClient;
import net.minecraft.server.MinecraftServer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import static io.github.extremestonegg.cobbleverse.CobbleverseClient.LOG;

/** The client and integrated server exchange immutable snapshots only within the owner's local world. */
final class EmeraldLink {
    final GameProfile profile;
    private final Path root;
    private final UUID owner;
    private final MinecraftServer server;
    private final MinecraftClient client;
    private volatile String lastMessage="";
    private volatile boolean urgent;
    private volatile int page=-1;
    private volatile Set<Integer> pages=Set.of();
    private volatile EmeraldSave.Tables tables;
    private volatile EmeraldLive.View verifiedRoster;
    EmeraldLive.View verifiedRoster(){return active&&!closed?verifiedRoster:null;}
    private volatile BitSet discoveries=new BitSet();
    EmeraldSave.Tables catalog(){return active && !closed?tables:null;}
    BitSet discoveries(){return discoveries;}
    private volatile BitSet owned=new BitSet();
    boolean registered(int species){return discoveries.get(species);}
    boolean caught(int species){return owned.get(species);}
    // One outstanding entry per species. The camera never waits for a writable frame.
    private final java.util.concurrent.ConcurrentLinkedQueue<DexFlags.Scan> scans=new java.util.concurrent.ConcurrentLinkedQueue<>();
    private final Path sightings;
    private synchronized void restoreScans(){
        if(!Files.isRegularFile(sightings,java.nio.file.LinkOption.NOFOLLOW_LINKS))return;
        try{
            if(Files.size(sightings)>4096)throw new IOException("Fila de leituras inválida");
            BitSet known=(BitSet)discoveries.clone();
            int limit=profile.ctr!=null?profile.ctr.species:profile.gen4()?493:profile.ds()?649:386;
            for(var row:Files.readAllLines(sightings)){
                if(!row.matches("[1-9][0-9]{0,2} [0-3]"))continue;
                int id=Integer.parseInt(row.substring(0,row.length()-2)),v=row.charAt(row.length()-1)-'0';
                if(id>limit||known.get(id))continue;
                scans.add(new DexFlags.Scan(id,(v&1)!=0,(v&2)!=0));known.set(id);
            }
            discoveries=known;
        }catch(IOException e){LOG.warn("Leituras pendentes de {}",profile.title(),e);}
    }
    private synchronized void saveScans(){
        try{
            if(scans.isEmpty()){Files.deleteIfExists(sightings);return;}
            var text=new StringBuilder();
            for(var s:scans)text.append(s.species()).append(' ').append(s.variant()).append('\n');
            var tmp=Files.createTempFile(Files.createDirectories(sightings.getParent()),"visto-",".tmp");
            try{
                Files.writeString(tmp,text);
                Files.move(tmp,sightings,java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }finally{Files.deleteIfExists(tmp);}
        }catch(IOException e){LOG.warn("Falha ao guardar leituras de {}",profile.title(),e);}
    }
    private synchronized void received(DexFlags.Scan scan){
        scans.remove(scan);saveScans();
    }
    synchronized boolean queue(DexFlags.Scan scan){
        if(closed || catalog()==null || scan.species()<1 || scan.species()>=tables.species.length)return false;
        if(registered(scan.species()))return true;
        BitSet known=(BitSet)discoveries.clone();
        known.set(scan.species());discoveries=known;
        scans.add(scan);saveScans();urgent=true;return true;
    }
    private synchronized void observe(List<CampaignPokemon> team,DexFlags.Snapshot nativeDex){
        var known=(BitSet)discoveries.clone();
        known.or(nativeDex.known());
        owned=nativeDex.owned();
        for(var p:team)if(p.dex()>0 && p.dex()<tables.species.length)known.set(p.dex());
        if(!known.equals(discoveries))discoveries=known;
    }
    CompletableFuture<DsHabitat.Guide> alternatives(int species){
        return DsHabitat.guide(root,species);
    }
    private volatile boolean active,closed;
    final CompletableFuture<Void> attached=new CompletableFuture<>();
    private volatile CompletableFuture<Void> drain;

    // Called from the switching worker, never from a render or server tick.
    void settle() throws Exception {
        if(!active||closed)return;
        var done=new CompletableFuture<Void>();
        drain=done;urgent=true;
        try{done.get(4,java.util.concurrent.TimeUnit.SECONDS);}
        finally{if(!done.isDone())drain=null;}
    }

    EmeraldLink(Path root,MinecraftClient client) {
        this(root,client,GameProfile.EMERALD);
    }
    EmeraldLink(Path root,MinecraftClient client,GameProfile profile) {
        this.profile=profile;
        this.root=root;
        this.client=client;
        this.server=client.getServer();
        this.owner=client.player.getUuid();
        this.sightings=profile.folder(root,owner).resolve("seen-pending.txt");
        restoreScans();
    }

    int page(){return page;}
    Set<Integer> pages(){return pages;}
    void close(){closed=true;}
    void released(){urgent=true;}
    private synchronized EmeraldSave.Tables tables() throws IOException {
        if(tables==null)tables=new EmeraldSave.Tables(Files.readAllBytes(profile.verify(root.resolve("roms"))),profile);
        return tables;
    }
    // A previously active campaign is visible on world entry even before showing the screen.
    // Never write to the game from this path. Once started, the live engine owns the roster.
    void join() {
        if(!profile.legacy(root,owner)){
            server.execute(()->{
                var player=server.getPlayerManager().getPlayer(owner);
                if(player==null || closed || active)return;
                var result=CampaignStorage.sync(player,profile.title(),List.of(),null,null);
                if(result!=null){page=result.box()-1;pages=result.pages();}
            });
            return;
        }
        Path file=profile.folder(root,owner).resolve("current.cv");
        if(!Files.isRegularFile(file))return;
        Thread.ofPlatform().daemon().name("CobbleGames-roster").start(()->{
            try{
                var view=EmeraldLive.checkpoint(Gen3Runtime.readCheckpoint(file));
                var entries=view==null?List.<CampaignPokemon>of():EmeraldLive.read(view,tables());
                server.execute(()->{
                    if(active || closed)return;
                    try{
                        var player=server.getPlayerManager().getPlayer(owner);
                        if(player==null)return;
                        var result=CampaignStorage.sync(player,profile.title(),entries,tables,null);
                        if(result!=null){
                            pages=result.pages();page=result.box()-1;
                            LOG.info(profile.title()+" | entrada no mundo | equipe {} | PC {} | novos {}",
                                    entries.stream().filter(CampaignPokemon::party).count(),result.box(),result.added());
                            if(!result.notice().isEmpty())message(result.notice());
                        }
                    }catch(Exception | LinkageError ex){failure(ex);}
                });
            }catch(IOException ex){LOG.warn("Leitura inicial da equipe adiada: {}",ex.getMessage());}
        });
    }

    private void message(String text){
        if(closed || text.equals(lastMessage))return;
        lastMessage=text;
        LOG.info("Vínculo {} | {}",profile.title(),text);
        client.execute(()->{
            if(!closed && client.getServer()==server && client.player!=null)CampaignNotice.show(text.replace("Emerald",profile.title()));
        });
    }
    private void failure(Throwable ex){
        if(!(ex instanceof IllegalStateException) && lastMessage.isEmpty())LOG.error("Integração Emerald",ex);
        message(ex instanceof IllegalStateException?ex.getMessage():"Integração pausada. Consulte o registro do jogo.");
    }

    void follow(DsSession ds){
        Thread.ofPlatform().daemon().name("CobbleGames-Black-link").start(()->{
            try(var codec=new BlackCodec(root,profile)){
                tables=new EmeraldSave.Tables(profile,codec);
                var port=new BlackPort(ds);
                while(ds.live() && !closed && !ds.ready())Thread.sleep(35);
                if(closed || !ds.live())return;
                try(var live=new Live()){
                    while(!closed && ds.live()){
                        var stop=drain;
                        if(stop!=null && stop.isDone()){Thread.sleep(15);continue;}
                        live.tick(port);
                        Thread.sleep(25);
                    }
                }
            }catch(Exception | LinkageError ex){
                if(!closed && ds.live()){
                    attached.completeExceptionally(ex);
                    LOG.error("Vínculo DS",ex);
                    message("Vínculo de "+profile.title()+" pausado. "+ex.getMessage());
                }
            }
        });
    }
    final class Live implements AutoCloseable {
        private long next;
        private EmeraldLive.View before;
        private List<CampaignPokemon> previous;
        private CompletableFuture<CampaignStorage.Update> pending;
        private volatile boolean stopped;
        private final CompletableFuture<Void> selection;
        private long refreshDex,unstableSince,retryScan;
        private boolean reported;
        private void resumeWhenStable(){
            // Never modify an unstable roster. Let the player get back to the overworld
            // even if a script, encounter or temporary record prevents synchronization.
            attached.complete(null);
            if(finishing!=null)finishing.complete(null);
        }
        private CompletableFuture<Void> finishing;
        private void retryRead(IOException error)throws IOException{
            if(!profile.ds() && profile.ctr==null){message(error.getMessage());return;}
            if(error instanceof java.io.EOFException)throw error;
            // Native battle, level and PC changes may span multiple polls. Never
            // publish half-updated team data or spam the player for normal activity.
            resumeWhenStable();
            long now=System.nanoTime();
            if(unstableSince==0)unstableSince=now;
            if(!reported && now-unstableSince>=8_000_000_000L){
                LOG.warn("{} | leitura da equipe adiada: {}",profile.title(),error.getMessage());
                reported=true;
            }
        }
        Live(){
            active=true;urgent=true;
            if(!profile.ds() && profile.ctr==null && tables==null)Thread.ofPlatform().daemon().name("Dex Games - catálogo").start(()->{
                try{tables();}catch(IOException e){LOG.warn("Catálogo indisponível para {}",profile.title());}
            });
            selection=server.submit(()->{
                var p=server.getPlayerManager().getPlayer(owner);
                if(p==null || closed || stopped)return;
                CampaignStorage.select(p,profile);
                var result=CampaignStorage.sync(p,profile.title(),List.of(),null,null);
                if(result!=null){page=result.box()-1;pages=result.pages();}
            });
        }
        void tick(RosterPort game) throws IOException {
            if(stopped || closed || !selection.isDone())return;
            try{selection.join();}
            catch(java.util.concurrent.CompletionException ex){throw new IOException(ex.getCause().getMessage(),ex);}
            if(pending!=null){
                if(!pending.isDone())return;
                var result=pending.getNow(null);
                pending=null;
                if(result==null){resumeWhenStable();return;}
                pages=result.pages();page=result.box()-1;
                if(!result.edits().isEmpty()){
                    EmeraldLive.View after;
                    try{after=(profile.ds()||profile.ctr!=null)?BlackRoster.plan(before,tables,result.edits(),previous)
                            :EmeraldLive.plan(before,tables,result.edits());}
                    catch(IOException ex){message(ex.getMessage());resumeWhenStable();return;}
                    if(!before.same(after)){
                        if(!game.applyRoster(before,after)){attached.complete(null);urgent=true;return;}
                        LOG.info(profile.title()+" | alteração confirmada no motor | quadro {}",game.frame());
                    }
                }
                if(!result.notice().isEmpty())message(result.notice());
                else lastMessage="";
                attached.complete(null);
                if(finishing!=null && scans.isEmpty())finishing.complete(null);
                return;
            }
            if(!urgent && System.nanoTime()<next)return;
            urgent=false;
            next=System.nanoTime()+250_000_000L;
            finishing=drain;
            var view=game.roster();
            if(view==null){
                // At the title screen or in a scripted scene there is no safe native
                // view. Keep the checkpoint intact and defer edits until the next field.
                attached.complete(null);
                if(finishing!=null)finishing.complete(null);
                return;
            }
            if(!view.same(before) || previous==null){
                try{previous=(profile.ds()||profile.ctr!=null)?BlackRoster.read(view,tables()):EmeraldLive.read(view,tables());}
                catch(IOException ex){retryRead(ex);return;}
                refreshDex=0;
            }
            unstableSince=0;reported=false;
            if(System.nanoTime()>=refreshDex){
                observe(previous,game.dex(view));
                refreshDex=System.nanoTime()+1_000_000_000L;
            }
            if(profile.ctr!=null)verifiedRoster=view;
            before=view;
            var scan=System.nanoTime()>=retryScan?scans.peek():null;
            if(scan!=null){
                try{
                    if(game.register(view,scan)){
                        received(scan);
                        LOG.info("{} | espécie vista | {} | quadro {}",profile.title(),scan.species(),game.frame());
                        urgent=true;
                    }
                }catch(IOException failure){
                    if(failure instanceof java.io.EOFException)throw failure;
                    // Preserve the pending sighting while the native Pokédex is unavailable.
                    retryScan=System.nanoTime()+10_000_000_000L;
                    LOG.warn("Registro de espécie vista recusado",failure);
                    message("Leitura local. O jogo não confirmou a Pokédex.");
                }
                // Continue the party loop even when there is no writable Pokédex yet.
                if(finishing!=null&&!scans.isEmpty())resumeWhenStable();
            }
            var entries=previous;
            var task=new CompletableFuture<CampaignStorage.Update>();
            pending=task;
            server.execute(()->{
                try{
                    var player=server.getPlayerManager().getPlayer(owner);
                    if(player==null || stopped || closed){task.complete(null);return;}
                    var result=CampaignStorage.sync(player,profile.title(),entries,tables,view.trainer());
                    if(result!=null && result.added()+result.moved()+result.updated()>0)
                        LOG.info(profile.title()+" | novos {} | movidos {} | atributos {} | PC {}",result.added(),result.moved(),result.updated(),result.box());
                    task.complete(result);
                }catch(Exception | LinkageError ex){failure(ex);task.complete(null);}
            });
        }
        public void close(){stopped=true;active=false;}
    }
}
