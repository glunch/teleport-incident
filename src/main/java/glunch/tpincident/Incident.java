package glunch.tpincident;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

final class Incident {
    static final int LIMIT = 29_999_984;
    static final int DROP_TICKS = 8;
    static final int EXPAND_TICKS = 60;
    static final int LAST_TICK = DROP_TICKS + EXPAND_TICKS;
    static final Codec<Incident> CODEC = RecordCodecBuilder.create(i -> i.group(
        Vec3.CODEC.fieldOf("center").forGetter(e -> e.center),
        Codec.DOUBLE.fieldOf("radius").forGetter(e -> e.radius),
        Destination.CODEC.fieldOf("destination").forGetter(e -> e.destination),
        Codec.LONG.fieldOf("start").forGetter(e -> e.start),
        Codec.LONG.fieldOf("activation").forGetter(e -> e.activation),
        Codec.INT.fieldOf("beam_tick").forGetter(e -> e.beamTick),
        UUIDUtil.CODEC_SET.fieldOf("transported").forGetter(e -> e.transported)
    ).apply(i, Incident::new));

    private final Vec3 center;
    private final double radius;
    private final Destination destination;
    private final long start;
    private final long activation;
    private final Set<UUID> transported;
    private final Scene scene = new Scene();
    private int beamTick;

    Incident(Vec3 center, double radius, Destination area, long start, long activation) {
        this(center, radius, area, start, activation, -1, Set.of());
    }

    private Incident(Vec3 center, double radius, Destination area, long start, long activation,
                     int beamTick, Set<UUID> transported) {
        if (!(Math.abs(center.x) <= LIMIT && Math.abs(center.z) <= LIMIT && Math.abs(center.y) < 20_000_000)) {
            throw new IllegalArgumentException("Coordinates of an orb are outside the world");
        }
        if (!(radius > 0 && radius <= LIMIT)) throw new IllegalArgumentException("Radius has to be positive");
        this.center = center;
        this.radius = radius;
        this.destination = area;
        this.start = start;
        this.activation = activation;
        this.beamTick = beamTick;
        this.transported = new HashSet<>(transported);
    }

    boolean active() { return beamTick >= 0; }

    // The deadline uses wall time. The short animation runs in game ticks, so a
    // slow server or a restart never skips the last ring or misses a player.
    boolean tick(ServerLevel level, long now) {
        if (active() || now >= activation) beamTick++;
        if (beamTick > LAST_TICK) {
            scene.close();
            return true;
        }
        double charge = active() ? 1 : Math.clamp((double) (now - start) / (activation - start), 0, 1);
        double bottom = bottomY(level.getMinY());
        double width = beamRadius(beamTick, radius);
        scene.render(level, center, radius, charge, beamTick, bottom, width);
        if (active()) {
            for (ServerPlayer player : level.players()) {
                if (!player.isAlive() || !Participants.online(player)
                    || transported.contains(player.getUUID())) continue;
                Vec3 position = player.position();
                if (position.y > center.y || (beamTick < DROP_TICKS && position.y < bottom)) continue;
                double dx = position.x - center.x;
                double dz = position.z - center.z;
                if (dx * dx + dz * dz > width * width) continue;
                if (transport(player, position.y)) transported.add(player.getUUID());
            }
        }
        return false;
    }

    static double beamRadius(int tick, double radius) {
        if (tick < 0) return 0;
        double core = Math.min(0.85, radius * 0.1);
        double t = Math.clamp((tick - DROP_TICKS) / (double) EXPAND_TICKS, 0, 1);
        return core + (radius - core) * t;
    }

    private double bottomY(int minY) {
        double depth = Math.max(1, center.y - minY + 1);
        return center.y - depth * Math.clamp(beamTick / (double) DROP_TICKS, 0, 1);
    }

    private boolean transport(ServerPlayer player, double yAtImpact) {
        // Never send the root vehicle or a passenger tree through a teleport.
        player.ejectPassengers();
        player.removeVehicle();
        boolean moved = player.teleportTo(player.level(), destination.randomX(), yAtImpact + 500.0,
            destination.randomZ(), Set.of(), player.getYRot(), player.getXRot(), true);
        if (moved) {
            player.setOnGround(false);
            // No effect, immunity, forced damage or changes to the player's abilities.
            // Vanilla handles the entire fall, including water, elytra and enchantments.
        }
        return moved;
    }
}
