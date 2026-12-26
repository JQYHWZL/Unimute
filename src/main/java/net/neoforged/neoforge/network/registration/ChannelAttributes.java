package net.neoforged.neoforge.network.registration;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.class_2535;
import net.minecraft.class_2960;
import net.neoforged.neoforge.network.connection.ConnectionType;

/**
 * NeoForge 1.21.1 的 {@code ChannelAttributes}：挂在连接上的 NeoForge 网络状态。
 *
 * <p>已实现：{@code ADHOC_CHANNELS}（{@code minecraft:register}/{@code unregister} 广告的临时通道）与
 * {@code CONNECTION_TYPE}（对端是不是 NeoForge 连接）。
 * 1.20.1 的 {@code Connection} 没有可公开拿到的 netty {@code Channel}（`channel` 字段私有），所以这里用
 * 以连接为键的 {@link WeakHashMap} 存同样的两项状态（连接回收即释放）。
 * 未实现：{@code PAYLOAD_SETUP}/{@code COMMON_CHANNELS}——它们引用的
 * {@code NetworkPayloadSetup}/{@code ConnectionProtocol} 是 1.20.2+ 的协议模型，1.20.1 没有。
 */
public final class ChannelAttributes {

    private static final Map<class_2535, ConnectionType> CONNECTION_TYPES = Collections.synchronizedMap(new WeakHashMap<>());

    private static final Map<class_2535, Set<class_2960>> ADHOC_CHANNELS = Collections.synchronizedMap(new WeakHashMap<>());

    private ChannelAttributes() {
    }

    public static ConnectionType getConnectionType(class_2535 connection) {
        ConnectionType type = CONNECTION_TYPES.get(connection);
        return type == null ? ConnectionType.OTHER : type;
    }

    public static void setConnectionType(class_2535 connection, ConnectionType type) {
        CONNECTION_TYPES.put(connection, type);
    }

    public static Set<class_2960> getOrCreateAdHocChannels(class_2535 connection) {
        Set<class_2960> channels = ADHOC_CHANNELS.get(connection);
        if (channels == null) {
            channels = ConcurrentHashMap.newKeySet();
            ADHOC_CHANNELS.put(connection, channels);
        }
        return channels;
    }
}
