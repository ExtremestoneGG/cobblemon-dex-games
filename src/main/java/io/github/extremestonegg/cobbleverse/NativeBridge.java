package io.github.extremestonegg.cobbleverse;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public final class NativeBridge {
    private NativeBridge() {}
    private static String error;
    private static boolean loaded;
    public static synchronized boolean load() {
        if (loaded) return true;
        if (error != null) return false;
        try {
            String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
            String arch = System.getProperty("os.arch").toLowerCase(Locale.ROOT);
            if (!arch.equals("amd64") && !arch.equals("x86_64"))
                throw new IllegalStateException("Only x86-64 is packaged");
            String name = os.contains("win") ? "cobbleverse_native.dll" :
                os.contains("linux") ? "libcobbleverse_native.so" : null;
            if (name == null) throw new IllegalStateException("Unsupported OS");
            try (InputStream in = NativeBridge.class.getResourceAsStream("/native/" + name)) {
                if (in == null) throw new IllegalStateException("Native library not packaged");
                Path lib = Files.createTempDirectory("cobbleverse-native-").resolve(name);
                Files.copy(in, lib);
                lib.toFile().deleteOnExit();
                System.load(lib.toAbsolutePath().toString());
            }
            if (abiVersion() != 1) throw new IllegalStateException("Unexpected ABI");
            loaded = true;
        } catch (Exception | LinkageError ex) { error = ex.toString(); }
        return loaded;
    }
    public static String error() { return error; }
    public static native int abiVersion();
    public static native String inspect(String path);
}
