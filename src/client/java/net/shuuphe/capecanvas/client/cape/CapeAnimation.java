package net.shuuphe.capecanvas.client.cape;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;

final class CapeAnimation {
    private final NativeImage[] frames;
    private final int[] delaysMs;
    private final DynamicTexture texture;
    private int frame = 0;
    private long frameStart = System.nanoTime();

    CapeAnimation(NativeImage[] frames, int[] delaysMs, DynamicTexture texture) {
        this.frames = frames;
        this.delaysMs = delaysMs;
        this.texture = texture;
    }

    DynamicTexture texture() {
        return texture;
    }

    void tick() {
        long now = System.nanoTime();
        boolean changed = false;
        int guard = 0;
        while (guard++ < frames.length && (now - frameStart) / 1_000_000L >= delaysMs[frame]) {
            frameStart += delaysMs[frame] * 1_000_000L;
            frame = (frame + 1) % frames.length;
            changed = true;
        }
        if (guard > frames.length) {
            frameStart = now;
        }
        NativeImage pixels = texture.getPixels();
        if (changed && pixels != null) {
            pixels.copyFrom(frames[frame]);
            texture.upload();
        }
    }

    void close() {
        for (NativeImage f : frames) {
            f.close();
        }
    }
}