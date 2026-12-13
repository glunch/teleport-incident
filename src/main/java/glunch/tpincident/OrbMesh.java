package glunch.tpincident;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.*;

/** Unit geometry in world axes. All viewers see the same illuminated hemisphere and orbits. */
final class OrbMesh {
    private record Face(Vector3f center, Quaternionf rotation, float width, float height, int color) {}

    private static final List<Face> FACES = build();

    private OrbMesh() {}

    static void draw(DisplayBatch batch, Vector3f center, float radius) {
        for (Face f : FACES) {
            batch.panel(new Vector3f(center).fma(radius, f.center), f.rotation,
                radius * f.width, radius * f.height, f.color);
        }
    }

    private static List<Face> build() {
        List<Face> faces = new ArrayList<>();
        Quaternionf equator = new Quaternionf().rotationZ(-0.07f).rotateX(-0.28f);
        Quaternionf meridian = new Quaternionf().rotationY(0.19f).rotateZ(1.45f);
        sphere(faces, equator.transformPositiveY(new Vector3f()), meridian.transformPositiveY(new Vector3f()));
        orbit(faces, equator, 2.15, 0.075, 0xff8497, 0xfff3cd);
        orbit(faces, equator, 1.92, 0.028, 0xff7093, 0xffdcbc);
        orbit(faces, meridian, 1.74, 0.057, 0xff794f, 0xffedb8);
        return List.copyOf(faces);
    }

    private static void sphere(List<Face> faces, Vector3f equator, Vector3f meridian) {
        int bands = 12, sides = 24;
        double step = PI / bands;
        float distance = (float) cos(step / 2);
        float height = (float) (2.01 * sin(step / 2));
        for (int band = 0; band < bands; band++) {
            double latitude = (band + 0.5) * step - PI / 2;
            // Span the wider of the two latitude edges, with a small overlap at seams.
            float width = (float) (2.01 * cos(abs(latitude) - step / 2) * tan(PI / sides));
            for (int side = 0; side < sides; side++) {
                float longitude = (float) (side * 2 * PI / sides);
                Quaternionf turn = new Quaternionf().rotationYXZ(longitude, (float) -latitude, 0);
                Vector3f normal = turn.transformPositiveZ(new Vector3f());
                int color = surface(normal, equator, meridian);
                faces.add(new Face(normal.mul(distance), turn, width, height, color));
            }
        }
    }

    private static int surface(Vector3f n, Vector3f equator, Vector3f meridian) {
        double light = 0.42 * n.x + 0.85 * n.y - 0.31 * n.z;
        int color = Artwork.mix(0x381129, 0xd85438, clamp(0.32 + 0.72 * light, 0, 1));
        double reflection = 0.38 * exp(-38 * pow(n.dot(equator), 2))
                          + 0.18 * exp(-50 * pow(n.dot(meridian), 2));
        color = Artwork.mix(color, 0xff8051, reflection);
        return 0xff000000 | Artwork.mix(color, 0xffd68e, pow(max(0, light), 14) * 0.85);
    }

    // Each polygon edge has an outer wall, inner wall and two caps. The ring
    // remains visible edge-on and its far side can pass behind the sphere.
    private static void orbit(List<Face> faces, Quaternionf plane, double radius, double halfWidth,
                              int edge, int hot) {
        int sides = 32;
        float halfTurn = (float) (PI / 2);
        double span = 2.01 * tan(PI / sides);
        for (int side = 0; side < sides; side++) {
            double angle = 2 * PI * side / sides;
            Quaternionf rotation = new Quaternionf(plane).rotateY((float) angle);
            float thickness = (float) (2 * halfWidth);
            double glow = 0.48 + 0.42 * cos(3 * angle + radius);
            int color = 0xff000000 | Artwork.mix(edge, hot, glow);
            for (int sign : new int[] {-1, 1}) {
                double wall = radius + sign * halfWidth;
                Vector3f mid = new Vector3f(0, 0, (float) wall).rotate(rotation);
                faces.add(new Face(mid, new Quaternionf(rotation).rotateX(sign > 0 ? 0 : 2 * halfTurn),
                    (float) (span * wall), thickness, color));
                Vector3f cap = new Vector3f(0, (float) (sign * halfWidth), (float) radius).rotate(rotation);
                faces.add(new Face(cap, new Quaternionf(rotation).rotateX(-sign * halfTurn),
                    (float) (span * (radius + halfWidth)), thickness, 0xff000000 | hot));
            }
        }
    }
}
