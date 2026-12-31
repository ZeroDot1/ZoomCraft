// SPDX-License-Identifier: AGPL-3.0-or-later
package org.zerodot1.zoomcraft;

public class GuideBoundsTest {
    private static void near(float actual, float expected) {
        if (Math.abs(actual - expected) > .0001f) throw new AssertionError(actual + " != " + expected);
    }
    public static void main(String[] args) {
        near(GuideBounds.of(0, .16f).top(), 0);
        near(GuideBounds.of(1, .16f).bottom(), 1);
        near(GuideBounds.of(.5f, .16f).top(), .42f);
        near(GuideBounds.of(-1, 0).bottom(), .04f);
        near(GuideBounds.of(2, 2).top(), 0);
        near(GuideBounds.of(Float.NaN, Float.NaN).top(), .42f);
        System.out.println("Reading guide bounds checks passed");
    }
}
