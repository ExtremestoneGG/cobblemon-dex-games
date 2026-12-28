package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;

/** Opt-in test. Each run uses a new UUID to avoid touching a player's progress. */
public final class Gen3Test {
    private static long crc(byte[] data) {
        CRC32 crc = new CRC32();
        crc.update(data);
        return crc.getValue();
    }

    public static void main(String[] args) throws Exception {
        if (!NativeBridge.load() || NativeBridge.abiVersion() != 1) throw new AssertionError(NativeBridge.error());
        Path root = Path.of(args[0]);
        UUID test = UUID.randomUUID();
        for (GameProfile profile : GameProfile.CARTRIDGES) {
            var rom = profile.verify(root.resolve("roms"));
            String result = NativeBridge.inspect(rom.toString());
            if (!result.startsWith(profile.code)) throw new AssertionError(result);
            System.out.println("JNI OK - " + profile.describe(root.resolve("roms")));
        }
        long saved;
        long[] control = new long[36];
        long[] active = new long[36];
        try (var game = Gen3Runtime.open(root, test)) {
            for (int i = 0; i < 480; i++) game.step(0);
            game.checkpoint();
            saved = game.frame();
            for (int i = 0; i < control.length; i++) {
                game.advance(10, 0);
                control[i] = crc(game.rgb());
            }
        }
        long start;
        long bytes = 0;
        boolean heard = false;
        try (var game = Gen3Runtime.open(root, test)) {
            if (game.frame() != saved) throw new AssertionError("Restore: " + game.frame());
            start = System.nanoTime();
            for (int i = 0; i < 360; i++) {
                game.step(i >= 30 && i % 36 < 7 ? 8 : 0);
                bytes += game.audioBytes();
                for (int j = 0; j < game.audioBytes(); j++) heard |= game.pcm()[j] != 0;
                if (i % 10 == 9) active[i/10] = crc(game.rgb());
            }
            long elapsed = (System.nanoTime() - start)/1_000_000;
            int differences = 0;
            for (int i = 0; i < control.length; i++) if (active[i] != control[i]) differences++;
            System.out.printf("Frames %d -> %d | %d ms sem limitador | %d bytes PCM | %d/36 quadros diferentes com Start%n",
                    saved, game.frame(), elapsed, bytes, differences);
            if (game.frame() != saved+360 || !heard || bytes < 700000 || differences == 0 ||
                    Arrays.stream(active).distinct().count() < 4 || active[0] != control[0])
                throw new AssertionError("Comparação de entrada, quadros ou áudio falhou");
            game.checkpoint();
        }
        Path current = root.resolve("saves").resolve(test.toString()).resolve("emerald")
                .resolve(GameProfile.EMERALD.sha256).resolve("gen3-v2/current.cv");
        Files.write(current, new byte[]{42});
        try (var recovered = Gen3Runtime.open(root, test)) {
            if (!recovered.recovered() || recovered.frame() != saved) throw new AssertionError("Backup");
            recovered.step(0);
            long image = crc(recovered.rgb());
            for (int i = 0; i < 60; i++) recovered.background();
            if (recovered.frame() != saved + 181 || image != crc(recovered.rgb()))
                throw new AssertionError("Execução sem vídeo");
            recovered.step(0);
            if (recovered.frame() != saved + 182 || image == crc(recovered.rgb()))
                throw new AssertionError("Retorno à projeção");
            System.out.println("Background OK - 180 frames without a framebuffer request");
        }
        System.out.println("OK - vídeo, entrada, áudio, estado entre processos e recuperação do backup");
    }
}
