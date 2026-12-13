package glunch.tpincident;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.*;

/**
 * Small procedural textures. A row is a single vanilla text display: the
 * strikethrough of a space is a flat strip, independent of the glyph atlas.
 * Adjacent pixels with identical colors share one chat component.
 */
final class Artwork {
    record Row(Component text, float y) {}
    record Sprite(List<Row> rows, int width) {}

    private interface Paint { int sample(double x, double y); }

    static final Sprite STORM = raster(64, 64, 32, (x, y) -> storm(x, y, 0));
    static final Sprite VEIL = raster(44, 44, 22, (x, y) -> storm(x, y, 3.7));

    private Artwork() {}

    private static Sprite raster(int width, int height, double scale, Paint paint) {
        List<Row> rows = new ArrayList<>();
        for (int j = 0; j < height; j++) {
            float y = (height - 1) * 0.5f - j;
            int[] pixels = new int[width];
            boolean visible = false;
            for (int k = 0; k < width; k++) {
                double x = k - (width - 1) * 0.5;
                pixels[k] = paint.sample(x / scale, y / scale);
                visible |= pixels[k] != 0;
            }
            if (!visible) continue;
            // Padding keeps the first stroke clear of the font's leading overhang.
            MutableComponent line = Component.literal(" ");
            for (int first = 0, end; first < width; first = end) {
                int color = pixels[first];
                end = first + 1;
                while (end < width && pixels[end] == color) end++;
                MutableComponent run = Component.literal(" ".repeat(end - first));
                if (color != 0) run.setStyle(Style.EMPTY.withColor(color).withStrikethrough(true));
                line.append(run);
            }
            rows.add(new Row(line.append(" "), y));
        }
        return new Sprite(List.copyOf(rows), width);
    }

    private static int storm(double x, double y, double seed) {
        double r = hypot(x, y);
        if (r > 1) return 0;
        double angle = atan2(y, x) + 2.95 * r + seed;
        double u = r * cos(angle), v = r * sin(angle);
        double n = 0.57 * noise(3.8 * u + seed, 4.5 * v) + 0.29 * noise(8 * u, 9 * v + seed)
            + 0.10 * noise(19 * u, 21 * v) + 0.04 * noise(37 * u, 39 * v);
        if (r > 0.77 + n * 0.29 || (seed != 0 && n < 0.32)) return 0;
        double tint = noise(5 * u - 5.6, 5 * v + 7.9) + 0.16 * sin(angle * 4 + 1.6 * n);
        double shade = clamp((n - 0.27) * 2.1, 0, 1);
        int rose = mix(0x341525, 0xc06550, shade);
        int moss = mix(0x211f23, 0xa2ac5d, shade);
        int color = mix(rose, moss, clamp(2 * tint - 0.48, 0, 1));
        double curl = abs(sin(28 * r + angle * 3 + 6 * n));
        if (curl < 0.145 && n > 0.58) color = mix(color, 0xffc07b, 0.6);
        return mix(0x200f21, color, clamp((r - 0.075) * 3.6, 0.0, 1.0));
    }

    private static double noise(double x, double y) {
        int i = (int) floor(x), j = (int) floor(y);
        double s = smooth(x - i), t = smooth(y - j);
        return (1 - t) * ((1 - s) * hash(i, j) + s * hash(i + 1, j))
                + t * ((1 - s) * hash(i, j + 1) + s * hash(i + 1, j + 1));
    }

    private static double hash(int x, int y) {
        int n = x * 0x1f1f1f1f ^ y * 0x6c8e9cf5;
        n = (n ^ (n >>> 16)) * 0x45d9f3b;
        return ((n ^ (n >>> 16)) & 0xffff) / 65535.0;
    }

    private static double smooth(double t) { return t * t * (3 - 2 * t); }

    static int mix(int a, int b, double t) {
        int r = (int) round((a >> 16) * (1 - t) + (b >> 16) * t);
        int g = (int) round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int blue = (int) round((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | blue;
    }
}
