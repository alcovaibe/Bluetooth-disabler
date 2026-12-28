import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Generates the default splash from the original Play Store artwork.
 * Runs directly using JDK 17+; no extra libraries are required.
 */
class GenerateDefaultSplash {
    private static final int SIZE = 512;
    // Same visible occupancy and p=4 superellipse as CoverIconRaster.Masked(mode=0).
    private static final double OCCUPANCY = 0.92;

    private static int byteValue(double value) {
        return (int) Math.round(Math.max(0, Math.min(255, value)));
    }

    private static int color(BufferedImage source, double x, double y) {
        x = Math.max(0, Math.min(SIZE - 1, x));
        y = Math.max(0, Math.min(SIZE - 1, y));
        int x0 = (int) Math.floor(x), x1 = Math.min(x0 + 1, SIZE - 1);
        int y0 = (int) Math.floor(y), y1 = Math.min(y0 + 1, SIZE - 1);
        double tx = x - x0, ty = y - y0;
        int rgb = 0;
        for (int shift : new int[]{16, 8, 0}) {
            double top = ((source.getRGB(x0, y0) >> shift) & 255) * (1 - tx)
                    + ((source.getRGB(x1, y0) >> shift) & 255) * tx;
            double bottom = ((source.getRGB(x0, y1) >> shift) & 255) * (1 - tx)
                    + ((source.getRGB(x1, y1) >> shift) & 255) * tx;
            rgb |= byteValue(top * (1 - ty) + bottom * ty) << shift;
        }
        return rgb;
    }

    private static BufferedImage generate(BufferedImage source) {
        if (source == null || source.getWidth() != SIZE || source.getHeight() != SIZE) {
            throw new IllegalArgumentException("Expected 512x512 default source artwork");
        }
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if ((source.getRGB(x, y) >>> 24) != 255) {
                    throw new IllegalArgumentException("Default source must be opaque");
                }
            }
        }
        var result = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        double radius = SIZE * OCCUPANCY / 2;
        for (int y = 0; y < SIZE; y++) {
            double dy = (y + 0.5 - SIZE / 2.0) / radius;
            for (int x = 0; x < SIZE; x++) {
                double dx = (x + 0.5 - SIZE / 2.0) / radius;
                double distance = Math.pow(Math.pow(Math.abs(dx), 4) + Math.pow(Math.abs(dy), 4), 0.25);
                double coverage = Math.max(0, Math.min(1, (1 - distance) * radius + 0.5));
                int alpha = byteValue(coverage * 255);
                if (alpha == 0) continue;
                // Map the whole original tile uniformly into the visible silhouette.
                // No circular mask, external white background, or artwork stretching.
                double sx = (SIZE - 1) / 2.0 * (1 + dx);
                double sy = (SIZE - 1) / 2.0 * (1 + dy);
                result.setRGB(x, y, (alpha << 24) | color(source, sx, sy));
            }
        }
        return result;
    }

    private static void verify(BufferedImage expected, BufferedImage actual) {
        if (actual == null || actual.getWidth() != SIZE || actual.getHeight() != SIZE) {
            throw new IllegalStateException("Default splash must be 512x512");
        }
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (actual.getRGB(x, y) != expected.getRGB(x, y)) {
                    throw new IllegalStateException("Default splash differs from generated artwork at " + x + "," + y);
                }
            }
        }
    }

    public static void main(String[] args) throws IOException {
        if (args.length > 2 || (args.length == 2 && !args[1].equals("--verify"))) {
            throw new IllegalArgumentException("Usage: java scripts/GenerateDefaultSplash.java [project-root] [--verify]");
        }
        Path root = Path.of(args.length == 0 ? "." : args[0]);
        Path source = root.resolve("app/src/main/ic_launcher-playstore.png");
        Path destination = root.resolve("app/src/main/res/drawable-nodpi/launch_logo_default.png");
        var expected = generate(ImageIO.read(source.toFile()));
        if (args.length != 2) {
            if (!ImageIO.write(expected, "png", destination.toFile())) {
                throw new IOException("No PNG image writer");
            }
        }
        verify(expected, ImageIO.read(destination.toFile()));
        System.out.println("PASS: default splash source artwork, 92% p=4 silhouette and PNG pixels");
    }
}
