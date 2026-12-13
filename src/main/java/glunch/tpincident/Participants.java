package glunch.tpincident;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;

/** The server player list can also include bots and connections at a login prompt. */
final class Participants {
    private static final Method AUTHENTICATED = authCheck();

    private Participants() {}

    static boolean online(ServerPlayer player) {
        if (player.isRemoved() || player.hasDisconnected() || player.connection == null
            || !player.connection.hasClientLoaded()) return false;
        for (Class<?> type = player.getClass(); type != ServerPlayer.class; type = type.getSuperclass()) {
            String name = type.getName();
            if (name.equals("vexbot.fakeplayer.bot.BotPlayer") || name.endsWith(".FakePlayer")
                || name.equals("carpet.patches.EntityPlayerMPFake")) return false;
        }
        if (AUTHENTICATED == null) return true;
        try {
            return Boolean.TRUE.equals(AUTHENTICATED.invoke(player));
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    private static Method authCheck() {
        if (!FabricLoader.getInstance().isModLoaded("easyauth")) return null;
        try {
            return ServerPlayer.class.getMethod("easyAuth$isAuthenticated");
        } catch (NoSuchMethodException e) {
            LoggerFactory.getLogger("tpincident").warn("EasyAuth status unavailable. Using vanilla player checks.");
            return null;
        }
    }
}
