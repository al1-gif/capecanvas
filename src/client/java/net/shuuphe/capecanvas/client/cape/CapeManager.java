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

    private CapeManager() {
    }

    public static boolean isActive() {
        return active;
    }

    public static Identifier getTextureId() {
        return TEXTURE_ID;
    }

    public static void reload() {
        Minecraft mc = Minecraft.getInstance();
        active = false;

        if (registered) {
            mc.getTextureManager().release(TEXTURE_ID);
            registered = false;
        }

        Path file = CapeStorage.getSelectedFile();
        if (file == null) {
            return;
        }

        try {
            NativeImage image = toNative(CapeImage.load(file, EQUIPPED_MAX_SCALE));
            DynamicTexture texture = new DynamicTexture(() -> "capecanvas cape " + file.getFileName(), image);
            mc.getTextureManager().register(TEXTURE_ID, texture);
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
        Minecraft mc = Minecraft.getInstance();
        for (Identifier id : previewIds) {
            mc.getTextureManager().release(id);
        }
        previewIds.clear();

        files = CapeStorage.list();
        List<Preview> loaded = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            Path file = files.get(i);
            Identifier id = Identifier.fromNamespaceAndPath("capecanvas", "cape/preview_" + i);
            try {
                NativeImage image = toNative(CapeImage.backFace(CapeImage.load(file, THUMB_MAX_SCALE), THUMB_W, THUMB_H));
                int width = image.getWidth();
                int height = image.getHeight();
                DynamicTexture texture = new DynamicTexture(() -> "capecanvas preview " + file.getFileName(), image);
                mc.getTextureManager().register(id, texture);
                previewIds.add(id);
                loaded.add(new Preview(id, width, height));
            } catch (IOException | RuntimeException e) {
                CapeCanvasClient.LOGGER.warn("Couldn't load cape {}", file, e);
                loaded.add(null);
            }
        }
        previews = loaded;
    }

    public static Preview getModelPreview() {
        return modelPreview;
    }

    public static void setModelPreview(Path file, int scale) {
        Minecraft mc = Minecraft.getInstance();
        if (modelPreview != null) {
            mc.getTextureManager().release(MODEL_ID);
            modelPreview = null;
        }
        try {
            BufferedImage cape = file == null ? loadPlaceholder(scale) : CapeImage.load(file, scale);
            if (cape == null) {
                return;
            }
            NativeImage image = toNative(cape);
            int width = image.getWidth();
            int height = image.getHeight();
            DynamicTexture texture = new DynamicTexture(() -> "capecanvas model preview", image);
            mc.getTextureManager().register(MODEL_ID, texture);
            modelPreview = new Preview(MODEL_ID, width, height);
        } catch (IOException | RuntimeException e) {
            CapeCanvasClient.LOGGER.warn("Couldn't load cape {}", file, e);
        }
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