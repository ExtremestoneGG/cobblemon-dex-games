package io.github.extremestonegg.cobbleverse;

/** One shared mesh. Each quad carries x, y, u, v in counterclockwise order. */
final class DisplayMesh {
    static final float SCALE = 3.30f / 240;
    static final int RADIUS = 4;
    static final int STEPS = 40;
    private DisplayMesh() {}

    static boolean contains(double side, double vertical) {
        double x = Math.max(0, Math.abs(side / SCALE) - (120 - RADIUS));
        double y = Math.max(0, Math.abs(vertical / SCALE) - (80 - RADIUS));
        return x*x + y*y <= RADIUS*RADIUS;
    }

    // A small phosphor spot opens into a horizontal beam, then reveals the picture.
    // Only the clipping contour changes. The original texel positions remain fixed.
    static float[] opening(int step) {
        double t = Math.clamp(step / (double) STEPS, 0, 1);
        double w = smooth(t / .43), h = smooth((t - .39) / .61);
        float width = (float) (12 + 228*w);
        float height = (float) (12 - 5*w + 153*h);
        return rounded(width, height, h == 0 ? height * .5f : Math.min(RADIUS, height * .5f), 10);
    }

    private static double smooth(double t) {
        t = Math.clamp(t, 0, 1);
        return t*t*(3 - 2*t);
    }

    static float[] rounded(float width, float height, float radius, int segments) {
        if (segments < 1 || radius < 1 || 2 * radius > Math.min(width, height))
            throw new IllegalArgumentException();
        int strips = 2 * segments + 1;
        float[] data = new float[strips * 16];
        float half = width * .5f, top = height * .5f;
        float x = half - radius, y = top;
        for (int i = 1, p = 0; i <= strips; i++) {
            boolean upper = i <= segments;
            double angle = (upper ? segments - i : i - segments - 1) * Math.PI / (2 * segments);
            float nextX = half - radius + radius * (float) Math.cos(angle);
            float nextY = (upper ? 1 : -1) * (top - radius + radius * (float) Math.sin(angle));
            p = vertex(data, p, -x, y);
            p = vertex(data, p, -nextX, nextY);
            p = vertex(data, p, nextX, nextY);
            p = vertex(data, p, x, y);
            x = nextX;
            y = nextY;
        }
        return data;
    }

    private static int vertex(float[] data, int p, float x, float y) {
        data[p++] = x;
        data[p++] = y;
        data[p++] = .5f + x / 240;
        data[p++] = .5f - y / 160;
        return p;
    }

    // Inner and outer vertices on the right half, travelled from top centre to bottom centre.
    static float[] trace() {
        final float stroke = 2;
        float[] path = new float[24 * 5];
        for (int i = 0; i < 24; i++) {
            boolean end = i == 0 || i == 23;
            int side = i < 12 ? 1 : -1;
            double a = end ? 0 : (i < 12 ? i - 1 : 22 - i) * Math.PI / 20;
            float x = (float) Math.sin(a), y = side * (float) Math.cos(a);
            int p = i * 5;
            path[p] = end ? 0 : 120 - RADIUS + RADIUS*x;
            path[p+1] = side*(80 - RADIUS) + RADIUS*y;
            path[p+2] = path[p] + x*stroke;
            path[p+3] = path[p+1] + y*stroke;
            if (i != 0) path[p+4] = path[p-1] + (float) Math.hypot(path[p]-path[p-5],path[p+1]-path[p-4]);
        }
        return path;
    }
}
