package io.github.extremestonegg.cobbleverse;

import java.io.IOException;

/** Called only between engine frames. A missing snapshot means the field is not ready. */
interface BagPort {
    int LIMIT=1024;
    /** Indexed by the native item ID. Negative entries cannot be transferred. */
    int[] counts() throws IOException;
    /** Add delta only if the native count is still expected. Never truncate.
     * A false result means no change. After an exception the caller must reread
     * the cartridge before granting or returning items, never retry the write. */
    boolean change(int id,int expected,int delta) throws IOException;
}
