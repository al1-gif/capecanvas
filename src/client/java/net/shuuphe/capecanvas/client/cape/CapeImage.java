package net.shuuphe.capecanvas.client.cape;

import org.w3c.dom.NodeList;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

// turns any picture into a proper cape texture meanin 64x32 layout, bigger is fine if it stays 2:1
public final class CapeImage {
    // gifs eat memory so limited frames will help
    private static final int MAX_FRAMES = 100;

    public record Animation(List<BufferedImage> frames, int[] delaysMs) {
    }

    private CapeImage() {
    }

    // null when only has 1 frame or isnt gif.
    public static Animation loadAnimation(Path file, int maxScale) throws IOException {
        if (!file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".gif")) {
            return null;
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
            Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReadersByFormatName("gif");
            if (readers == null || !readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, false, false);
                int count = Math.min(reader.getNumImages(true), MAX_FRAMES);
                if (count < 2) {
                    return null;
                }
                return decodeGif(reader, count, maxScale);
            } finally {
                reader.dispose();
            }
        }
    }

    private static Animation decodeGif(ImageReader reader, int count, int maxScale) throws IOException {
        int sw = 0;
        int sh = 0;
        IIOMetadata streamMeta = reader.getStreamMetadata();
        if (streamMeta != null) {
            IIOMetadataNode screen = child((IIOMetadataNode) streamMeta.getAsTree("javax_imageio_gif_stream_1.0"),
                    "LogicalScreenDescriptor");
            if (screen != null) {
                sw = intAttr(screen, "logicalScreenWidth");
                sh = intAttr(screen, "logicalScreenHeight");
            }
        }
        if (sw <= 0 || sh <= 0) {
            sw = reader.getWidth(0);
            sh = reader.getHeight(0);
        }

        BufferedImage canvas = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_ARGB);
        BufferedImage backup = null;
        String prevDisposal = "none";
        Rectangle prevRect = new Rectangle();
        List<BufferedImage> frames = new ArrayList<>();
        int[] delays = new int[count];

        for (int i = 0; i < count; i++) {
            BufferedImage patch = reader.read(i);
            IIOMetadataNode meta = (IIOMetadataNode) reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
            IIOMetadataNode desc = child(meta, "ImageDescriptor");
            IIOMetadataNode gce = child(meta, "GraphicControlExtension");
            int left = desc == null ? 0 : intAttr(desc, "imageLeftPosition");
            int top = desc == null ? 0 : intAttr(desc, "imageTopPosition");
            String disposal = gce == null ? "none" : gce.getAttribute("disposalMethod");
            int delay = gce == null ? 0 : intAttr(gce, "delayTime") * 10;
            delays[i] = delay <= 10 ? 100 : delay; // browsers treat tiny delays as 100ms too

            if (prevDisposal.equals("restoreToBackgroundColor")) {
                Graphics2D g = canvas.createGraphics();
                g.setComposite(AlphaComposite.Clear);
                g.fillRect(prevRect.x, prevRect.y, prevRect.width, prevRect.height);
                g.dispose();
            } else if (prevDisposal.equals("restoreToPrevious") && backup != null) {
                canvas = copy(backup);
            }
            if (disposal.equals("restoreToPrevious")) {
                backup = copy(canvas);
            }

            Graphics2D g = canvas.createGraphics();
            g.drawImage(patch, left, top, null);
            g.dispose();
            prevDisposal = disposal;
            prevRect = new Rectangle(left, top, patch.getWidth(), patch.getHeight());

            BufferedImage cape = toCape(copy(canvas), maxScale);
            int maxW = 64 * maxScale;
            if (cape.getWidth() > maxW) {
                cape = resize(cape, maxW, maxW / 2, true);
            }
            frames.add(cape);
        }
        return new Animation(frames, delays);
    }

    private static BufferedImage copy(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setComposite(AlphaComposite.Src);
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    private static IIOMetadataNode child(IIOMetadataNode root, String name) {
        NodeList list = root.getElementsByTagName(name);
        return list.getLength() == 0 ? null : (IIOMetadataNode) list.item(0);
    }

    private static int intAttr(IIOMetadataNode node, String name) {
        try {
            return Integer.parseInt(node.getAttribute(name));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static BufferedImage load(Path file, int maxScale) throws IOException {
        BufferedImage source = ImageIO.read(file.toFile());
        if (source == null) {
            throw new IOException("Not a supported image: " + file.getFileName());
        }
        return toCape(source, maxScale);
    }

    // already a real cape 2:1? then keep it. otherwise crop the middle to 10:16 and paste it onto a cape layout
    public static BufferedImage toCape(BufferedImage source, int maxScale) {
        int w = source.getWidth();
        int h = source.getHeight();
        if (w >= 64 && w == h * 2) {
            return source;
        }

        double aspect = 10.0 / 16.0;
        double cropW;
        double cropH;
        if ((double) w / h > aspect) {
            cropH = h;
            cropW = h * aspect;
        } else {
            cropW = w;
            cropH = w / aspect;
        }
        int sx1 = (int) Math.round((w - cropW) / 2.0);
        int sy1 = (int) Math.round((h - cropH) / 2.0);
        int sx2 = (int) Math.round(sx1 + cropW);
        int sy2 = (int) Math.round(sy1 + cropH);

        int k = Math.max(1, Math.min(maxScale, (int) Math.ceil(cropW / 10.0)));
        boolean upscaling = cropW < 10.0 * k;

        BufferedImage picture = source.getSubimage(sx1, sy1,
                Math.max(1, Math.min(sx2, w) - sx1), Math.max(1, Math.min(sy2, h) - sy1));
        while (picture.getWidth() >= 20 * k && picture.getHeight() >= 32 * k) {
            picture = resize(picture, picture.getWidth() / 2, picture.getHeight() / 2, true);
        }
        sx1 = 0;
        sy1 = 0;
        sx2 = picture.getWidth();
        sy2 = picture.getHeight();

        BufferedImage out = new BufferedImage(64 * k, 32 * k, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, upscaling
                    ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
                    : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            draw(g, picture, 1 * k, 1 * k, 11 * k, 17 * k, sx1, sy1, sx2, sy2);
            draw(g, picture, 12 * k, 1 * k, 22 * k, 17 * k, sx1, sy1, sx2, sy2);

            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            draw(g, picture, 1 * k, 0, 11 * k, 1 * k, sx1, sy1, sx2, sy2);
            draw(g, picture, 11 * k, 0, 21 * k, 1 * k, sx1, sy1, sx2, sy2);
            draw(g, picture, 0, 1 * k, 1 * k, 17 * k, sx1, sy1, sx2, sy2);
            draw(g, picture, 11 * k, 1 * k, 12 * k, 17 * k, sx1, sy1, sx2, sy2);
        } finally {
            g.dispose();
        }
        return out;
    }

    // tini pics for thumbnails
    public static BufferedImage backFace(BufferedImage cape, int tw, int th) {
        double f = cape.getWidth() / 64.0;
        int x = (int) Math.round(f);
        int y = (int) Math.round(f);
        int w = Math.min((int) Math.round(10 * f), cape.getWidth() - x);
        int h = Math.min((int) Math.round(16 * f), cape.getHeight() - y);
        BufferedImage face = cape.getSubimage(x, y, Math.max(1, w), Math.max(1, h));

        BufferedImage img = face;
        while (img.getWidth() > tw * 2 || img.getHeight() > th * 2) {
            img = resize(img, Math.max(tw, img.getWidth() / 2), Math.max(th, img.getHeight() / 2), true);
        }
        return resize(img, tw, th, img.getWidth() >= tw);
    }

    private static BufferedImage resize(BufferedImage src, int w, int h, boolean smooth) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, smooth
                    ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                    : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(src, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private static void draw(Graphics2D g, BufferedImage src, int dx1, int dy1, int dx2, int dy2,
                             int sx1, int sy1, int sx2, int sy2) {
        g.drawImage(src, dx1, dy1, dx2, dy2, sx1, sy1, sx2, sy2, null);
    }
}