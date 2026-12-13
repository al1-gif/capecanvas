package net.shuuphe.capecanvas.client.cape;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.shuuphe.capecanvas.client.CapeCanvasClient;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// loads cape pictures into textures: the equipped cape, the grid thumbnails and the cape on the model preview
public final class CapeManager {
    public record Preview(Identifier id, int width, int height) {
    }

    private static final Identifier TEXTURE_ID = Identifier.fromNamespaceAndPath("capecanvas", "cape/selected");
    private static final int EQUIPPED_MAX_SCALE = 64;
    private static final int THUMB_MAX_SCALE = 16;
    private static final int THUMB_ANIM_SCALE = 6;
    private static final int ANIM_MAX_SCALE = 8;
    private static final int THUMB_W = 60;
    private static final int THUMB_H = 96;
    private static final String PLACEHOLDER = "/assets/capecanvas/textures/capecanvas_temp.png";
    private static final Identifier MODEL_ID = Identifier.fromNamespaceAndPath("capecanvas", "cape/model_preview");
    private static final List<Identifier> previewIds = new ArrayList<>();
    private static List<Path> files = List.of();
    private static List<Preview> previews = List.of();
    private static Preview modelPreview = null;
    private static boolean registered = false;
    private static boolean active = false;
    private static CapeAnimation equippedAnim = null;
    private static CapeAnimation previewAnim = null;
    private static final List<CapeAnimation> thumbAnims = new ArrayList<>();
    private static boolean thumbsAnimating = false;
    private static long previewStamp = Long.MIN_VALUE;

    private record Loaded(int width, int height, CapeAnimation anim) {
    }

    private CapeManager() {
    }

    public static boolean isActive() {
        return active;
    }

    public static Identifier getTextureId() {
        return TEXTURE_ID;
    }

    public static void tick() {
        if (equippedAnim != null) {
            equippedAnim.tick();
        }
        if (previewAnim != null) {
            previewAnim.tick();
        }
        if (thumbsAnimating) {
            for (CapeAnimation anim : thumbAnims) {
                anim.tick();
            }
        }
    }

    public static void setThumbsAnimating(boolean animating) {
        thumbsAnimating = animating;
    }

    public static void reload() {
        Minecraft mc = Minecraft.getInstance();
        active = false;

        if (registered) {
            mc.getTextureManager().release(TEXTURE_ID);
            registered = false;
        }
        if (equippedAnim != null) {
            equippedAnim.close();
            equippedAnim = null;
        }

        Path file = CapeStorage.getSelectedFile();
        if (file == null) {
            return;
        }

        try {
            equippedAnim = registerCape(mc, TEXTURE_ID, file, EQUIPPED_MAX_SCALE, "capecanvas cape " + file.getFileName()).anim();
            registered = true;
            active = true;
        } catch (IOException | RuntimeException e) {
            CapeCanvasClient.LOGGER.error("Couldn't load cape {}", file, e);
        }
    }

    public static int count() {
        return files.size();
    }

    public static Path getFile(int index) {
        return index >= 0 && index < files.size() ? files.get(index) : null;
    }

    public static int indexOf(Path file) {
        return files.indexOf(file);
    }

    public static Preview getPreview(int index) {
        return index >= 0 && index < previews.size() ? previews.get(index) : null;
    }

