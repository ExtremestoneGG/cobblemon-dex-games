package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import static io.github.extremestonegg.cobbleverse.DsBridge.*;
import static io.github.extremestonegg.cobbleverse.EmeraldLive.*;

/** Opt-in integration test for local QA checkpoints. No Minecraft, world, input or network. */
public final class DsLiveTest {
    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    /** Use the production DS worker and mapped transport. Each boot has a separate JVM. */
    private static final class Worker implements AutoCloseable {
        final DsBridge bridge;
        final Process child;
        Worker(Path root, UUID player, GameProfile game, String label) throws IOException {
            Path map = Files.createTempFile(root, "bridge-", ".map");
            map.toFile().deleteOnExit();
            bridge = new DsBridge(map, true, game);
            bridge.set(VOLUME, 0);
            bridge.set(MODE, HIDDEN);
            child = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "javaw.exe").toString(),
                    "-Djava.awt.headless=true", "-Xmx160m", "-XX:ActiveProcessorCount=2",
                    "-cp", System.getProperty("java.class.path"), DsWorker.class.getName(),
                    root.toString(), player.toString(), Long.toString(ProcessHandle.current().pid()),
                    map.toString(), game.name())
                    .redirectErrorStream(true).redirectOutput(root.resolve(label + ".log").toFile()).start();
        }
        boolean request(int action) throws Exception {
            int id = bridge.get(REQUEST) + 1;
            bridge.set(ACTION, action);
            bridge.set(REQUEST, id);
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            while (bridge.get(RESPONSE) != id) {
                check(child.isAlive() && bridge.get(STATE) >= 0, "DS worker stopped");
                check(System.nanoTime() < end, "DS worker timed out");
                Thread.sleep(2);
            }
            check(bridge.get(RESULT) >= 0, "DS operation failed");
            return bridge.get(RESULT) == 1;
        }
        View read() throws Exception {
            // Gen IV can open a record for one frame even on an idle map.
            View previous = null;
            for (int i = 0; i < 90; i++) {
                if (!request(1)) { previous = null; continue; }
                View current = bridge.roster(FIRST);
                if (current.same(previous)) return current;
                previous = current;
            }
            throw new AssertionError("A checkpoint with a playable, idle party is required");
        }
        boolean commit(View original, View target) throws Exception {
            bridge.roster(FIRST, original);
            bridge.roster(SECOND, target);
            return request(2);
        }
        View apply(View before, EmeraldSave.Tables t, Edit... edits) throws Exception {
            var planned = BlackRoster.plan(before, t, List.of(edits), BlackRoster.read(before, t));
            for (int i = 0; !commit(before, planned); i++) {
                check(i < 3 && before.same(read()), "Conflicting edit, unable to retry");
            }
            View actual = read();
            check(planned.same(actual), "Worker returned different records");
            return actual;
        }
        @Override public void close() throws Exception {
            bridge.set(MODE, STOP);
            check(child.waitFor(30, TimeUnit.SECONDS), "DS worker did not close");
            check(child.exitValue() == 0 && bridge.get(STATE) == 3, "DS checkpoint not confirmed");
        }
    }
    private static Edit to(CampaignPokemon p, int slot) {
        return new Edit(p.source(), slot, p.level(), p.experience());
    }
    private static void verify(Path root, UUID player, GameProfile game) throws Exception {
        try (var codec = new BlackCodec(root, game)) {
            var t = new EmeraldSave.Tables(game, codec);
            View expected;
            DexFlags.Snapshot flags;
            int dex;
            try (var w = new Worker(root, player, game, "mutate")) {
                View original = w.read();
                var party = BlackRoster.read(original, t);
                check(party.size() == 2 && party.getLast().slot() == 1, "Expected two members and an empty PC");
                var first = party.getFirst();
                var starter = party.getLast();
                dex = starter.dex();
                int last = 5 + game.boxCount() * 30;
                var boxed = w.apply(original, t, to(first, 0), to(starter, last));
                var stored = BlackRoster.read(boxed, t).getLast();
                check(stored.slot() == last && stored.source().equals(starter.source()), "Wrong PC occupant");
                check(!w.commit(original, original), "Stale request unexpectedly accepted");
                check(boxed.same(w.read()), "Rejected request changed the party");
                var swapped = w.apply(boxed, t, to(first, 1), to(stored, 0));
                var current = BlackRoster.read(swapped, t);
                check(current.getFirst().source().equals(starter.source())
                        && current.getLast().source().equals(first.source()), "Party order or identity changed");
                check(Arrays.equals(original.boxes(), swapped.boxes()), "PC changed outside transfer");
                var active = current.getFirst();
                var attrs = EmeraldAttributes.read(active, t);
                attrs[EmeraldAttributes.LEVEL] = active.level() + 1;
                attrs[EmeraldAttributes.HP] = 9;
                attrs[EmeraldAttributes.STATUS] = 8;
                attrs[EmeraldAttributes.FRIEND] = active.friendship() == 83 ? 84 : 83;
                attrs[EmeraldAttributes.ITEM] = 149;
                attrs[EmeraldAttributes.MOVE] = EmeraldAttributes.skill(active.moves()[0], 1, 0);
                var patch = BlackRoster.patch(active, t, attrs, "Teste", UUID.randomUUID());
                var edit = new Edit(active.source(), 0, active.level() + 1, 0, null, patch);
                expected = w.apply(swapped, t, edit, to(first, 1));
                var changed = BlackRoster.read(expected, t).getFirst();
                check(changed.source().equals(starter.source()) && changed.level() == starter.level() + 1
                        && changed.hp() == 9 && changed.status() == 8 && changed.held() == 149
                        && changed.friendship() == attrs[EmeraldAttributes.FRIEND] && changed.pp()[0] == 1
                        && changed.nickname().equals("Teste"), "Party attributes changed unexpectedly");
                var before = w.bridge.discoveries();
                int unseen = before.known().nextClearBit(1);
                check(unseen <= (game.gen4() ? 493 : 649), "Expected at least one unknown species");
                w.bridge.set(DsBridge.DEX, unseen);
                check(w.request(3) && expected.same(w.read()), "Scan failed or modified the party");
                flags = w.bridge.discoveries();
                before.known().set(unseen);
                check(flags.equals(before), "Scan changed capture flags or unrelated sightings");
            }
            try (var w = new Worker(root, player, game, "resume")) {
                check(expected.same(w.read()), "Party, PC or trainer changed across restart");
                check(flags.equals(w.bridge.discoveries()), "Scan not persisted across restart");
                check(w.bridge.get(STATE) == 1, "Worker fell back to an older checkpoint");
            }
            System.out.println("PASS " + game + " dex=" + dex + " lastBox=" + game.boxCount()
                    + " party/PC/party, stale write, attributes, sighting, restart");
        }
    }
    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected QA root, player UUID and DS game");
        Path fixtures = Path.of(args[0]);
        UUID player = UUID.fromString(args[1]);
        var game = GameProfile.valueOf(args[2]);
        check(game.ds(), "Expected a DS game");
        Path base = Files.createDirectories(Path.of(".gradle", "box", "ds-live"));
        Path root = Files.createTempDirectory(base, game.name() + "-").toAbsolutePath();
        System.out.println("Isolated test directory " + root);
        Path source = DsCore.directory(fixtures, player, game);
        Path copy = Files.createDirectories(DsCore.directory(root, player, game));
        Files.copy(source.resolve("current.cv"), copy.resolve("current.cv"));
        Path rom = Files.createDirectories(root.resolve("roms")).resolve(game.fileName);
        try {
            Files.copy(fixtures.resolve("roms").resolve(game.fileName), rom);
            verify(root, player, game);
        } finally {
            Files.deleteIfExists(rom);
        }
    }
}
