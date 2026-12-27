package net.minecraftforge.network;

import io.netty.buffer.Unpooled;
import io.netty.util.Attribute;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.class_2535;
import net.minecraft.class_2540;
import net.minecraft.class_2960;
import org.apache.commons.lang3.tuple.Pair;

/**
 * 原版 {@code minecraft:register}/{@code unregister} 通道的处理器（对标
 * {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类，按反编译源对齐）：按连接记下通道列表，
 * 两边各发一份、据此判断「这个通道对端有没有」。
 */
public class MCRegisterPacketHandler {

    public static final MCRegisterPacketHandler INSTANCE = new MCRegisterPacketHandler();

    public MCRegisterPacketHandler() {
    }

    public void addChannels(Set<class_2960> locations, class_2535 manager) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " MCRegisterPacketHandler.addChannels：本宿主没有入站连接通道（连接属性表未承载）");
    }

    void registerListener(NetworkEvent evt) {
        ChannelList channelList = getFrom(evt);
        channelList.updateFrom(evt.getSource(), evt.getPayload(), NetworkEvent.RegistrationChangeType.REGISTER);
        evt.getSource().get().setPacketHandled(true);
    }

    void unregisterListener(NetworkEvent evt) {
        ChannelList channelList = getFrom(evt);
        channelList.updateFrom(evt.getSource(), evt.getPayload(), NetworkEvent.RegistrationChangeType.UNREGISTER);
        evt.getSource().get().setPacketHandled(true);
    }

    private static ChannelList getFrom(class_2535 manager) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " MCRegisterPacketHandler.getFrom：本宿主没有入站连接通道（连接属性表未承载）");
    }

    private static ChannelList getFrom(NetworkEvent event) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " MCRegisterPacketHandler.getFrom：本宿主没有入站连接通道（连接属性表未承载）");
    }

    public void sendRegistry(class_2535 manager, NetworkDirection dir) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " MCRegisterPacketHandler.sendRegistry：本宿主没有可写入的连接（buildPacket 亦按能力缺口拒绝）");
    }

    public static class ChannelList {
        private Set<class_2960> locations = new HashSet<>();
        private Set<class_2960> remoteLocations = Set.of();

        public void updateFrom(Supplier<NetworkEvent.Context> source, class_2540 buffer,
                NetworkEvent.RegistrationChangeType changeType) {
            byte[] data = new byte[Math.max(buffer.readableBytes(), 0)];
            buffer.readBytes(data);
            Set<class_2960> oldLocations = this.locations;
            this.locations = this.bytesToResLocation(data);
            this.remoteLocations = Set.copyOf(this.locations);
            oldLocations.addAll(this.locations);
        }

        byte[] toByteArray() {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            for (class_2960 rl : this.locations) {
                bos.writeBytes(rl.toString().getBytes(StandardCharsets.UTF_8));
                bos.write(0);
            }
            return bos.toByteArray();
        }

        private Set<class_2960> bytesToResLocation(byte[] all) {
            HashSet<class_2960> rl = new HashSet<>();
            int last = 0;
            for (int cur = 0; cur < all.length; cur++) {
                if (all[cur] != 0) {
                    continue;
                }
                String name = new String(all, last, cur - last, StandardCharsets.UTF_8);
                rl.add(class_2960.method_60654(name));
                last = cur + 1;
            }
            return rl;
        }

        public Set<class_2960> getRemoteLocations() {
            return this.remoteLocations;
        }
    }
}
