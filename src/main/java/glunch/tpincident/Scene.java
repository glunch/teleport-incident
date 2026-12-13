package glunch.tpincident;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.IdentityHashMap;
import java.util.Map;

import static java.lang.Math.*;

final class Scene {
    private static final int SIDES = 32;
    private final Map<ServerPlayer, DisplayBatch> viewers = new IdentityHashMap<>();
    private int age;

    void render(ServerLevel level, Vec3 origin, double radius, double charge,
                int beamTick, double bottom, double beamRadius) {
        int cadence = beamTick < 0 ? 5 : beamTick < Incident.DROP_TICKS ? 1 : 2;
        age++;
        if (beamTick < 0 ? (age - 1) % cadence != 0 : beamTick % cadence != 0) return;
        double range = max(512, radius * 2 + 192);
        viewers.entrySet().removeIf(entry -> {
            ServerPlayer p = entry.getKey();
            if (p.level() == level && visible(p, origin, range)) return false;
            entry.getValue().close();
            return true;
        });
        for (ServerPlayer player : level.players()) {
            if (!visible(player, origin, range)) continue;
            DisplayBatch batch = viewers.computeIfAbsent(player, DisplayBatch::new);
            Vec3 eye = player.getCamera().getEyePosition();
            int interval = batch.frameInterval(eye, age, charge, cadence, beamTick >= 0);
            if (interval == 0) continue;
            // The next tick removes the effect. Draw its full extent immediately.
            Vec3 anchor = batch.begin(eye, origin, beamTick == Incident.LAST_TICK ? 0 : interval);
            // Keep every physical dimension in world units. Rebase the packet
            // entities as needed without moving the effect relative to the ground.
            Vector3f top = origin.subtract(anchor).toVector3f();
            float core = (float) coreRadius(radius, charge);
            // Only the sky uses the unfogged text pass. Nearby geometry and
            // the lower column must remain depth-tested against terrain.
            double far = clamp(player.requestedViewDistance() * 10.0, 40, 104);
            BlockPos camera = BlockPos.containing(eye);
            boolean sky = eye.y >= level.getMaxY() || (level.isLoaded(camera) && level.canSeeSky(camera));
            boolean distant = sky && origin.y - eye.y > 48 && eye.distanceTo(origin) + 2.3 * core > far;
            batch.setDistant(distant);
            drawSky(batch, top, eye.y > origin.y + 2.3 * core, radius, charge, core);
            batch.orb(top, core);
            if (beamTick >= 0) {
                float length = max(0.005f, (float) (origin.y - bottom));
                float upper = distant ? (float) clamp(origin.y - eye.y - 48, 0, length) : 0;
                drawPillar(batch, top, (float) beamRadius, length, upper, beamTick);
            }
            batch.flush();
        }
    }

    private static boolean visible(ServerPlayer p, Vec3 origin, double range) {
        if (!Participants.online(p)) return false;
        Vec3 eye = p.getCamera().position();
        double x = eye.x - origin.x, z = eye.z - origin.z;
        return x * x + z * z <= range * range;
    }

    private static double coreRadius(double radius, double progress) {
        // Quantize slow growth so the mesh stays cached between visible changes.
        return clamp(1.6 + radius * 0.14, 2.25, 16) * (1 + 0.24 * round(progress * 256) / 256);
    }

    private void drawSky(DisplayBatch batch, Vector3f top, boolean above,
                         double radius, double progress, float core) {
        float spin = (float) ((age % 12_000) * (2 * PI / 12_000));
        float cloudRadius = (float) (radius * 2 * max(0.0001, progress));
        float tilt = (float) (above ? -PI / 2 : PI / 2);
        Vector3f behind = new Vector3f(top).add(0, core * 2.3f, 0);
        Quaternionf storm = new Quaternionf().rotationX(tilt).rotateZ(spin);
        Quaternionf veil = new Quaternionf().rotationX(tilt).rotateZ(-spin * 2);
        Vector3f outer = new Vector3f(behind).add(0, core * 0.14f, 0);
        batch.sprite(Artwork.VEIL, outer, veil, 2 * cloudRadius, 28 + (int) (78 * progress));
        batch.sprite(Artwork.STORM, behind, storm, 2 * cloudRadius, 158 + (int) (97 * progress));
    }

    private static void drawPillar(DisplayBatch batch, Vector3f top, float radius, float length,
                                   float upper, int tick) {
        float tangent = (float) tan(PI / SIDES);
        float side = 2.002f * radius * tangent;
        float halo = radius + min(0.25f, radius * 0.04f);
        float haloWidth = 2.002f * halo * tangent;
        for (int k = 0; k < SIDES; k++) {
            float theta = (float) (2 * PI * k / SIDES);
            Quaternionf turn = new Quaternionf().rotationY(theta);
            double shine = pow(0.5 + 0.5 * cos(5 * theta - tick * 0.1), 4);
            int color = 0xff0000ff | (int) (146 + 44 * shine) << 16 | (int) (245 + 10 * shine) << 8;
            batch.setDistant(upper > 0);
            Vector3f lip = new Vector3f(0, 0, halo).rotate(turn).add(top);
            batch.panel(lip, turn, haloWidth, radius * 0.12f, 0xe8dbffff);
            // Fog is interpolated between vertices. Give the lower section
            // intermediate vertices so distant endpoints cannot wash it out.
            for (int section = 0; section <= 4; section++) {
                float start = section == 0 ? 0 : upper + (length - upper) * (section - 1) / 4;
                float end = upper + (length - upper) * section / 4;
                float height = max(0.001f, end - start);
                float y = -(start + end) * 0.5f;
                batch.setDistant(section == 0 && upper > 0);
                Vector3f mid = new Vector3f(0, y, radius).rotate(turn).add(top);
                batch.panel(mid, turn, side, height, color);
            }
        }
        batch.setDistant(upper >= length);
        // Cap the descending front so it also reads as a flash from directly below.
        Quaternionf down = new Quaternionf().rotationX((float) (PI / 2));
        for (int j = 0; j < 12; j++) {
            float z = (j + 0.5f) / 6f - 1;
            Vector3f slice = new Vector3f(0, -length, radius * z).add(top);
            batch.panel(slice, down, 2 * radius * (float) sqrt(1 - z * z), radius / 6f, 0xffd7ffff);
        }
    }

    void close() {
        viewers.values().forEach(DisplayBatch::close);
        viewers.clear();
    }
}
