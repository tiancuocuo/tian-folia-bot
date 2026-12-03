package xyz.ororigin.tianbot.bot.fakes;

import io.netty.channel.ChannelFutureListener;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.util.function.Consumer;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

public class FakeConnection extends Connection {
   private static final Field PACKET_LISTENER_FIELD = initPacketListenerField();

   public FakeConnection(InetSocketAddress address, String serverHost) {
      super(PacketFlow.SERVERBOUND);
      this.channel = new FakeChannel(null, resolveAddress(address));
      this.address = address;
      this.hostname = serverHost;
   }

   private static Field initPacketListenerField() {
      try {
         Field field = Connection.class.getDeclaredField("packetListener");
         field.setAccessible(true);
         return field;
      } catch (NoSuchFieldException var1) {
         throw new RuntimeException("Unable to access Connection.packetListener", var1);
      }
   }

   public void setGamePacketListener(PacketListener listener) {
      try {
         PACKET_LISTENER_FIELD.set(this, listener);
      } catch (IllegalAccessException var3) {
         throw new RuntimeException("Unable to set Connection.packetListener", var3);
      }
   }

   private static InetAddress resolveAddress(InetSocketAddress address) {
      InetAddress resolved = address.getAddress();
      if (resolved != null) {
         return resolved;
      } else {
         try {
            return InetAddress.getByName(address.getHostString());
         } catch (UnknownHostException var3) {
            return InetAddress.getLoopbackAddress();
         }
      }
   }

   public boolean isConnected() {
      return true;
   }

   public boolean isConnecting() {
      return false;
   }

   public boolean isMemoryConnection() {
      return true;
   }

   public void send(Packet<?> packet) {
   }

   public void send(Packet<?> packet, ChannelFutureListener listener) {
   }

   public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
   }

   public void tick() {
   }

   public void disconnect(Component reason) {
   }

   public void disconnect(DisconnectionDetails details) {
   }

   public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> protocol, T packetListener) {
   }

   public void setupOutboundProtocol(ProtocolInfo<?> protocol) {
   }

   public void runOnceConnected(Consumer<Connection> action) {
   }
}
