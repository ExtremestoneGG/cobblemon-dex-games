package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;

/** Sem argumentos usa apenas dados sintéticos. Opcionalmente, informe a pasta das duas ROMs. */
public final class GameProfileTest {
    public static void main(String[] args) throws IOException {
        Path temp = Files.createTempDirectory("cobbleverse-test-");
        Path file = temp.resolve(GameProfile.EMERALD.fileName);
        try {
            reject(temp, "ausente");
            try (RandomAccessFile data = new RandomAccessFile(file.toFile(), "rw")) {
                reject(temp, "Tamanho");
                data.setLength(GameProfile.EMERALD.size);
                reject(temp, "cabeçalho");
                data.seek(0xac);
                data.writeBytes("BPEE");
                reject(temp, "SHA-256");
            }
        } finally {
            Files.deleteIfExists(file);
            Files.delete(temp);
        }
        System.out.println("Validações sintéticas OK");
        if (args.length == 0) return;
        Path roms = Path.of(args[0]);
        for (GameProfile profile : GameProfile.CARTRIDGES) {
            Path actual = profile.verify(roms);
            if (!actual.equals(roms.toAbsolutePath().normalize().resolve(profile.fileName))) {
                throw new AssertionError("Caminho inesperado para " + profile.code);
            }
            String description = profile.describe(roms);
            if (!description.contains(profile.code) || !description.contains(profile.sha256.substring(0, 12))
                    || (profile == GameProfile.BLACK && !description.contains("237 overlays ARM9"))) {
                throw new AssertionError(description);
            }
            System.out.println(description);
        }
    }

    private static void reject(Path dir, String reason) throws IOException {
        try {
            GameProfile.EMERALD.verify(dir);
            throw new AssertionError("ROM inválida aceita para " + reason);
        } catch (IOException expected) {
            if (!expected.getMessage().contains(reason)) throw expected;
        }
    }
}
