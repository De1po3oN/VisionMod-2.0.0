package com.visionmod;

import com.mojang.blaze3d.vertex.PoseStack;

/** Camera-space offset in hundredths of a unit. */
public record HandOffset(int x, int y, int z) {
    public static final HandOffset ZERO = new HandOffset(0, 0, 0);

    public HandOffset {
        x = Math.clamp(x, -100, 100);
        y = Math.clamp(y, -100, 100);
        z = Math.clamp(z, -100, 100);
    }

    public void apply(PoseStack pose) {
        if (x != 0 || y != 0 || z != 0) pose.translate(x / 100f, y / 100f, z / 100f);
    }
}
