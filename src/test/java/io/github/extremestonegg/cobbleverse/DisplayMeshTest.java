package io.github.extremestonegg.cobbleverse;

public final class DisplayMeshTest {
    public static void main(String[] args) {
        int radius = DisplayMesh.RADIUS;
        float[] mesh = DisplayMesh.rounded(240, 160, radius, 10);
        double area = 0;
        for (int p = 0; p < mesh.length; p += 16) {
            if (p > 0 && (mesh[p] != mesh[p - 12] || mesh[p+1] != mesh[p - 11]))
                throw new AssertionError("Gap between strips");
            for (int i = p; i < p + 16; i += 4) {
                float x = mesh[i], y = mesh[i+1];
                if (Math.abs(x) > 120 || Math.abs(y) > 80 ||
                        Math.abs((mesh[i+2] - .5) * 240 - x) > .0001 ||
                        Math.abs((.5 - mesh[i+3]) * 160 - y) > .0001)
                    throw new AssertionError("Texture distortion");
                int j = i == p+12 ? p : i+4;
                area += (x * mesh[j+1] - y * mesh[j]) * .5;
            }
        }
        if (Math.abs(area - (240 * 160 - (4 - Math.PI) * radius * radius)) > 1)
            throw new AssertionError("Rounded surface area " + area);
        if (!java.util.Arrays.equals(mesh, DisplayMesh.opening(DisplayMesh.STEPS)))
            throw new AssertionError("Wrong final aperture");
        for (int i = 0; i <= DisplayMesh.STEPS; i++) {
            float[] frame = DisplayMesh.opening(i);
            for (int j = 0; j < frame.length; j+=4) {
                if (!Float.isFinite(frame[j]) || !Float.isFinite(frame[j+1])
                        || frame[j+2] < 0 || frame[j+2] > 1 || frame[j+3] < 0 || frame[j+3] > 1)
                    throw new AssertionError("Bad opening frame " + i);
            }
        }
        if (!DisplayMesh.contains(0,0) || !DisplayMesh.contains(-1.6, .4) || !DisplayMesh.contains(1.62, 1.07)
                || DisplayMesh.contains(1.64,1.09) || DisplayMesh.contains(-1.66,0)
                || DisplayMesh.contains(0,-1.11)) throw new AssertionError("Rounded hit area");
        float[] outline = DisplayMesh.trace();
        for (int i = 0; i < outline.length; i+=5) {
            if (Math.abs(Math.hypot(outline[i]-outline[i+2],outline[i+1]-outline[i+3])-2) > .001
                    || i>0 && outline[i+4] <= outline[i-1]) throw new AssertionError("Focus outline");
        }
        System.out.println("DisplayMesh OK | continuous edges and unscaled image");
    }
}
