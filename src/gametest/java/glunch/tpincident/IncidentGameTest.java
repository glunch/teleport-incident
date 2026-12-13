package glunch.tpincident;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class IncidentGameTest {
    @GameTest
    public void arguments(GameTestHelper h) {
        h.assertTrue(TeleportationIncident.delayMillis("0s") == 0, "instant");
        h.assertTrue(TeleportationIncident.delayMillis("17s") == 17_000, "seconds");
        h.assertTrue(TeleportationIncident.delayMillis("3m") == 180_000, "minutes");
        h.assertTrue(TeleportationIncident.delayMillis("5h") == 18_000_000, "hours");
        h.assertTrue(TeleportationIncident.delayMillis("2d") == 172_800_000, "days");
        for (String invalid : List.of("1", "-2s", "2x", "0.5h", "999999999999999999d")) {
            try {
                TeleportationIncident.delayMillis(invalid);
                h.fail("accepted " + invalid);
            } catch (IllegalArgumentException | ArithmeticException expected) {}
        }
        Destination area = Destination.parse("200, 100, -100, -200");
        h.assertTrue(area.equals(Destination.parse("100 200 -200 -100")), "bound order");
        var point = Destination.parse("1000 1000 -1000 -1000");
        h.assertTrue(point.randomX() == 1000 && point.randomZ() == -1000, "two fixed axes");
        var square = Destination.parse("1000 -1000 1000 -1000");
        h.assertTrue(square.equals(new Destination(-1000, 1000, -1000, 1000)), "opposite limits");
        h.assertTrue(Destination.parse("10 10 -20 40").equals(new Destination(10, 10, -20, 40)), "line");
        Set<Double> xs = new HashSet<>(), zs = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            double x = area.randomX(), z = area.randomZ();
            xs.add(x);
            zs.add(z);
            h.assertTrue(x >= 100 && x <= 200 && z >= -200 && z <= -100, "outside target");
        }
        h.assertTrue(xs.size() > 1 && zs.size() > 1, "random X and Z");
        h.succeed();
    }

    @GameTest(maxTicks = 400)
    public void repeatedCommandScattersPlayer(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Vec3 pos = h.absoluteVec(new Vec3(1.5, 1.25, 1.5));
        String command = "tpincident ~ 400 ~ 0s 20 1000 -1000 1000 -1000";
        Set<Integer> xs = new HashSet<>(), zs = new HashSet<>(), quadrants = new HashSet<>();
        try (Client client = join(level, "IncidentRepeat", pos)) {
            for (int i = 0; i < 24; i++) {
                client.p.snapTo(pos);
                var op = client.p.createCommandSourceStack().withPermission(LevelBasedPermissionSet.ADMIN);
                h.assertTrue(execute(op, command) == 1, "schedule square");
                var store = level.getDataStorage().get(IncidentStore.TYPE);
                long now = System.currentTimeMillis();
                for (int tick = 0; tick <= Incident.LAST_TICK + 1; tick++) store.tick(level, now);
                h.assertTrue(store.size() == 0, "one completed strike");
                Vec3 hit = client.p.position();
                h.assertTrue(hit.y == pos.y + 500, "Y at contact + 500");
                h.assertTrue(Math.abs(hit.x) <= 1000 && Math.abs(hit.z) <= 1000, "inside square");
                xs.add((int) Math.floor(hit.x));
                zs.add((int) Math.floor(hit.z));
                quadrants.add((hit.x < 0 ? 1 : 0) | (hit.z < 0 ? 2 : 0));
                System.out.printf(java.util.Locale.ROOT, "Strike %02d: X %.3f Y %.3f Z %.3f%n",
                    i + 1, hit.x, hit.y, hit.z);
                client.read();
            }
        }
        h.assertTrue(xs.size() > 1 && zs.size() > 1, "both axes vary across incidents");
        h.assertTrue(quadrants.size() > 2, "destinations are spread across the square");
        h.succeed();
    }

    @GameTest(maxTicks = 200)
    public void silentAdminCommandAndBeam(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Vec3 base = h.absoluteVec(new Vec3(2.5, 1, 2.5));
        h.setBlock(2, 3, 2, Blocks.STONE);
        var pig = h.spawn(EntityTypes.PIG, new Vec3(2.5, 1, 2.5));
        var boat = h.spawn(EntityTypes.OAK_BOAT, new Vec3(2.5, 1, 2.5));
        Vec3 pigBefore = pig.position(), boatBefore = boat.position();
        try (Client admin = join(level, "IncidentAdmin", base);
             Client edge = join(level, "IncidentEdge", base.add(3, 0, 4));
             Client outside = join(level, "IncidentOutside", base.add(4, 0, 4));
             Client above = join(level, "IncidentAbove", new Vec3(base.x, 401, base.z))) {
            admin.p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 600));
            h.assertTrue(admin.p.startRiding(boat, true, false), "player mounted");
            double impactY = admin.p.getY();
            List<Client> all = List.of(admin, edge, outside, above);
            all.forEach(Client::read);
            String command = String.format(java.util.Locale.ROOT, "tpincident %.3f 400 %.3f 5h 5 200, 100, -100, -200", base.x, base.z);
            var source = admin.p.createCommandSourceStack();
            var dispatcher = level.getServer().getCommands().getDispatcher();
            var node = dispatcher.getRoot().getChild("tpincident");
            h.assertTrue(node != null, "registered");
            h.assertFalse(node.canUse(source.withPermission(LevelBasedPermissionSet.ALL)), "ordinary player");
            h.assertFalse(node.canUse(source.withPermission(LevelBasedPermissionSet.GAMEMASTER)), "OP 2");
            h.assertTrue(node.canUse(source.withPermission(LevelBasedPermissionSet.OWNER)), "OP 4");
            var op = source.withPermission(LevelBasedPermissionSet.ADMIN);
            h.assertTrue(execute(op, command.replace("5h", "5w")) == 0, "bad duration");
            h.assertTrue(execute(op, command) == 1, "OP 3");
            IncidentStore store = level.getDataStorage().get(IncidentStore.TYPE);
            h.assertTrue(store.size() == 1, "one event");
            var saved = IncidentStore.CODEC.encodeStart(NbtOps.INSTANCE, store).getOrThrow();
            store = IncidentStore.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
            level.getDataStorage().set(IncidentStore.TYPE, store);
            long now = System.currentTimeMillis();
            store.tick(level, now);
            h.assertTrue(admin.p.isPassenger() && admin.p.getY() == impactY, "no early hit");
            long later = now + 18_001_000;
            for (int tick = 0; tick < Incident.DROP_TICKS; tick++) store.tick(level, later);
            h.assertTrue(admin.p.getY() == impactY, "beam still falling");
            store.tick(level, later);
            h.assertTrue(admin.p.getY() == impactY + 500, "Y at contact + 500 under stone");
            h.assertTrue(!admin.p.isPassenger() && boat.position().equals(boatBefore), "vehicle left behind");
            h.assertTrue(!admin.p.onGround() && admin.p.hasEffect(MobEffects.INVISIBILITY), "invisible player stays invisible");
            h.assertTrue(admin.p.getX() >= 100 && admin.p.getX() <= 200 &&
                admin.p.getZ() >= -200 && admin.p.getZ() <= -100, "random bounds");
            Vec3 landing = admin.p.position();
            for (int tick = Incident.DROP_TICKS + 1; tick < Incident.LAST_TICK; tick++) store.tick(level, later);
            h.assertTrue(edge.p.getY() == base.y, "edge not reached");
            edge.p.setPos(base.x + 3, base.y - 18.75, base.z + 4);
            store.tick(level, later);
            h.assertTrue(edge.p.getY() == base.y - 18.75 + 500, "edge reached at current Y");
            h.assertTrue(admin.p.position().equals(landing), "no second teleport");
            h.assertTrue(outside.p.position().equals(base.add(4, 0, 4)), "outside circle");
            h.assertTrue(above.p.getY() == 401, "above the orb");
            h.assertTrue(pig.position().equals(pigBefore) && pig.isAlive(), "pig unchanged");
            h.assertBlockPresent(Blocks.STONE, 2, 3, 2);
            store.tick(level, later);
            h.assertTrue(store.size() == 0, "event complete");
            for (Client c : all) {
                Set<Integer> ids = new HashSet<>();
                int additions = 0;
                for (Packet<?> packet : c.read()) {
                    h.assertFalse(packet instanceof ClientboundSystemChatPacket ||
                        packet instanceof ClientboundSetActionBarTextPacket ||
                        packet instanceof ClientboundSetTitleTextPacket ||
                        packet instanceof ClientboundSetSubtitleTextPacket, "no chat or HUD");
                    if (packet instanceof ClientboundAddEntityPacket add && add.getType() == EntityTypes.TEXT_DISPLAY) {
                        additions++;
                        ids.add(add.getId());
                        h.assertTrue(level.getEntity(add.getId()) == null, "no display in world");
                    }
                    if (packet instanceof ClientboundRemoveEntitiesPacket remove) ids.removeAll(remove.getEntityIds());
                }
                h.assertTrue(additions > 0 && ids.isEmpty(), "all displays removed for " + c.p.getPlainTextName());
            }
        }
        h.succeed();
    }

    @GameTest
    public void fallAndSingleHitSurviveSave(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Vec3 pos = h.absoluteVec(new Vec3(1.5, 1.0, 1.5));
        h.setBlock(1, 0, 1, Blocks.STONE);
        try (Client c = join(level, "IncidentFall", pos)) {
            Incident e = new Incident(pos.add(0, 1000, 0), 10, new Destination(pos.x, pos.x, pos.z, pos.z), 0, 0);
            for (int i = 0; i <= Incident.DROP_TICKS; i++) e.tick(level, 1);
            h.assertTrue(c.p.getY() == pos.y + 500, "raised once");
            var saved = Incident.CODEC.encodeStart(NbtOps.INSTANCE, e).getOrThrow();
            Incident after = Incident.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
            after.tick(level, 2);
            h.assertTrue(c.p.getY() == pos.y + 500, "hit set restored");
            h.assertFalse(c.p.getAbilities().invulnerable, "survival still vulnerable");
            h.assertFalse(c.p.hasEffect(MobEffects.SLOW_FALLING), "no slow falling");
            c.p.setPos(pos);
            float health = c.p.getHealth();
            c.p.doCheckFallDamage(0, -9, 0, true);
            h.assertTrue(c.p.getHealth() < health, "vanilla landing causes damage");
        }
        h.succeed();
    }

    @GameTest
    public void vanillaPacketsAndLongCountdown(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absoluteVec(new Vec3(1.5, 1, 1.5));
        var center = new Vec3(pos.x, 400, pos.z);
        Scene scene = new Scene();
        try (Client c = join(level, "IncidentViewer", pos)) {
            c.read();
            int[] bytes = new int[3];
            int frames = 0;
            for (int i = 0; i <= 201; i++) {
                int phase = i == 0 ? 0 : i == 201 ? 2 : 1;
                int beamTick = phase == 2 ? 68 : -1;
                double charge = phase == 2 ? 1.0 : 0.5 + i / 360_000.0;
                scene.render(level, center, 30, charge, beamTick, level.getMinY(), beamTick < 0 ? 0 : 30);
                var packets = c.read();
                if (phase == 1 && !packets.isEmpty()) frames++;
                for (var packet : packets) {
                    var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
                    try {
                        if (packet instanceof ClientboundSetEntityDataPacket data) {
                            ClientboundSetEntityDataPacket.STREAM_CODEC.encode(buf, data);
                            bytes[phase] += buf.readableBytes();
                            var copy = ClientboundSetEntityDataPacket.STREAM_CODEC.decode(buf);
                            h.assertTrue(copy.id() == data.id() && copy.packedItems().size() == data.packedItems().size(),
                                "metadata round trip");
                        } else if (packet instanceof ClientboundAddEntityPacket spawn) {
                            ClientboundAddEntityPacket.STREAM_CODEC.encode(buf, spawn);
                            bytes[phase] += buf.readableBytes();
                            var copy = ClientboundAddEntityPacket.STREAM_CODEC.decode(buf);
                            h.assertTrue(copy.getType() == EntityTypes.TEXT_DISPLAY, "vanilla display");
                        }
                    } finally {
                        buf.release();
                    }
                }
            }
            h.assertTrue(frames == 5, "five updates in ten seconds when stationary, got " + frames);
            h.assertTrue(bytes[0] > 0 && bytes[1] < 90_000 && bytes[2] > 0, "bounded visual updates");
            System.out.printf("Display payloads before compression, spawn %d B, ten seconds %d B, beam start %d B%n",
                bytes[0], bytes[1], bytes[2]);
            c.p.snapTo(pos.add(800, 0, 0));
            scene.render(level, center, 30, 1, 68, level.getMinY(), 30);
            h.assertTrue(c.read().stream().anyMatch(ClientboundRemoveEntitiesPacket.class::isInstance), "leaving range");
            c.p.snapTo(pos);
            scene.render(level, center, 30, 1, 68, level.getMinY(), 30);
            h.assertTrue(c.read().stream().anyMatch(ClientboundAddEntityPacket.class::isInstance), "re-entering range");
            scene.close();
        }
        h.succeed();
    }

    @GameTest(maxTicks = 400)
    public void botCompatibility(GameTestHelper h) {
        if (!FabricLoader.getInstance().isModLoaded("vexbot")) {
            h.succeed();
            return;
        }
        var level = h.getLevel();
        var server = level.getServer();
        Vec3 pos = h.absoluteVec(new Vec3(1.5, 1, 1.5));
        h.setBlock(1, 0, 1, Blocks.STONE);
        String name = "IncidentBot";
        try {
            var api = Class.forName("vexbot.api.VexBotApi");
            var spawn = api.getMethod("spawnBot", net.minecraft.server.MinecraftServer.class,
                String.class, Vec3.class, float.class, String.class);
            h.assertTrue((boolean) spawn.invoke(null, server, name, pos, 0f, level.dimension().identifier().toString()),
                "VexBot spawn");
            h.startSequence().thenWaitUntil(() ->
                h.assertTrue(server.getPlayerList().getPlayer(name) != null, "VexBot online")
            ).thenExecute(() -> {
                var bot = server.getPlayerList().getPlayer(name);
                h.assertFalse(Participants.online(bot), "no bots");
                Vec3 before = bot.position();
                Incident event = new Incident(before.add(0, 100, 0), 3,
                    new Destination(12, 34, 56, 78), 0, 0);
                for (int i = 0; i <= Incident.LAST_TICK + 1; i++) event.tick(level, 1);
                h.assertTrue(bot.position().equals(before), "bot untouched");
                try {
                    api.getMethod("despawnBot", net.minecraft.server.MinecraftServer.class,
                        String.class).invoke(null, server, name);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }).thenSucceed();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int execute(CommandSourceStack source, String command) {
        try {
            return source.getServer().getCommands().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException(command, e);
        }
    }

    private static Client join(ServerLevel level, String name, Vec3 pos) {
        var server = level.getServer();
        var profile = new GameProfile(UUID.randomUUID(), name);
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var p = new ServerPlayer(server, level, profile, cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        if (FabricLoader.getInstance().isModLoaded("easyauth")) {
            try {
                if (Participants.online(p)) throw new IllegalStateException("Unauthenticated player accepted");
                p.getClass().getMethod("easyAuth$setAuthenticated", boolean.class).invoke(p, true);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        p.setGameMode(GameType.SURVIVAL);
        p.snapTo(pos, 0, 0);
        return new Client(p, channel);
    }

    private record Client(ServerPlayer p, EmbeddedChannel channel) implements AutoCloseable {
        List<Packet<?>> read() {
            List<Packet<?>> result = new ArrayList<>();
            channel.flushOutbound();
            for (Object msg = channel.readOutbound(); msg != null; msg = channel.readOutbound()) {
                if (msg instanceof ClientboundBundlePacket bundle) bundle.subPackets().forEach(result::add);
                else if (msg instanceof Packet<?> packet) result.add(packet);
            }
            return result;
        }

        @Override public void close() {
            p.connection.onDisconnect(new DisconnectionDetails(Component.literal("Test finished")));
            channel.finishAndReleaseAll();
        }
    }
}
