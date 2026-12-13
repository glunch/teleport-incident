package glunch.tpincident;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A private set of vanilla display IDs for one connection. No entity is added to
 * a ServerLevel. Textures are sent once, then only changed metadata is sent.
 */
final class DisplayBatch {
    private static final Component SPACE = Component.literal(" ");
    private final ServerPlayer viewer;
    private final List<Part> parts = new ArrayList<>();
    private final List<Packet<? super ClientGamePacketListener>> packets = new ArrayList<>();
    private Vector3f orbCenter;
    private float orbRadius;
    private int orbParts;
    private boolean distant;
    private boolean orbDistant;
    private Vec3 anchor;
    private Vec3 lastEye;
    private double lastCharge;
    private int lastFrame;
    private int cursor;
    private int duration;

    DisplayBatch(ServerPlayer viewer) {
        this.viewer = viewer;
    }

    // A stationary viewer of a multi-hour event needs only one update every
    // two seconds. The client interpolates between frames. Movement, short
    // countdowns and the live beam always take priority over this shortcut.
    int frameInterval(Vec3 eye, int age, double charge, int cadence, boolean active) {
        int elapsed = age - lastFrame;
        boolean still = lastEye != null && lastEye.distanceToSqr(eye) < 0.04;
        boolean slow = still && !active && Math.abs(charge - lastCharge) < 0.005;
        if (slow && elapsed < 40) return 0;
        lastEye = eye;
        lastCharge = charge;
        lastFrame = age;
        return slow ? 40 : cadence;
    }

    Vec3 begin(Vec3 eye, Vec3 origin, int interpolation) {
        cursor = 0;
        duration = interpolation;
        // A display needs a ticking client chunk. Keep a fixed packet position
        // until that chunk approaches the edge of the player's view. An atomic
        // replacement avoids teleport interpolation on the client altogether.
        int chunks = Math.min(viewer.requestedViewDistance(), viewer.level().getServer()
            .getPlayerList().getViewDistance());
        double range = Math.max(16, (chunks - 2) * 16);
        if (anchor == null || horizontalDistance(eye, anchor) > range) {
            if (!parts.isEmpty()) {
                packets.add(removePacket());
                parts.clear();
                orbCenter = null;
            }
            // Inside build height Minecraft also culls by the proxy section,
            // even when the translated geometry itself is in view.
            double hostY = viewer.level().getMaxY() + 1.0;
            anchor = horizontalDistance(eye, origin) <= range * 0.75
                ? new Vec3(origin.x, hostY, origin.z)
                : new Vec3(Math.floor(eye.x / 16) * 16 + 8, hostY, Math.floor(eye.z / 16) * 16 + 8);
            duration = 0;
        }
        return anchor;
    }

    private static double horizontalDistance(Vec3 a, Vec3 b) {
        return Math.max(Math.abs(a.x - b.x), Math.abs(a.z - b.z));
    }

    void setDistant(boolean value) {
        distant = value;
    }

    void orb(Vector3f center, float radius) {
        if (center.equals(orbCenter) && radius == orbRadius && distant == orbDistant) {
            // The orb always occupies the same slots between sky and beam.
            cursor += orbParts;
            return;
        }
        int first = cursor;
        OrbMesh.draw(this, center, radius);
        orbDistant = distant;
        orbCenter = center;
        orbRadius = radius;
        orbParts = cursor - first;
    }

    void sprite(Artwork.Sprite sprite, Vector3f center, Quaternionf rotation, float width, int opacity) {
        float pixel = width / sprite.width();
        // In 26.2 the font advances four units per space and draws the stroke
        // one unit high, five units from the baseline. Undo the display scale.
        var scale = new Vector3f(10 * pixel, 40 * pixel, 1);
        for (Artwork.Row row : sprite.rows()) {
            Vector3f shift = new Vector3f(-0.25f * pixel, (row.y() - 5) * pixel, 0);
            shift.rotate(rotation).add(center);
            put(row.text(), shift, scale, rotation, 0, opacity);
        }
    }

