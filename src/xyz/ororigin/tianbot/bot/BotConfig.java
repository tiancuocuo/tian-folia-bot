package xyz.ororigin.tianbot.bot;

import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;

public class BotConfig {
    public String host = "example.com";
    @NotNull
    public String address;
    @NotNull
    public int port;
    @NotNull
    public String botName;
    public boolean isGhost = false;
    public Location spawnLocation;

    public String getHost() {
        return this.host;
    }

    public String getAddress() {
        return this.address;
    }

    public int getPort() {
        return this.port;
    }

    public String getBotName() {
        return this.botName;
    }

    public Location getSpawnLocation() {
        return this.spawnLocation;
    }

    public boolean isGhost() {
        return this.isGhost;
    }
}
