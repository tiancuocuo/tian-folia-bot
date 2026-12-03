package xyz.ororigin.tianbot.bot.fakes;

import io.netty.channel.AbstractChannel;
import io.netty.channel.Channel;
import io.netty.channel.ChannelConfig;
import io.netty.channel.ChannelMetadata;
import io.netty.channel.ChannelOutboundBuffer;
import io.netty.channel.ChannelPromise;
import io.netty.channel.DefaultChannelConfig;
import io.netty.channel.DefaultChannelPipeline;
import io.netty.channel.DefaultEventLoop;
import io.netty.channel.EventLoop;
import io.netty.util.ReferenceCountUtil;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

public class FakeChannel extends AbstractChannel {
   private static EventLoop sharedEventLoop;
   private final ChannelConfig config = new DefaultChannelConfig(this);
   private final InetAddress address;

   private static synchronized EventLoop sharedEventLoop() {
      EventLoop loop = sharedEventLoop;
      if (loop == null || loop.isShuttingDown()) {
         loop = new DefaultEventLoop();
         sharedEventLoop = loop;
      }

      return loop;
   }

   public static synchronized void shutdownEventLoop() {
      EventLoop loop = sharedEventLoop;
      sharedEventLoop = null;
      if (loop != null) {
         try {
            loop.shutdownGracefully(0L, 1L, TimeUnit.SECONDS);
         } catch (Throwable var2) {
         }
      }
   }

   public FakeChannel(Channel parent, InetAddress address) {
      super(parent);
      this.address = address;
   }

   /**
    * Installs the real Netty pipeline as {@code AbstractChannel}'s own pipeline field.
    * Overriding {@link #pipeline()} instead would leave the internal field pointing at a
    * different {@code DefaultChannelPipeline}, so registration and handler lifecycle events
    * would act on a pipeline nobody can see.
    */
   @Override
   protected DefaultChannelPipeline newChannelPipeline() {
      return new FakeChannelPipeline(this);
   }

   public ChannelConfig config() {
      this.config.setAutoRead(true);
      return this.config;
   }

   protected void doBeginRead() throws Exception {
   }

   protected void doBind(SocketAddress localAddress) throws Exception {
   }

   protected void doClose() throws Exception {
   }

   protected void doDisconnect() throws Exception {
   }

   protected void doWrite(ChannelOutboundBuffer in) throws Exception {
      while (true) {
         Object msg = in.current();
         if (msg == null) {
            return;
         }

         ReferenceCountUtil.release(in.remove());
      }
   }

   public boolean isActive() {
      return true;
   }

   protected boolean isCompatible(EventLoop eventLoop) {
      return true;
   }

   public boolean isOpen() {
      return true;
   }

   protected SocketAddress localAddress0() {
      return new InetSocketAddress(this.address, 25565);
   }

   public ChannelMetadata metadata() {
      return new ChannelMetadata(true);
   }

   protected AbstractUnsafe newUnsafe() {
      return new AbstractUnsafe() {
         {
            Objects.requireNonNull(FakeChannel.this);
         }

         public void connect(SocketAddress remoteAddress, SocketAddress localAddress, ChannelPromise promise) {
            this.safeSetSuccess(promise);
         }
      };
   }

   protected SocketAddress remoteAddress0() {
      return new InetSocketAddress(this.address, 25565);
   }

   public EventLoop eventLoop() {
      return sharedEventLoop();
   }
}
