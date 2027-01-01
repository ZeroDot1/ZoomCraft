package org.zerodot1.zoomcraft;

public final class ImageTuningTest {
    private static void check(boolean value) {
        if (!value) throw new AssertionError();
    }
    private static void near(float actual, float expected) {
        check(Math.abs(actual - expected) < .0001f);
    }
    public static void main(String[] args) {
        check(ImageTuning.noiseMode(0, null) == -1);
        check(ImageTuning.noiseMode(0, new int[0]) == -1);
        check(ImageTuning.noiseMode(0, new int[]{0, 1, 2}) == 1);
        check(ImageTuning.noiseMode(0, new int[]{0, 3}) == 3);
        check(ImageTuning.noiseMode(0, new int[]{0}) == 0);
        check(ImageTuning.noiseMode(2, new int[]{1, 2}) == 2);
        check(ImageTuning.noiseMode(2, new int[]{1}) == 1);
        check(ImageTuning.noiseMode(1, new int[]{0, 1}) == 0);
        check(ImageTuning.noiseMode(0, new int[]{2}) == -1);
        near(ImageTuning.sharpness(2, .10f, true), .9f);
        near(ImageTuning.sharpness(2, .35f, true), 2);
        near(ImageTuning.sharpness(2, .10f, false), 2);
        near(ImageTuning.noiseFloor(.10f, true), .012f);
        near(ImageTuning.noiseFloor(.35f, true), 0);
        near(ImageTuning.noiseFloor(.10f, false), 0);
        near(ImageTuning.sharpness(2, Float.NaN, true), 2);
        float previous = 0;
        for (int i = 0; i <= 100; i++) {
            float current = ImageTuning.sharpness(2, i / 100f, true);
            check(current >= previous && current <= 2);
            previous = current;
        }
        System.out.println("Image tuning checks passed");
    }
}
