package net.shuuphe.capecanvas.client.cape;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

// one texture per frame, and animating just means handing out the id of the current one. still pictures have 1 frame
final class CapeAnimation {
    private final List<Identifier> ids = new ArrayList<>();
    private final List<TextureResources> textures = new ArrayList<>();
    private final int[] delaysMs;
    private int frame = 0;
    private long frameStart = System.nanoTime();

    CapeAnimation(Identifier base, List<BufferedImage> images, int[] delaysMs, String label) throws IOException {
        this.delaysMs = delaysMs;
        TextureManager textureManager = Minecraft.getInstance().getTextureManager();
        try {
            for (BufferedImage image : images) {
                Identifier id = base.withSuffix("/" + ids.size());
                // the pixels get copied to the gpu right away, so the image can be closed after
                try (NativeImage pixels = toNative(image)) {
                    TextureResources texture = TextureResources.from2dImage(() -> label, pixels,
                            RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                    textureManager.registerProvider(id, new ExternalTextureProvider(texture));
                    ids.add(id);
                    textures.add(texture);
                }
            }
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    Identifier id() {
        return ids.get(frame);
    }

    void tick() {
        if (ids.size() < 2) {
            return;
        }
        long now = System.nanoTime();
        int guard = 0;
        while (guard++ < ids.size() && (now - frameStart) / 1_000_000L >= delaysMs[frame]) {
            frameStart += delaysMs[frame] * 1_000_000L;
            frame = (frame + 1) % ids.size();
        }
        if (guard > ids.size()) {
            frameStart = now;
        }
    }

    void close() {
        TextureManager textureManager = Minecraft.getInstance().getTextureManager();
        ids.forEach(textureManager::release);
        textures.forEach(TextureResources::close);
        ids.clear();
        textures.clear();
    }

    private static NativeImage toNative(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return NativeImage.read(new ByteArrayInputStream(out.toByteArray()));
    }
}