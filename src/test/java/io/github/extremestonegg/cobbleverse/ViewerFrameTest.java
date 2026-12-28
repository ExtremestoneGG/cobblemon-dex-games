package io.github.extremestonegg.cobbleverse;

import java.util.Arrays;
import java.util.Random;

public final class ViewerFrameTest {
    public static void main(String[] args) {
        ViewerFrame codec = new ViewerFrame();
        byte[] input = new byte[240*160*3], output = new byte[input.length];
        Arrays.fill(input, (byte)255);
        byte[] solid = codec.encode(input);
        if (solid[0] != 1 || !ViewerFrame.decode(solid, output) || !Arrays.equals(input, output))
            throw new AssertionError("Solid frame");
        new Random(42).nextBytes(input);
        byte[] noisy = codec.encode(input);
        if (noisy[0] != 0 || noisy.length > ViewerFrame.MAX_BYTES || !ViewerFrame.decode(noisy, output))
            throw new AssertionError("Size cap");
        for (int y=0; y<160; y++) for (int x=0; x<240; x++) for (int c=0; c<3; c++) {
            int actual = output[(y*240+x)*3+c] & 255;
            int expected = input[((y & ~1)*240+(x & ~1))*3+c] & 255;
            if (Math.abs(actual-expected)>8) throw new AssertionError("Bad RGB");
        }
        for (byte[] bad : new byte[][] { {}, {1,0,0,0}, {1,1,0,0}, {2}, new byte[24577],
                Arrays.copyOf(solid,solid.length-3), Arrays.copyOf(noisy,noisy.length+1) }) {
            if (ViewerFrame.decode(bad, output)) throw new AssertionError("Invalid packet");
        }
        System.out.println("ViewerFrame OK | " + solid.length + " / " + noisy.length + " bytes");
    }
}