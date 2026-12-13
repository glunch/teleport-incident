package glunch.tpincident;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

public class IncidentVisualTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().setUseConsistentSettings(false)
            .adjustSettings(settings -> settings.setSeed("859373509")).create()) {
            world.getConnection().waitForChunksDownload();
            context.runOnClient(mc -> {
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                mc.options.renderDistance().set(16);
            });
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.setGameMode(GameType.SPECTATOR);
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
                server.setWeatherParameters(6000, 0, false, false);
                player.teleportTo(player.level(), 0, 126, 0, Set.of(), 0, -31, true);
            });
            world.getConnection().waitForChunksDownload();
            context.waitTicks(25);
            context.runOnClient(mc -> System.out.println("Gallery view distance: "
                + mc.options.getEffectiveRenderDistance()));
            shot(context, world, "01-orb", new Vec3(0, 151, 39), 30, 0.0, -1);
            shot(context, world, "02-storm", new Vec3(0, 190, 88), 35, 1.0, -1);
            shot(context, world, "03-beam", new Vec3(0, 232, 108), 30, 1.0, 68);
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.teleportTo(player.level(), 0, 126, 0, Set.of(), 0, -70, true);
            });
            context.waitTicks(8);
            shot(context, world, "04-high-orb", new Vec3(0, 400, 100), 30, 1.0, -1);
            context.runOnClient(mc -> mc.options.renderDistance().set(24));
            context.waitTicks(28);
            context.runOnClient(mc -> System.out.println("Sky view distance: "
                + mc.options.getEffectiveRenderDistance()));
            shot(context, world, "04b-high-far", new Vec3(0, 400, 100), 30, 1.0, -1);
            context.runOnClient(mc -> mc.options.renderDistance().set(16));
            world.getServer().runOnServer(server -> {
                var player = world.getConnection().getServerPlayer();
                player.teleportTo(player.level(), 0.5, 115, -44.5, Set.of(), 0, -8, true);
            });
            context.waitTicks(32);
            shot(context, world, "05-side", new Vec3(0.5, 158, 35.5), 23, 1.0, 68);
            moveCamera(context, world, 35, 149.38, 39, 90, 0);
            shot(context, world, "06-profile", new Vec3(0, 151, 39), 30, 0.0, -1);
            moveCamera(context, world, -12, 184, 52, -137.3f, 62.9f);
            shot(context, world, "07-overhead", new Vec3(0, 151, 39), 30, 0.0, -1);
            moveCamera(context, world, 0.5, 160, -32.5, 0, 17);
            shot(context, world, "08-high-beam", new Vec3(0.5, 400, 35.5), 20, 1.0, 68);
            // Use Fabric's reduced distance again to force several host chunk changes.
            context.runOnClient(mc -> mc.options.renderDistance().set(5));
            context.waitTicks(12);
            checkFlight(context, world);
            checkScatter(context, world);
            // A real client acknowledges the teleport, falls and lands on stone.
            world.getServer().runOnServer(server -> {
                var level = server.overworld();
                var player = world.getConnection().getServerPlayer();
                for (int x = -1; x <= 1; x++) {
                    for (int z = -1; z <= 1; z++) {
                        level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, 179, z),
                            net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                    }
                }
                player.setGameMode(GameType.SURVIVAL);
                player.teleportTo(level, 0.5, 180, 0.5, Set.of(), 0, -85, true);
            });
            context.waitTicks(10);
            world.getServer().runCommand("tpincident 0.5 400 0.5 1s 20 0.5 0.5 0.5 0.5");
            context.waitFor(mc -> mc.player != null && mc.player.getY() > 670, 400);
            context.waitFor(mc -> mc.player != null && mc.player.isDeadOrDying(), 500);
            context.runOnClient(mc -> {
                if (mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            });
        }
    }

    private void checkFlight(ClientGameTestContext context, TestSingleplayerContext world) {
        var origin = new Vec3(0.5, 400, 35.5);
        world.getServer().runOnServer(server -> {
            var player = world.getConnection().getServerPlayer();
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            // Test-only survey lines. Gold marks the exact 50-block boundary.
            for (int i = -67; i <= 67; i++) {
                var block = Math.abs(i) == 50 ? Blocks.GOLD_BLOCK
                    : i % 5 == 0 ? Blocks.SEA_LANTERN : Blocks.DEEPSLATE_TILES;
                server.overworld().setBlockAndUpdate(new BlockPos(i, 140, 35), block.defaultBlockState());
                server.overworld().setBlockAndUpdate(new BlockPos(0, 140, 35 + i), block.defaultBlockState());
            }
        });
        for (int radius : new int[] {50, 1}) {
            var scene = new Scene();
            moveCamera(context, world, 0.5, 192, -58.5, 0, 29);
            flightFrame(context, world, scene, origin, radius, -1);
            moveCamera(context, world, 35.5, 390, 35.5, 90, -14);
            flightFrame(context, world, scene, origin, radius, -1);
            moveCamera(context, world, -48.5, 161, -13.5, -45, 19);
            flightFrame(context, world, scene, origin, radius, 38);
            moveCamera(context, world, -64.5, 178, -29.5, -45, 24);
            flightFrame(context, world, scene, origin, radius, 68);
            if (radius == 50) context.takeScreenshot("09-radius-50");
            moveCamera(context, world, 182.5, 210, 35.5, 90, 21);
            flightFrame(context, world, scene, origin, radius, 68);
            moveCamera(context, world, 71.5, 180, 35.5, 90, 30);
            flightFrame(context, world, scene, origin, radius, 68);
            if (radius == 50) context.takeScreenshot("10-return");
            world.getServer().runOnServer(server -> scene.close());
            world.getConnection().waitForClientboundPackets();
            context.waitTicks(2);
        }
        world.getServer().runOnServer(server ->
            world.getConnection().getServerPlayer().setGameMode(GameType.SPECTATOR));
    }

    private void flightFrame(ClientGameTestContext context, TestSingleplayerContext world, Scene scene,
                             Vec3 origin, int radius, int phase) {
        double actualRadius = Incident.beamRadius(phase, radius);
        world.getServer().runOnServer(server -> {
            for (int i = 0; i < 5; i++) {
                scene.render(server.overworld(), origin, radius, 1, phase, server.overworld().getMinY(), actualRadius);
            }
        });
        world.getConnection().waitForClientboundPackets();
        context.waitTicks(6);
        context.runOnClient(mc -> {
            double core = Math.clamp(1.6 + 0.14 * radius, 2.25, 16) * 1.24 * Math.cos(Math.PI / 24);
            int surfaces = 0, walls = 0;
            for (var entity : mc.level.entitiesForRendering()) {
                if (!(entity instanceof Display.TextDisplay d) || d.renderState() == null) continue;
                int color = d.getEntityData().get(Display.TextDisplay.DATA_BACKGROUND_COLOR_ID);
                if (color == 0) continue;
                // Reconstruct the rendered center of a 5 by 10 background panel, including its anchor.
                var matrix = d.renderState().transformation().get(1).getMatrix();
                Vector3f local = matrix.transformPosition(new Vector3f(0.0125f, 0.125f, 0));
                var delta = d.position().add(local.x, local.y, local.z).subtract(origin);
                if (Math.abs(delta.length() - core) < 0.001) surfaces++;
                if ((color >>> 24) == 255 && (color & 255) == 255 &&
                    (color >>> 8 & 255) >= 245 && (color >>> 16 & 255) <= 190) {
                    if (Math.abs(delta.horizontalDistance() - actualRadius) > 0.001) {
                        throw new AssertionError("Offset beam wall: " + delta + ", radius " + radius);
                    }
                    walls++;
                }
            }
            if (surfaces != 288 || (phase >= 0 && walls != 160)) {
                throw new AssertionError("Expected fixed orb and beam at " + origin + ", found " + surfaces
                    + " orb faces and " + walls + " walls, camera " + mc.player.position());
            }
            System.out.printf("World anchor verified at radius %d, phase %d, camera %s%n",
                radius, phase, mc.player.position());
        });
    }

    private void checkScatter(ClientGameTestContext context, TestSingleplayerContext world) {
        Set<Integer> xs = new java.util.HashSet<>(), zs = new java.util.HashSet<>();
        for (int i = 0; i < 3; i++) {
            world.getServer().runOnServer(server -> world.getConnection().getServerPlayer()
                .teleportTo(server.overworld(), 0, 126, 0, Set.of(), 0, -85, true));
            context.waitFor(mc -> mc.player != null && mc.player.getY() == 126.0, 300);
            world.getServer().runCommand("tpincident 0 400 0 0s 20 1000 -1000 1000 -1000");
            context.waitFor(mc -> mc.player != null && mc.player.getY() == 626.0, 300);
            context.runOnClient(mc -> {
                Vec3 hit = mc.player.position();
                if (Math.abs(hit.x) > 1000 || Math.abs(hit.z) > 1000) {
                    throw new AssertionError("Outside destination square: " + hit);
                }
                xs.add((int) Math.floor(hit.x));
                zs.add((int) Math.floor(hit.z));
                System.out.println("Client arrival: " + hit);
            });
            context.waitTicks(Incident.LAST_TICK + 2);
        }
        if (xs.size() < 2 || zs.size() < 2) throw new AssertionError("Repeated block coordinates");
    }

    private void moveCamera(ClientGameTestContext context, TestSingleplayerContext world,
                            double x, double y, double z, float yaw, float pitch) {
        world.getServer().runOnServer(server -> world.getConnection().getServerPlayer()
            .teleportTo(server.overworld(), x, y, z, Set.of(), yaw, pitch, true));
        context.waitTicks(18);
    }

    private void shot(ClientGameTestContext context, TestSingleplayerContext world, String name,
                      Vec3 center, double radius, double progress, int tick) {
        Scene scene = new Scene();
        world.getServer().runOnServer(server -> scene.render(server.overworld(), center, radius, progress,
            tick, server.overworld().getMinY(), Incident.beamRadius(tick, radius)));
        world.getConnection().waitForClientboundPackets();
        context.waitTicks(10);
        context.runOnClient(mc -> {
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof Display.TextDisplay display && display.textRenderState() != null) return;
            }
            throw new AssertionError("No vanilla displays for " + name);
        });
        context.takeScreenshot(name);
        world.getServer().runOnServer(server -> scene.close());
        world.getConnection().waitForClientboundPackets();
        context.waitTicks(3);
        context.runOnClient(mc -> {
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof Display.TextDisplay) throw new AssertionError("Stale display after " + name);
            }
        });
    }
}
