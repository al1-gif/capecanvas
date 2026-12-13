package net.shuuphe.capecanvas.client.cape;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

// turns any picture into a proper cape texture meanin 64x32 layout, bigger is fine if it stays 2:1
public final class CapeImage {
    private CapeImage() {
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