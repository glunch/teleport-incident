package glunch.tpincident;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TeleportationIncident implements ModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("tpincident");
    private static final Pattern TIME = Pattern.compile("([0-9]+)([smhd])");

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, selection) -> register(dispatcher));
        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            IncidentStore store = level.getDataStorage().get(IncidentStore.TYPE);
            if (store != null) store.tick(level, System.currentTimeMillis());
        });
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tpincident")
            .requires(Commands.hasPermission(Commands.LEVEL_ADMINS))
            .then(Commands.argument("center", Vec3Argument.vec3(false))
                .then(Commands.argument("delay", StringArgumentType.word())
                    .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0, Incident.LIMIT))
                        .then(Commands.argument("x1_x2_z1_z2", StringArgumentType.greedyString())
                            .executes(TeleportationIncident::schedule))))));
    }

    private static int schedule(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        Vec3 center = Vec3Argument.getVec3(ctx, "center");
        String delay = StringArgumentType.getString(ctx, "delay");
        try {
            long now = System.currentTimeMillis();
            long activation = Math.addExact(now, delayMillis(delay));
            double radius = DoubleArgumentType.getDouble(ctx, "radius");
            Destination area = Destination.parse(StringArgumentType.getString(ctx, "x1_x2_z1_z2"));
            Incident event = new Incident(center, radius, area, now, activation);
            level.getDataStorage().computeIfAbsent(IncidentStore.TYPE).add(event);
            LOG.info("Coordinates: {} {} {}. Time before activation: {}. Radius: {}. Dimension: {}.",
                coordinate(center.x), coordinate(center.y), coordinate(center.z), delay, coordinate(radius),
                level.dimension().identifier());
            return 1;
        } catch (IllegalArgumentException | ArithmeticException e) {
            LOG.warn("Command declined /tpincident: {}", e.getMessage());
            return 0;
        }
    }

    private static String coordinate(double d) {
        return BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
    }

    static long delayMillis(String text) {
        Matcher matcher = TIME.matcher(text);
        if (!matcher.matches()) throw new IllegalArgumentException("Time is expected in format of 30s, 5m, 2h or 1d");
        long unit = switch (matcher.group(2)) {
            case "s" -> 1_000L;
            case "m" -> 60_000L;
            case "h" -> 3_600_000L;
            case "d" -> 86_400_000L;
            default -> throw new IllegalArgumentException(text);
        };
        return Math.multiplyExact(Long.parseLong(matcher.group(1)), unit);
    }
}
