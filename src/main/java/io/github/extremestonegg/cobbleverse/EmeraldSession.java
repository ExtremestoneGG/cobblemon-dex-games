package io.github.extremestonegg.cobbleverse;

import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import static io.github.extremestonegg.cobbleverse.CobbleverseClient.LOG;

final class EmeraldSession {
    // GBA clock: 280896 cycles per display frame at 16,777,216 Hz.
    private static final long PERIOD = 280896L * 1_000_000_000L / 16777216L;
    private final Path root;
    private final UUID player;
    private final Thread worker;
    private final Consumer<String> message;
    private final EmeraldLink link;
    final BagQueue bagQueue=new BagQueue();
    final GameProfile profile;
    private final byte[] latest = new byte[240 * 160 * 3];
    private boolean dirty;
    private volatile boolean refresh=true;
    private long skipped;
    private volatile boolean stopping;
    private volatile boolean projected;
    private volatile boolean started;
    private volatile boolean controlled;
    private int keys, pressed;
    volatile String error;
    volatile boolean handheld,turbo;
    volatile long frame = -1;
    volatile boolean audioAvailable;

    EmeraldSession(Path root, UUID player, Consumer<String> message, EmeraldLink link) {
        this(root,player,message,link,link==null?GameProfile.EMERALD:link.profile);
    }
    EmeraldSession(Path root,UUID player,Consumer<String> message,EmeraldLink link,GameProfile profile){
        this.root = root;
        this.player = player;
        this.message = message;
        this.link = link;
        this.profile=profile;
        worker = Thread.ofPlatform().daemon().name("CobbleGames-"+profile.title()).unstarted(this::run);
    }

    void start() { if (!started) { started = true; worker.start(); } }
    boolean isAlive() { return worker.isAlive(); }
    boolean stopped() { return stopping; }
    void stop() { stopping = true; LockSupport.unpark(worker); }
    void shutdown() {
        stop();
        try { worker.join(6500); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
    synchronized void release() { keys = pressed = 0; }
    void control(boolean value) {
        if(controlled && !value && link!=null)link.released();
        if (!value) release();
        controlled = value;
    }
    void visible(boolean value) {
        if (!value) control(false);
        else refresh=true;
        projected = value;
    }
    synchronized void buttons(int mask) {
        pressed = DirectionPad.queue(pressed,keys,mask);
        keys = mask;
    }

    // Retain a very short click until at least one hardware frame has seen it.
    private synchronized int pollButtons() {
        int mask = keys | pressed;
        pressed = 0;
        return mask;
    }

    private synchronized void publish(byte[] rgb) {
        if(!refresh && java.util.Arrays.equals(rgb,latest)){skipped++;return;}
        refresh=false;
        System.arraycopy(rgb, 0, latest, 0, latest.length);
        dirty = true;
    }

    synchronized boolean read(byte[] target) {
        if (!dirty) return false;
        System.arraycopy(latest, 0, target, 0, latest.length);
        dirty = false;
        return true;
    }

    private void run() {
        try (GameRuntime game = profile.legacy(root,player)?Gen3Runtime.open(root,player):MgbaRuntime.open(root,player,profile); var audio = new GbaAudio();
                var bag=new GbaBag(game,profile);var live=link==null?null:link.new Live()) {
            audioAvailable = audio.available();
            LOG.info("CobbleGames "+profile.title()+" {} | quadro {} | áudio {}",
                    game.frame() <= 0 ? "iniciado" : "retomado", game.frame(), audioAvailable);
            if (game.recovered()) message.accept("O último estado falhou na verificação. Backup restaurado.");
            boolean audible = false, drawing = true;
            long due = System.nanoTime();
            long lastSave = due, previousFrame=0;
            String title=profile.title();
            long frames = 0, bytes = 0;
            while (!stopping) {
                long sleep = due - System.nanoTime();
                if (sleep > 0) { LockSupport.parkNanos(sleep); continue; }
                boolean draw = projected;
                boolean input = draw && controlled;
                boolean fast = input && turbo;
                boolean listen = input && !fast;
                if (audible != listen) {
                    if (!listen) audio.flush();
                    audible = listen;
                    LOG.info("CobbleGames som {} | quadro {}", listen ? "ativo" : "mutado", game.frame());
                }
                if (!draw) {
                    if (drawing) LOG.info("CobbleGames em segundo plano | sem vídeo | quadro {}", game.frame());
                    game.background();
                    previousFrame=0;
                } else {
                    game.step(input ? pollButtons() : 0);
                    long stamp=System.nanoTime();
                    FrameMonitor.sample(title,game.frame(),stamp,previousFrame);
                    previousFrame=stamp;
                    if(!fast || frames%2==0)publish(game.rgb());
                    if (listen) {
                        audio.play(game.pcm(), game.audioBytes());
                        audioAvailable = audio.available();
                        bytes += game.audioBytes();
                    }
                }
                drawing = draw;
                frame = game.frame();
                int batch = draw ? 1 : 3;
                frames += batch;
                bagQueue.poll(bag);
                if(live!=null)live.tick(game);
                if (System.nanoTime()-lastSave >= 30_000_000_000L) {
                    game.checkpoint();
                    lastSave = System.nanoTime();
                }
                due += (fast?PERIOD/2:PERIOD) * batch + (listen ? audio.correctionNanos() : 0);
                if (System.nanoTime() - due > PERIOD * 3) due = System.nanoTime();
            }
            if (frames > 0) game.checkpoint();
            LOG.info("CobbleGames | {} uploads de imagem idêntica evitados",skipped);
            LOG.info("CobbleGames áudio | {} amostras enviadas | {} recuperações da fila",
                    audio.submittedFrames(), audio.recoveries());
            LOG.info("CobbleGames "+profile.title()+" encerrado | quadro {} | {} quadros | {} bytes PCM | áudio {}",
                    frame, frames, bytes, audioAvailable);
        } catch (Exception | LinkageError ex) {
            LOG.error("Erro na sessão local", ex);
            error = ex.getMessage() == null ? ex.toString() : ex.getMessage();
            message.accept(error);
        }finally{bagQueue.close();}
    }
}
