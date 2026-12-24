package net.shuuphe.capecanvas.client.cape;

import net.minecraft.resources.Identifier;
import net.shuuphe.capecanvas.client.CapeCanvasClient;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

// loads cape pictures into textures: the equipped cape, the grid thumbnails and the cape on the model preview
public final class CapeManager {
    private static final Identifier TEXTURE_ID = Identifier.fromNamespaceAndPath("capecanvas", "cape/selected");
    private static final int EQUIPPED_MAX_SCALE = 64;
    private static final int THUMB_MAX_SCALE = 16;
    private static final int THUMB_ANIM_SCALE = 6;
    private static final int ANIM_MAX_SCALE = 8;
    private static final int THUMB_W = 60;
    private static final int THUMB_H = 96;
    private static final String PLACEHOLDER = "/assets/capecanvas/textures/capecanvas_temp.png";
    private static final Identifier MODEL_ID = Identifier.fromNamespaceAndPath("capecanvas", "cape/model_preview");
    private static List<Path> files = List.of();
    private static List<CapeAnimation> previews = List.of();
    private static CapeAnimation equipped = null;
    private static CapeAnimation model = null;
    private static boolean thumbsAnimating = false;

    private record Thumb(long modified, CapeAnimation texture) {
    }

    private static final Map<Path, Thumb> thumbs = new HashMap<>();
    private static int nextThumbId = 0;

    private CapeManager() {
    }

    public static boolean isActive() {
        return equipped != null;
    }

    // changes while a gif plays, so ask every frame
    public static Identifier getTextureId() {
        return equipped == null ? null : equipped.id();
    }

    public static void tick() {
        if (equipped != null) {
            equipped.tick();
        }
        if (model != null) {
            model.tick();
        }
        if (thumbsAnimating) {
            for (Thumb thumb : thumbs.values()) {
                if (thumb.texture() != null) {
                    thumb.texture().tick();
                }
            }
        }
    }

    public static void setThumbsAnimating(boolean animating) {
        thumbsAnimating = animating;
    }

    public static void reload() {
        if (equipped != null) {
            equipped.close();
            equipped = null;
        }

        Path file = CapeStorage.getSelectedFile();
        if (file == null) {
            return;
        }

        try {
            equipped = loadCape(TEXTURE_ID, file, EQUIPPED_MAX_SCALE, "capecanvas cape " + file.getFileName());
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

    public static Identifier getPreview(int index) {
        CapeAnimation preview = index >= 0 && index < previews.size() ? previews.get(index) : null;
        return preview == null ? null : preview.id();
    }

    // rescanw the capes and makes a thumbnail for each file reusing the ones already loaded unless the file is changed or new
    public static void reloadPreviews() {
        files = CapeStorage.list();

        Set<Path> present = new HashSet<>(files);
        Iterator<Map.Entry<Path, Thumb>> it = thumbs.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Path, Thumb> entry = it.next();
            if (!present.contains(entry.getKey())) {
                freeThumb(entry.getValue());
                it.remove();
            }
        }

        List<CapeAnimation> loaded = new ArrayList<>();
        for (Path file : files) {
            long modified = modifiedTime(file);
            Thumb thumb = thumbs.get(file);
            if (thumb != null && thumb.modified() != modified) {
                freeThumb(thumb);
                thumb = null;
            }
            if (thumb == null) {
                thumb = loadThumb(file, modified);
                thumbs.put(file, thumb);
            }
            loaded.add(thumb.texture());
        }
        previews = loaded;
    }

    private static long modifiedTime(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    private static void freeThumb(Thumb thumb) {
        if (thumb.texture() != null) {
            thumb.texture().close();
        }
    }

    private static Thumb loadThumb(Path file, long modified) {
        Identifier id = Identifier.fromNamespaceAndPath("capecanvas", "cape/preview_" + nextThumbId++);
        String label = "capecanvas preview " + file.getFileName();
        try {
            CapeImage.Animation animation = CapeImage.loadAnimation(file, THUMB_ANIM_SCALE);
            List<BufferedImage> source = animation == null
                    ? List.of(CapeImage.load(file, THUMB_MAX_SCALE))
                    : animation.frames();
            List<BufferedImage> faces = source.stream()
                    .map(cape -> CapeImage.backFace(cape, THUMB_W, THUMB_H))
                    .toList();
            int[] delays = animation == null ? null : animation.delaysMs();
            return new Thumb(modified, new CapeAnimation(id, faces, delays, label));
        } catch (IOException | RuntimeException e) {
            CapeCanvasClient.LOGGER.warn("Couldn't load cape {}", file, e);
            return new Thumb(modified, null);
        }
    }

    public static Identifier getModelPreview() {
        return model == null ? null : model.id();
    }

    public static void setModelPreview(Path file, int scale) {
        clearModelPreview();
        try {
            if (file == null) {
                BufferedImage cape = loadPlaceholder(scale);
                if (cape != null) {
                    model = new CapeAnimation(MODEL_ID, List.of(cape), null, "capecanvas model preview");
                }
            } else {
                model = loadCape(MODEL_ID, file, scale, "capecanvas model preview");
            }
        } catch (IOException | RuntimeException e) {
            CapeCanvasClient.LOGGER.warn("Couldn't load cape {}", file, e);
        }
    }

    public static void clearModelPreview() {
        if (model != null) {
            model.close();
            model = null;
        }
    }

    private static CapeAnimation loadCape(Identifier id, Path file, int scale, String label) throws IOException {
        CapeImage.Animation animation = CapeImage.loadAnimation(file, Math.min(scale, ANIM_MAX_SCALE));
        if (animation == null) {
            return new CapeAnimation(id, List.of(CapeImage.load(file, scale)), null, label);
        }
        return new CapeAnimation(id, animation.frames(), animation.delaysMs(), label);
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
}