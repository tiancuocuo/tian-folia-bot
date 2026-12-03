package xyz.ororigin.tianbot.bot.fakes;

import io.netty.channel.Channel;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.DefaultChannelPipeline;

/**
 * Real Netty pipeline for the fake channel.
 *
 * <p>PacketEvents' compatibility injector adds its handler before a handler named
 * {@code packet_handler}. The old implementation returned {@code this} from every
 * mutation method, so the handler was never actually installed and PacketEvents
 * eventually kicked the bot with "failed to inject into a channel".</p>
 */
public final class FakeChannelPipeline extends DefaultChannelPipeline {
    public static final String PACKET_HANDLER_NAME = "packet_handler";

    public FakeChannelPipeline(Channel channel) {
        super(channel);
        this.addLast(PACKET_HANDLER_NAME, new ChannelInboundHandlerAdapter());
    }
}