    public static void reloadPreviews() {
        long stamp = CapeStorage.stamp();
        if (stamp == previewStamp && !previews.isEmpty()) {
            files = CapeStorage.list();
            return;
        }
        previewStamp = stamp;

        Minecraft mc = Minecraft.getInstance();
        for (Identifier id : previewIds) {
            mc.getTextureManager().release(id);
        }
        previewIds.clear();
        for (CapeAnimation anim : thumbAnims) {
            anim.close();
        }
        thumbAnims.clear();

        files = CapeStorage.list();
        List<Preview> loaded = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            Path file = files.get(i);
            Identifier id = Identifier.fromNamespaceAndPath("capecanvas", "cape/preview_" + i);
            try {
                loaded.add(registerThumb(mc, id, file));
                previewIds.add(id);
            } catch (IOException | RuntimeException e) {
                CapeCanvasClient.LOGGER.warn("Couldn't load cape {}", file, e);
                loaded.add(null);
            }
        }
        previews = loaded;
    }

    private static Preview registerThumb(Minecraft mc, Identifier id, Path file) throws IOException {
        String label = "capecanvas preview " + file.getFileName();
        CapeImage.Animation animation = CapeImage.loadAnimation(file, THUMB_ANIM_SCALE);
        if (animation == null) {
            NativeImage image = toNative(CapeImage.backFace(CapeImage.load(file, THUMB_MAX_SCALE), THUMB_W, THUMB_H));
            Preview preview = new Preview(id, image.getWidth(), image.getHeight());
            mc.getTextureManager().register(id, new DynamicTexture(() -> label, image));
            return preview;
        }

        List<BufferedImage> source = animation.frames();
        NativeImage[] frames = new NativeImage[source.size()];
        for (int i = 0; i < frames.length; i++) {
            frames[i] = toNative(CapeImage.backFace(source.get(i), THUMB_W, THUMB_H));
        }
        NativeImage first = toNative(CapeImage.backFace(source.get(0), THUMB_W, THUMB_H));
        Preview preview = new Preview(id, first.getWidth(), first.getHeight());
        DynamicTexture texture = new DynamicTexture(() -> label, first);
        mc.getTextureManager().register(id, texture);
        thumbAnims.add(new CapeAnimation(frames, animation.delaysMs(), texture));
        return preview;
    }

    public static Preview getModelPreview() {
        return modelPreview;
    }

    public static void setModelPreview(Path file, int scale) {
        Minecraft mc = Minecraft.getInstance();
        clearModelPreview();
        try {
            Loaded loaded;
            if (file == null) {
                BufferedImage cape = loadPlaceholder(scale);
                if (cape == null) {
                    return;
                }
                NativeImage image = toNative(cape);
                loaded = new Loaded(image.getWidth(), image.getHeight(), null);
                mc.getTextureManager().register(MODEL_ID, new DynamicTexture(() -> "capecanvas model preview", image));
            } else {
                loaded = registerCape(mc, MODEL_ID, file, scale, "capecanvas model preview");
            }
            previewAnim = loaded.anim();
            modelPreview = new Preview(MODEL_ID, loaded.width(), loaded.height());
        } catch (IOException | RuntimeException e) {
            CapeCanvasClient.LOGGER.warn("Couldn't load cape {}", file, e);
        }
    }

    public static void clearModelPreview() {
        if (modelPreview != null) {
            Minecraft.getInstance().getTextureManager().release(MODEL_ID);
            modelPreview = null;
        }
        if (previewAnim != null) {
            previewAnim.close();
            previewAnim = null;
        }
    }

    private static Loaded registerCape(Minecraft mc, Identifier id, Path file, int scale, String label) throws IOException {
        CapeImage.Animation animation = CapeImage.loadAnimation(file, Math.min(scale, ANIM_MAX_SCALE));
        if (animation == null) {
            NativeImage image = toNative(CapeImage.load(file, scale));
            int width = image.getWidth();
            int height = image.getHeight();
            mc.getTextureManager().register(id, new DynamicTexture(() -> label, image));
            return new Loaded(width, height, null);
        }

        List<BufferedImage> source = animation.frames();
        NativeImage[] frames = new NativeImage[source.size()];
        for (int i = 0; i < frames.length; i++) {
            frames[i] = toNative(source.get(i));
        }
        NativeImage first = toNative(source.get(0));
        int width = first.getWidth();
        int height = first.getHeight();
        DynamicTexture texture = new DynamicTexture(() -> label, first);
        mc.getTextureManager().register(id, texture);
        return new Loaded(width, height, new CapeAnimation(frames, animation.delaysMs(), texture));
    }

    private static BufferedImage loadPlaceholder(int scale) throws IOException {
        try (InputStream in = CapeManager.class.getResourceAsStream(PLACEHOLDER)) {
            if (in == null) {
                CapeCanvasClient.LOGGER.warn("Missing {}", PLACEHOLDER);
                return null;
            }
            return CapeImage.toCape(ImageIO.read(in), scale);
        }
    }

    private static NativeImage toNative(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return NativeImage.read(new ByteArrayInputStream(out.toByteArray()));
    }
}