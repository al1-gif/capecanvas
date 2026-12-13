package net.shuuphe.capecanvas.client.cape;

import net.fabricmc.loader.api.FabricLoader;
import net.shuuphe.capecanvas.client.CapeCanvasClient;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

// everything on disk: config/capecanvas/capes/ (the cape images) and selected.txt (name of the equipped one)
public final class CapeStorage {
    // image types dis mod accepts. is also said in cape selection screen.
    private static final Set<String> EXTENSIONS = Set.of("png", "jpg", "jpeg", "gif", "bmp");

    private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("capecanvas");
    private static final Path CAPES = DIR.resolve("capes");
    private static final Path SELECTED = DIR.resolve("selected.txt");

    private CapeStorage() {
    }

    public static void init() {
        try {
            Files.createDirectories(CAPES);
        } catch (IOException e) {
            CapeCanvasClient.LOGGER.error("Couldn't create the cape folder", e);
        }
    }

    public static Path capeDir() {
        return CAPES;
    }

    public static List<Path> list() {
        try (Stream<Path> files = Files.list(CAPES)) {
            return files
                    .filter(Files::isRegularFile)
                    .filter(p -> EXTENSIONS.contains(extension(p)))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    public static long stamp() {
        long hash = 1;
        for (Path p : list()) {
            long modified = 0;
            try {
                modified = Files.getLastModifiedTime(p).toMillis();
            } catch (IOException ignored) {
            }
            hash = hash * 31 + p.getFileName().toString().hashCode() + modified;
        }
        return hash;
    }

    public static String getSelectedName() {
        try {
            if (Files.exists(SELECTED)) {
                String text = Files.readString(SELECTED).trim();
                if (text.matches("\\d+")) {
                    return text.equals("0") ? "" : "slot" + text + ".png";
                }
                return text;
            }
        } catch (IOException ignored) {
        }
        return "";
    }

    public static void setSelectedName(String name) {
        try {
            Files.createDirectories(DIR);
            Files.writeString(SELECTED, name);
        } catch (IOException e) {
            CapeCanvasClient.LOGGER.error("Couldn't save the selected cape", e);
        }
    }

    public static Path getSelectedFile() {
        String name = getSelectedName();
        if (name.isEmpty() || name.contains("/") || name.contains("\\")) {
            return null;
        }
        Path file = CAPES.resolve(name);
        return Files.isRegularFile(file) ? file : null;
    }

    public static boolean delete(Path file) {
        if (!file.toAbsolutePath().normalize().startsWith(CAPES.toAbsolutePath().normalize())) {
            return false;
        }
        try {
            return Files.deleteIfExists(file);
        } catch (IOException e) {
            CapeCanvasClient.LOGGER.error("Couldn't delete {}", file, e);
            return false;
        }
    }

    public static Path importCape(Path source) throws IOException {
        Path normalized = source.toAbsolutePath().normalize();
        if (normalized.startsWith(CAPES.toAbsolutePath().normalize())) {
            return source;
        }

        BufferedImage image = ImageIO.read(source.toFile());
        if (image == null) {
            throw new IOException("Not a supported image: " + source.getFileName());
        }

        Files.createDirectories(CAPES);
        String name = source.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        boolean supported = EXTENSIONS.contains(extension(source));
        String ext = supported ? extension(source) : "png";

        Path target = CAPES.resolve(base + "." + ext);
        for (int n = 2; Files.exists(target); n++) {
            target = CAPES.resolve(base + "-" + n + "." + ext);
        }

        if (supported) {
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        } else {
            ImageIO.write(image, "png", target.toFile());
        }
        return target;
    }

    private static String extension(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}