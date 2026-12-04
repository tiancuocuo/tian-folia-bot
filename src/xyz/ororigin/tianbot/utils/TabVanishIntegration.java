package xyz.ororigin.tianbot.utils;

import me.neznamy.tab.api.TabPlayer;
import me.neznamy.tab.api.integration.VanishIntegration;
import xyz.ororigin.tianbot.bot.BotManager;

/**
 * 把 TianBot 假人接入 TAB 的 Vanish（隐身）体系。
 *
 * <p>TAB 6.x 的公开 API 没有「从 Tab 列表移除某个玩家」的方法，但它提供了
 * {@link VanishIntegration} 这个扩展点：TAB 在构建 Tab 列表 / 名牌时会询问
 * {@link #isVanished(TabPlayer)} 与 {@link #canSee(TabPlayer, TabPlayer)}。
 * 只要把假人判定为「已隐身」，TAB 就不会把它放进任何人的 Tab 列表。</p>
 *
 * <p>注意：这里只影响 Tab 列表与名牌的可见性，不会移除假人实体，玩家仍然能看到、
 * 攻击到假人（假人需要留在玩家列表里才能保证实体同步）。</p>
 */
public final class TabVanishIntegration extends VanishIntegration {

    public TabVanishIntegration() {
        super("TianBot");
    }

    @Override
    public boolean canSee(TabPlayer viewer, TabPlayer target) {
        // 目标是假人时，任何查看者都看不到它。
        return !isBot(target);
    }

    @Override
    public boolean isVanished(TabPlayer player) {
        return isBot(player);
    }

    private static boolean isBot(TabPlayer player) {
        return player != null && BotManager.botMap.containsKey(player.getUniqueId());
    }
}
