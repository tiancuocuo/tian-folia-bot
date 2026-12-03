package xyz.ororigin.tianbot.bot.action.module;

import java.lang.reflect.Method;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/**
 * 兼容 26.2 / 26.3 的手臂挥动动画调用。
 *
 * <ul>
 *   <li>26.2：{@code ServerPlayer.swing(InteractionHand)}</li>
 *   <li>26.3：{@code ServerPlayer.swing(InteractionHand, SwingAnimation, boolean)}</li>
 * </ul>
 *
 * 找不到任何可用签名时静默跳过动画，不影响攻击/使用物品逻辑本身。
 */
public final class SwingCompat {
   private static final Method SWING;
   private static final Method SWING_WITH_ANIMATION;
   private static final Object DEFAULT_ANIMATION;

   static {
      Method direct = null;
      Method withAnimation = null;
      Object defaultAnimation = null;
      try {
         direct = ServerPlayer.class.getMethod("swing", InteractionHand.class);
      } catch (Throwable ignored) {
         try {
            direct = ServerPlayer.class.getMethod("swing", InteractionHand.class, boolean.class);
         } catch (Throwable ignored2) {
            // 26.3 signature is resolved below.
         }
      }
      if (direct == null) {
         try {
            Class<?> animationType = Class.forName("net.minecraft.world.item.component.SwingAnimation");
            defaultAnimation = animationType.getField("DEFAULT").get(null);
            withAnimation = ServerPlayer.class.getMethod("swing", InteractionHand.class, animationType, boolean.class);
         } catch (Throwable ignored) {
            // Neither signature exists; animations stay disabled.
         }
      }
      SWING = direct;
      SWING_WITH_ANIMATION = withAnimation;
      DEFAULT_ANIMATION = defaultAnimation;
   }

   private SwingCompat() {
   }

   public static void swing(ServerPlayer player, InteractionHand hand) {
      if (player == null) {
         return;
      }
      try {
         if (SWING != null) {
            if (SWING.getParameterCount() == 1) {
               SWING.invoke(player, hand);
            } else {
               SWING.invoke(player, hand, true);
            }
         } else if (SWING_WITH_ANIMATION != null) {
            SWING_WITH_ANIMATION.invoke(player, hand, DEFAULT_ANIMATION, true);
         }
      } catch (Throwable ignored) {
      }
   }
}
