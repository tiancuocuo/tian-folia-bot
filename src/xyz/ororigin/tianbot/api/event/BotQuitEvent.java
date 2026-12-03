package xyz.ororigin.tianbot.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import xyz.ororigin.tianbot.api.BotHandle;

public class BotQuitEvent extends Event {
   private static final HandlerList HANDLERS = new HandlerList();
   private final BotHandle bot;

   public BotQuitEvent(@NotNull BotHandle bot) {
      this.bot = bot;
   }

   @NotNull
   public BotHandle getBot() {
      return this.bot;
   }

   @NotNull
   public HandlerList getHandlers() {
      return HANDLERS;
   }

   @NotNull
   public static HandlerList getHandlerList() {
      return HANDLERS;
   }
}
