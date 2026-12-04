package xyz.ororigin.tianbot.bot.fakes;

import io.netty.channel.Channel;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.DefaultChannelPipeline;

/**
 * Real Netty pipeline for the fake channel.
 *
 * <p>假人的 pipeline 需要模拟真实玩家的结构，否则第三方协议插件注入时会失败：</p>
 *
 * <ul>
 *   <li><b>PacketEvents</b> 会在 {@code packet_handler} 前插入处理器；</li>
 *   <li><b>ProtocolLib</b> 会执行 {@code addAfter("encoder", ...)}。如果 pipeline 里没有名为
 *       {@code encoder} 的处理器，Netty 会抛 {@code NoSuchElementException}，
 *       该异常会直接终止这个 event loop，随后所有插件的 PlayerJoinEvent 任务都会
 *       以 {@code RejectedExecutionException: event executor terminated} 失败，
 *       最终拖垮区域 tick。因此这里按真实连接补上 decoder / encoder 占位。</li>
 * </ul>
 */
public final class FakeChannelPipeline extends DefaultChannelPipeline {
    public static final String PACKET_HANDLER_NAME = "packet_handler";

    public FakeChannelPipeline(Channel channel) {
        super(channel);
        this.addLast("decoder", new ChannelInboundHandlerAdapter());
        this.addLast("encoder", new ChannelOutboundHandlerAdapter());
        this.addLast(PACKET_HANDLER_NAME, new ChannelInboundHandlerAdapter());
    }
}
