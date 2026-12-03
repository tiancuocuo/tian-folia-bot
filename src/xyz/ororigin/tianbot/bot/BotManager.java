package xyz.ororigin.tianbot.bot;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BotManager {
    public static Map<UUID, Bot> botMap = new ConcurrentHashMap<>();
    private static final Map<String, UUID> NAME_TO_UUID = new ConcurrentHashMap<>();

    public static void register(Bot bot) {
        if (bot == null) {
            return;
        }

        UUID uuid = bot.uuid();
        botMap.put(uuid, bot);
        NAME_TO_UUID.put(bot.name().toLowerCase(Locale.ROOT), uuid);
    }

    public static void unregister(Bot bot) {
        if (bot == null) {
            return;
        }

        UUID uuid = bot.uuid();
        botMap.remove(uuid);
        NAME_TO_UUID.remove(bot.name().toLowerCase(Locale.ROOT), uuid);
        if (bot.serverPlayer != null) {
            botMap.remove(bot.serverPlayer.getUUID());
        }
    }

    public static Optional<Bot> getBot(String name) {
        if (name == null) {
            return Optional.empty();
        }

        UUID uuid = NAME_TO_UUID.get(name.toLowerCase(Locale.ROOT));
        if (uuid == null) {
            uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        }

        return Optional.ofNullable(botMap.get(uuid));
    }

    public static Optional<Bot> getBot(UUID uuid) {
        return Optional.ofNullable(botMap.get(uuid));
    }

    public static Collection<Bot> bots() {
        return botMap.values();
    }

    public static void saveGhostBots() {
        for (Bot bot : new ArrayList<>(botMap.values())) {
            if (bot != null) {
                bot.saveGhostDataOnDisable();
            }
        }
    }

    public static void shutDown() {
        synchronized (botMap) {
            for (Bot bot : new ArrayList<>(botMap.values())) {
                if (bot != null) {
                    bot.logout();
                }
            }
        }
    }

    public static void reset() {
        synchronized (botMap) {
            botMap.clear();
            NAME_TO_UUID.clear();
        }
    }
}
