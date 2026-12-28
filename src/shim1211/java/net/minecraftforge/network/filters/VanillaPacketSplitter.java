package net.minecraftforge.network.filters;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.class_2535;
import net.minecraft.class_2539;
import net.minecraft.class_2540;
import net.minecraft.class_2547;
import net.minecraft.class_2596;
import net.minecraft.class_2598;
import net.minecraft.class_2658;
import net.minecraft.class_2960;
import net.minecraftforge.network.ConnectionData;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.event.EventNetworkChannel;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class VanillaPacketSplitter {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final class_2960 CHANNEL = class_2960.method_60655("forge", "split");
    private static final String VERSION = "1.1";
    private static final int PROTOCOL_MAX = 0x800000;
    private static final int PAYLOAD_TO_CLIENT_MAX = 0x100000;
    private static final int PART_SIZE = 1048570;
    private static final byte STATE_FIRST = 1;
    private static final byte STATE_LAST = 2;
    private static final List<class_2540> receivedBuffers = new ArrayList<class_2540>();

    public static void register() {
        Predicate<String> versionCheck = NetworkRegistry.acceptMissingOr(VERSION);
        EventNetworkChannel channel = NetworkRegistry.newEventChannel(CHANNEL, () -> VERSION, versionCheck, versionCheck);
        channel.addListener(VanillaPacketSplitter::onClientPacket);
    }

    public static void appendPackets(class_2539 protocol, class_2598 direction, class_2596<?> packet, List<? super class_2596<?>> out) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 网络包 API 已改（class_2596/class_2540/class_2658 record），VanillaPacketSplitter#appendPackets 未实现");
    }

    private static boolean heuristicIsDefinitelySmallEnough(class_2596<?> packet) {
        return false;
    }

    private static void onClientPacket(NetworkEvent.ServerCustomPayloadEvent event) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 网络包 API 已改（class_2596/class_2540/class_2658 record），VanillaPacketSplitter#onClientPacket 未实现");
    }

    private static <T extends class_2547> void genericsFtw(class_2596<T> pkt, Object listener) {
        pkt.method_11054((T) listener);
    }

    public static RemoteCompatibility getRemoteCompatibility(class_2535 manager) {
        ConnectionData connectionData = NetworkHooks.getConnectionData(manager);
        if (connectionData != null && connectionData.getChannels().containsKey((Object)CHANNEL)) {
            return RemoteCompatibility.PRESENT;
        }
        return RemoteCompatibility.ABSENT;
    }

    public static boolean isRemoteCompatible(class_2535 manager) {
        return VanillaPacketSplitter.getRemoteCompatibility(manager) != RemoteCompatibility.ABSENT;
    }

    public static enum RemoteCompatibility {
        ABSENT,
        PRESENT;

    }
}