    void panel(Vector3f center, Quaternionf rotation, float width, float height, int argb) {
        // Background of one blank space: 5 x 10 font units, anchored at the foot.
        Vector3f shift = new Vector3f(-0.1f * width, -0.5f * height, 0);
        shift.rotate(rotation).add(center);
        put(SPACE, shift, new Vector3f(8 * width, 4 * height, 1), rotation, argb, 255);
    }

    private void put(Component text, Vector3f position, Vector3f scale, Quaternionf rotation,
                     int background, int opacity) {
        boolean spawn = cursor == parts.size();
        if (spawn) {
            int id = viewer.level().getNextEntityId();
            parts.add(new Part(id));
            packets.add(new ClientboundAddEntityPacket(id, UUID.randomUUID(), anchor.x, anchor.y, anchor.z,
                0, 0, EntityTypes.TEXT_DISPLAY, 0, Vec3.ZERO, 0));
        }
        Part p = parts.get(cursor++);
        if (!spawn && position.equals(p.position) && scale.equals(p.scale) && rotation.equals(p.rotation)
            && background == p.background && opacity == p.opacity && p.distant == distant) return;
        List<DataValue<?>> data = new ArrayList<>(spawn ? 10 : 5);
        if (spawn) {
            data.add(DataValue.create(Display.DATA_BRIGHTNESS_OVERRIDE_ID, Brightness.FULL_BRIGHT.pack()));
            data.add(DataValue.create(Display.DATA_VIEW_RANGE_ID, 16f));
            data.add(DataValue.create(TextDisplay.DATA_LINE_WIDTH_ID, 1024));
            data.add(DataValue.create(TextDisplay.DATA_TEXT_ID, text));
        }
        if (!position.equals(p.position)) {
            data.add(DataValue.create(Display.DATA_TRANSLATION_ID, position));
            p.position = position;
        }
        if (!scale.equals(p.scale)) {
            data.add(DataValue.create(Display.DATA_SCALE_ID, scale));
            p.scale = scale;
        }
        if (!rotation.equals(p.rotation)) {
            data.add(DataValue.create(Display.DATA_LEFT_ROTATION_ID, rotation));
            p.rotation = rotation;
        }
        if (spawn || background != p.background) {
            data.add(DataValue.create(TextDisplay.DATA_BACKGROUND_COLOR_ID, background));
            p.background = background;
        }
        if (p.distant != distant) {
            data.add(DataValue.create(TextDisplay.DATA_STYLE_FLAGS_ID, distant ? TextDisplay.FLAG_SEE_THROUGH : (byte) 0));
            p.distant = distant;
        }
        if (opacity != p.opacity) {
            data.add(DataValue.create(TextDisplay.DATA_TEXT_OPACITY_ID, (byte) opacity));
            p.opacity = opacity;
        }
        if (duration != p.duration) {
            data.add(DataValue.create(Display.DATA_TRANSFORMATION_INTERPOLATION_DURATION_ID, duration));
            p.duration = duration;
        }
        if (!spawn) data.add(DataValue.create(Display.DATA_TRANSFORMATION_INTERPOLATION_START_DELTA_TICKS_ID, 0));
        packets.add(new ClientboundSetEntityDataPacket(p.id, data));
    }

    void flush() {
        if (packets.isEmpty()) return;
        viewer.connection.send(new ClientboundBundlePacket(List.copyOf(packets)));
        packets.clear();
    }

    private ClientboundRemoveEntitiesPacket removePacket() {
        return new ClientboundRemoveEntitiesPacket(parts.stream().mapToInt(p -> p.id).toArray());
    }

    void close() {
        if (!parts.isEmpty() && viewer.connection.isAcceptingMessages()) viewer.connection.send(removePacket());
        parts.clear();
        orbCenter = null;
    }

    private static final class Part {
        final int id;
        Vector3f position, scale;
        Quaternionf rotation;
        boolean distant;
        int background, duration;
        int opacity = 255;

        Part(int id) { this.id = id; }
    }
}
