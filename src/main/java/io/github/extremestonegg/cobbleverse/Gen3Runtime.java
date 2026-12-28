package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.net.*;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static java.nio.file.StandardCopyOption.*;

/** Windows x64, Emerald PT-BR. The engine and all user data stay outside the mod. */
final class Gen3Runtime implements GameRuntime {
    private static final Map<String, String> BINARIES = Map.of(
        "Gen3Recomp.exe", "c85de4a69afce6b557f725189bf5e62ee9303a82e76d3ecc80d2e5435893f1c5",
        "SDL2.dll", "47a3b27654832d9f7e5719c88078210a3dbfd6407b559c5a3c4eb8ab7d0ebdb6",
        "libgcc_s_seh-1.dll", "caaaf78b238f4239e2e6ee1a6e96750c0c234a2ad8cfcbd4f6e7dc212329b18f",
        "libstdc++-6.dll", "860291d2ea6be6889731ec1b439c2c652bf8de002ffcee5e10ada6c50849d211",
        "libwinpthread-1.dll", "6a661d5846d80a91394dbb9b2dab87ba3cc705eac80ad45fe73677bff70cd6d2");
    private static final String BIOS = "fd2547724b505f487e6dcb29ec2ecff3af35a841a77ab2e85fd87350abd36570";
    private static final String ROM_SHA1 = "18a2b0acdba046c71b8677bb58c9ee7d36f7a91f";
    private static final int MAX_STATE = 4 << 20;
    private final byte[] pixels = new byte[240 * 160 * 3], samples = new byte[16384];
    private final Path folder,root;
    private FileChannel lockChannel;
    private FileLock lock;
    private Process process;
    private Thread shutdown;
    private Socket socket;
    private Gen3Protocol protocol;
    private int audioBytes;
    private long frame = -1;
    private boolean recovered;

    private Gen3Runtime(Path folder,Path root) { this.folder = folder;this.root=root; }
    Path bagRoot(){return root;}

    public EmeraldLive.View roster() throws IOException {return EmeraldLive.sample(protocol);}
    public boolean applyRoster(EmeraldLive.View a, EmeraldLive.View b) throws IOException {return EmeraldLive.apply(this,a,b);}

    public DexFlags.Snapshot dex(EmeraldLive.View at)throws IOException{
        var flags=DexFlags.gba(GameProfile.EMERALD,at);
        return flags.read(protocol.readRam(0x02000000+flags.start(),flags.length()));
    }
    public boolean register(EmeraldLive.View at,DexFlags.Scan scan)throws IOException{
        if(!at.same(roster()))return false;
        byte[] before=protectRoster();
        if(before.length!=684496 || !at.same(EmeraldLive.checkpoint(before)))return false;
        var flags=DexFlags.gba(GameProfile.EMERALD,at);
        byte[] copy=before.clone();
        try(var ram=new com.sun.jna.Memory(0x40000)){
            ram.write(0,copy,0xfc,0x40000);
            var patch=flags.plan(scan,ram);
            if(patch.count==0)return true;
            patch.apply();ram.read(0,copy,0xfc,0x40000);
            try{
                restoreRoster(copy);
                if(!at.same(roster()))throw new IOException("Equipe divergente ao registrar.");
                for(int i=0;i<patch.count;i++)
                    if(protocol.readRam(0x02000000+patch.at[i],1)[0]!=patch.value[i])
                        throw new IOException("Registro no Emerald não confirmado.");
                checkpoint();return true;
            }catch(IOException error){restoreRoster(before);throw error;}
        }
    }

    Gen3Protocol linkPort() { return protocol; }

    byte[] protectRoster() throws IOException {
        checkpoint();
        Path before=folder.resolve("pre-link.tmp");
        Files.copy(folder.resolve("current.cv"),before,REPLACE_EXISTING);
        Files.move(before,folder.resolve("pre-link.cv"),ATOMIC_MOVE,REPLACE_EXISTING);
        return readCheckpoint(folder.resolve("pre-link.cv"));
    }

