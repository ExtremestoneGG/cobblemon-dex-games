package io.github.extremestonegg.cobbleverse;

import java.io.IOException;

/** Called from the session worker only. Buffers belong to the engine until the next step. */
interface GameRuntime extends AutoCloseable, RosterPort {
    void background() throws IOException;
    boolean recovered();
    void step(int pressedButtons) throws IOException;
    byte[] rgb();
    byte[] pcm();
    int audioBytes();
    long frame();
    void checkpoint() throws IOException;
    @Override void close() throws IOException;
}
interface RosterPort {
    DexFlags.Snapshot dex(EmeraldLive.View at)throws IOException;
    boolean register(EmeraldLive.View at,DexFlags.Scan scan)throws IOException;
    EmeraldLive.View roster() throws IOException;
    boolean applyRoster(EmeraldLive.View before,EmeraldLive.View after) throws IOException;
    long frame();
}
