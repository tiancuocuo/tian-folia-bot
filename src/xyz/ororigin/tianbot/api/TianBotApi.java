package xyz.ororigin.tianbot.api;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Location;

public interface TianBotApi {
    CompletableFuture<BotHandle> spawnBot(String var1);

    CompletableFuture<BotHandle> spawnBotAt(String var1, Location var2);

    CompletableFuture<BotHandle> spawnBot(String var1, String var2, int var3, boolean var4);

    CompletableFuture<Void> stopBot(String var1);

    CompletableFuture<Void> stopBot(UUID var1);

    CompletableFuture<Void> setVisible(String var1, boolean var2);

    CompletableFuture<Void> shutdownAll();

    Optional<BotHandle> getBot(String var1);

    Optional<BotHandle> getBot(UUID var1);

    Collection<BotHandle> getBots();

    CompletableFuture<Void> runScript(String var1, String var2);

    BotPropertyApi properties();
}
