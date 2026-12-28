package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

public final class NativeBridgeTest {
    public static void main(String[] args) throws Exception {
        if (!NativeBridge.load() || NativeBridge.abiVersion() != 1)
            throw new AssertionError(NativeBridge.error());
        Path dir = Files.createTempDirectory("cv-ação-");
        try {
            for (GameProfile p : GameProfile.CARTRIDGES) {
                Path file = dir.resolve(p.fileName);
                try {
                    Files.write(file, new byte[10]);
                    reject(file);
                    byte[] header = new byte[192];
                    Files.write(file, header);
                    reject(file);
                    System.arraycopy(p.code.getBytes(StandardCharsets.US_ASCII), 0, header,
                            p.ds() ? 12 : 172, 4);
                    Files.write(file, header);
                    if (!NativeBridge.inspect(file.toString()).startsWith(p.code)) throw new AssertionError(p);
                } finally { Files.deleteIfExists(file); }
            }
        } finally { Files.deleteIfExists(dir); }

        var paths=new java.util.HashSet<Path>();
        var origins=new java.util.HashSet<Integer>();
        var owner=new java.util.UUID(0,1);
        for(var profile:GameProfile.GBA){
            var path=profile.folder(dir,owner);
            if(!paths.add(path) || !origins.add(profile.gameId()) || !path.toString().contains(profile.sha256)
                    || path.equals(profile.folder(dir,new java.util.UUID(0,2))))
                throw new AssertionError("Colisão de campanha ou jogador");
        }
        if(paths.size()!=5 || GameProfile.GBA.contains(GameProfile.BLACK))throw new AssertionError("Biblioteca GBA");
        byte[] party=new byte[603],boxes=new byte[33600],original=new byte[14],other=new byte[14];
        other[10]=1;
        var one=new EmeraldLive.View(0x020300a4,party,boxes,original);
        if(one.same(new EmeraldLive.View(one.address(),party,boxes,other)))throw new AssertionError("Treinador mudou");
        System.out.println("Cinco campanhas GBA separadas e troca de treinador detectada");
        for (String bad : new String[] {"", "bad\n", "a".repeat(1100) + "\n",
                "{\"ok\":true,\"rate\":65536,\"count\":1,\"samples_generated\":1,\"data\":\"a\"}\n",
                "{\"ok\":true,\"rate\":65536,\"count\":1,\"samples_generated\":1,\"data\":\"abcz\"}\n"}) {
            var protocol = new Gen3Protocol(new ByteArrayInputStream(bad.getBytes(StandardCharsets.US_ASCII)),
                    OutputStream.nullOutputStream());
            try {
                protocol.audio(new byte[8192]);
                throw new AssertionError("Aceitou áudio inválido");
            } catch (IOException expected) { /* rejected */ }
        }
        System.out.println("JNI e rejeição de dados inválidos OK");
    }

    private static void reject(Path path) {
        if (!NativeBridge.inspect(path.toString()).startsWith("ERROR:")) throw new AssertionError(path);
    }
}