    void restoreRoster(byte[] data) throws IOException {
        checkHeader(data);
        Path temp=folder.resolve("resume.state");
        Files.write(temp,data,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
        try {
            if(protocol.restore()!=frame)throw new IOException("Quadro alterado durante a sincronização.");
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static Gen3Runtime open(Path root, UUID player) throws IOException {
        root = root.toAbsolutePath().normalize();
        Path folder = root.resolve("saves").resolve(player.toString()).resolve("emerald")
                .resolve(GameProfile.EMERALD.sha256).resolve("gen3-v2");
        var runtime = new Gen3Runtime(folder,root);
        try {
            runtime.start(root);
            return runtime;
        } catch (IOException | RuntimeException ex) {
            try { runtime.close(); } catch (IOException cleanup) { ex.addSuppressed(cleanup); }
            throw ex;
        }
    }

    private static MessageDigest sha256() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    static void verify(Path path, String hash) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > (160L << 20))
            throw new IOException("Ausente ou inválido: " + path.getFileName());
        var digest = sha256();
        try (var stream = new DigestInputStream(Files.newInputStream(path), digest)) {
            stream.transferTo(OutputStream.nullOutputStream());
        }
        if (!HexFormat.of().formatHex(digest.digest()).equals(hash))
            throw new IOException("SHA-256 incompatível: " + path.getFileName());
    }

    static void verifyEngine(Path root)throws IOException{
        verify(root.resolve("bios/gba_bios.bin"), BIOS);
        for(var entry:BINARIES.entrySet())verify(root.resolve("gen3").resolve(entry.getKey()),entry.getValue());
    }

    private void start(Path root) throws IOException {
        Path rom = GameProfile.EMERALD.verify(root.resolve("roms"));
        Path engine = root.resolve("gen3");
        Path bios = root.resolve("bios/gba_bios.bin");
        verifyEngine(root);
        for (Path path = folder; !path.equals(root); path = path.getParent()) {
            if (Files.exists(path, LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Diretório de progresso inválido");
        }
        Files.createDirectories(folder);
        lockChannel = FileChannel.open(folder.resolve("session.lock"), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
        lock = lockChannel.tryLock();
        if (lock == null) throw new IOException("Jogo já está aberto");
        Path flash = folder.resolve("game.sav");
        if (Files.exists(flash, LinkOption.NOFOLLOW_LINKS) &&
                (!Files.isRegularFile(flash, LinkOption.NOFOLLOW_LINKS) || Files.size(flash) != 131072))
            throw new IOException("Save Flash incompatível. O arquivo foi preservado.");
        InetAddress local = InetAddress.getByName("127.0.0.1");
        int port;
        try (var reserve = new ServerSocket(0, 1, local)) { port = reserve.getLocalPort(); }
        var launch = new ProcessBuilder(engine.resolve("Gen3Recomp.exe").toString(),
                "--no-launcher", "--no-window", "--rom", rom.toString(), "--bios", bios.toString(),
                "--save-path", "game.sav", "--tcp", Integer.toString(port));
        launch.environment().put("SDL_VIDEODRIVER", "dummy");
        launch.environment().put("SDL_AUDIODRIVER", "dummy");
        launch.environment().remove("GBARECOMP_TCP_OBSERVE");
        process = launch.directory(folder.toFile()).redirectErrorStream(true)
                .redirectOutput(folder.resolve("engine.log").toFile()).start();
        shutdown = new Thread(() -> {
            if (process.isAlive()) process.destroyForcibly();
        }, "CobbleGames-stop-engine");
        Runtime.getRuntime().addShutdownHook(shutdown);
        process.getOutputStream().close();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (process.isAlive() && System.nanoTime() < deadline) {
            Socket client = new Socket();
            try {
                client.connect(new InetSocketAddress(local, port), 250);
                socket = client;
                break;
            } catch (IOException ex) {
                client.close();
                try { Thread.sleep(80); }
                catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException();
                }
            }
        }
        if (socket == null) throw new IOException("Motor indisponível. Veja engine.log");
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(3500);
        protocol = new Gen3Protocol(socket.getInputStream(), socket.getOutputStream());
        protocol.hello();
        restore();
    }

    private void restore() throws IOException {
        Path resume = folder.resolve("resume.state");
        boolean invalid = false;
        for (String name : List.of("current.cv", "backup.cv")) {
            Path checkpoint = folder.resolve(name);
            if (!Files.exists(checkpoint, LinkOption.NOFOLLOW_LINKS)) continue;
            if (Files.isRegularFile(checkpoint, LinkOption.NOFOLLOW_LINKS) &&
                    Files.size(checkpoint) <= MAX_STATE + 32) {
                byte[] data = Files.readAllBytes(checkpoint);
                int size = data.length - 32;
                if (size > 48 && MessageDigest.isEqual(sha256().digest(Arrays.copyOf(data, size)),
                        Arrays.copyOfRange(data, size, data.length))) {
                    checkHeader(data);
                    try (OutputStream out = Files.newOutputStream(resume, StandardOpenOption.CREATE,
                            StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS)) {
                        out.write(data, 0, size);
                    }
                    try { frame = protocol.restore(); }
                    finally { Files.deleteIfExists(resume); }
                    recovered = invalid;
                    return;
                }
            }
            invalid = true;
        }
        if (invalid) throw new IOException("Estado corrompido. Arquivos preservados.");
    }

    static byte[] readCheckpoint(Path file) throws IOException {
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) || Files.size(file)>MAX_STATE+32)
            throw new IOException("Estado Emerald inválido");
        byte[] data=Files.readAllBytes(file);
        int size=data.length-32;
        if(size<48 || !MessageDigest.isEqual(sha256().digest(Arrays.copyOf(data,size)),
                Arrays.copyOfRange(data,size,data.length))) throw new IOException("Falha na verificação do estado Emerald");
        checkHeader(data);
        return Arrays.copyOf(data,size);
    }

    private static void checkHeader(byte[] data) throws IOException {
        if (data.length < 48 || !new String(data, 0, 48, StandardCharsets.US_ASCII)
                .equals("GBAS\002\000\000\000" + ROM_SHA1))
            throw new IOException("Estado incompatível com o Gen3Recomp PT-BR");
    }

    @Override public void checkpoint() throws IOException {
        if (frame < 0) return;
        Path pending = folder.resolve("pending.state");
        Path current = folder.resolve("current.cv");
        Path backup = folder.resolve("backup.cv");
        Files.deleteIfExists(pending);
        protocol.save();
        if (!Files.isRegularFile(pending, LinkOption.NOFOLLOW_LINKS) || Files.size(pending) > MAX_STATE)
            throw new IOException("Tamanho do estado inválido");
        byte[] bytes = Files.readAllBytes(pending);
        checkHeader(bytes);
        Files.write(pending, sha256().digest(bytes), StandardOpenOption.APPEND, StandardOpenOption.SYNC);
        // Keep a validated copy while replacing current. Never rotate a corrupt primary over the backup.
        if (!recovered && Files.exists(current)) {
            Path staging = folder.resolve("previous.tmp");
            Files.copy(current, staging, REPLACE_EXISTING);
            Files.move(staging, backup, ATOMIC_MOVE, REPLACE_EXISTING);
        }
        Files.move(pending, current, ATOMIC_MOVE, REPLACE_EXISTING);
        recovered = false;
    }

    @Override public void step(int buttons) throws IOException { advance(1, buttons); }

    void advance(int count, int buttons) throws IOException {
        long next = protocol.advance(count, buttons, true);
        protocol.video(pixels);
        audioBytes = protocol.audio(samples);
        frame = next;
    }

    /** Advance three hardware frames per request, draining sound without requesting video. */
    public void background() throws IOException {
        long next = protocol.advance(3, 0, false);
        audioBytes = protocol.audio(samples);
        frame = next;
    }

    @Override public byte[] rgb() { return pixels; }
    @Override public byte[] pcm() { return samples; }
    @Override public int audioBytes() { return audioBytes; }
    @Override public long frame() { return frame; }
    public boolean recovered() { return recovered; }

    @Override public void close() throws IOException {
        try {
            if (protocol != null && process.isAlive()) protocol.quit();
        } finally {
            try {
                if (socket != null) socket.close();
            } finally {
                if (process != null && process.isAlive()) {
                    try {
                        if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroyForcibly();
                    } catch (InterruptedException ex) {
                        process.destroyForcibly();
                        Thread.currentThread().interrupt();
                    }
                }
                if (shutdown != null) {
                    try { Runtime.getRuntime().removeShutdownHook(shutdown); }
                    catch (IllegalStateException exiting) { /* JVM already stopping */ }
                }
                if (lockChannel != null) lockChannel.close();
            }
        }
    }
}
