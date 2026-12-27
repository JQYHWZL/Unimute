package net.minecraftforge.network;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.class_2960;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.network.ServerStatusPing}：
 * 服务器列表里那一段「模组通道 + 版本」信息（多人游戏列表的 FML 标记）。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是类型引用（{@code ServerStatusPing$ChannelData} 随之）；形状按基线 MEMBER 行。
 *
 * <h2>实现了什么</h2>
 *
 * <p>{@link #channels()}、{@link #mods()}、{@link #getFMLNetworkVersion()}、{@link #isTruncated()} 与两个构造器
 * ——都是真数据（不可变快照）。{@link #equals}/{@link #hashCode}/{@link #toString} 按内容实现。
 *
 * <p><b>没实现</b>：{@code toBuf()}（要 Netty 的 {@code ByteBuf} 编解码）与 {@code CODEC}
 * （{@code com.mojang.serialization.Codec} 的序列化表）。本宿主不走 FML 的服务器列表协议；
 * 声明一个「编码完了」的空方法会让调用方以为发出去的是对的字节。
 */
public class ServerStatusPing {

    /** 上游 {@code CODEC}：按 {@code fmlNetworkVersion}/{@code channels}/{@code mods}/{@code truncated} 编解码。 */
    public static final com.mojang.serialization.Codec<ServerStatusPing> CODEC =
            com.mojang.serialization.codecs.RecordCodecBuilder.create(instance -> instance.group(
                    com.mojang.serialization.Codec.INT.fieldOf("fmlNetworkVersion")
                            .forGetter(ServerStatusPing::getFMLNetworkVersion),
                    ChannelData.CODEC.listOf().optionalFieldOf("channels", java.util.List.of())
                            .forGetter(ping -> java.util.List.copyOf(ping.channels.values())),
                    ModInfo.CODEC.listOf().optionalFieldOf("mods", java.util.List.of())
                            .forGetter(ping -> ping.mods.entrySet().stream()
                                    .map(e -> new ModInfo(e.getKey(), e.getValue()))
                                    .collect(java.util.stream.Collectors.toList())),
                    com.mojang.serialization.Codec.BOOL.optionalFieldOf("truncated", false)
                            .forGetter(ServerStatusPing::isTruncated))
                    .apply(instance, (fmlVer, channels, mods, truncated) -> new ServerStatusPing(
                            channels.stream().collect(java.util.stream.Collectors.toMap(ChannelData::res, c -> c)),
                            mods.stream().collect(java.util.stream.Collectors.toMap(ModInfo::modId, ModInfo::modmarker)),
                            fmlVer, truncated)));

    private final Map<class_2960, ChannelData> channels;

    private final Map<String, String> mods;

    private final int fmlNetworkVersion;

    private final boolean truncated;

    public ServerStatusPing() {
        this(Map.of(), Map.of(), 0, false);
    }

    public ServerStatusPing(Map<class_2960, ChannelData> channels, Map<String, String> mods, int fmlNetworkVersion,
            boolean truncated) {
        this.channels = channels == null ? Map.of() : Map.copyOf(channels);
        this.mods = mods == null ? Map.copyOf(Map.<String, String>of()) : Map.copyOf(mods);
        this.fmlNetworkVersion = fmlNetworkVersion;
        this.truncated = truncated;
    }

    public Map<class_2960, ChannelData> channels() {
        return channels;
    }

    public Map<String, String> mods() {
        return mods;
    }

    public Map<class_2960, ChannelData> getRemoteChannels() {
        return channels;
    }

    public Map<String, String> getRemoteModData() {
        return mods;
    }

    public int getFMLNetworkVersion() {
        return fmlNetworkVersion;
    }

    public int fmlNetworkVer() {
        return fmlNetworkVersion;
    }

    public boolean isTruncated() {
        return truncated;
    }

    public boolean truncated() {
        return truncated;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ServerStatusPing that
                && that.fmlNetworkVersion == fmlNetworkVersion
                && that.truncated == truncated
                && that.channels.equals(channels)
                && that.mods.equals(mods);
    }

    @Override
    public int hashCode() {
        return ((channels.hashCode() * 31 + mods.hashCode()) * 31 + fmlNetworkVersion) * 31 + (truncated ? 1 : 0);
    }

    /** 上游 {@code toBuf}：把这份信息按 FML 的服务器列表二进制格式写进 ByteBuf（与 {@code deserializeOptimized} 对偶）。 */
    public io.netty.buffer.ByteBuf toBuf() {
        boolean reachedSizeLimit = false;
        net.minecraft.class_2540 buf = new net.minecraft.class_2540(io.netty.buffer.Unpooled.buffer());
        buf.writeBoolean(false);
        buf.writeShort(this.mods.size());
        int writtenCount = 0;
        java.util.HashMap<String, java.util.List<java.util.Map.Entry<class_2960, ChannelData>>> channelsByMod =
                new java.util.HashMap<>();
        for (java.util.Map.Entry<class_2960, ChannelData> channel : this.channels.entrySet()) {
            String namespace = channel.getKey().method_12836();
            channelsByMod.computeIfAbsent(namespace, k -> new java.util.ArrayList<>()).add(channel);
        }
        for (java.util.Map.Entry<String, String> modEntry : this.mods.entrySet()) {
            boolean isIgnoreServerOnly = modEntry.getValue().equals(NetworkConstants.IGNORESERVERONLY);
            java.util.List<java.util.Map.Entry<class_2960, ChannelData>> channelsForMod =
                    channelsByMod.getOrDefault(modEntry.getKey(), java.util.List.of());
            int channelSizeAndVersionFlag = channelsForMod.size() << 1;
            if (isIgnoreServerOnly) {
                channelSizeAndVersionFlag |= 1;
            }
            buf.method_10804(channelSizeAndVersionFlag);
            buf.method_10814(modEntry.getKey());
            if (!isIgnoreServerOnly) {
                buf.method_10814(modEntry.getValue());
            }
            for (java.util.Map.Entry<class_2960, ChannelData> entry : channelsForMod) {
                buf.method_10814(entry.getKey().method_12832());
                buf.method_10814(entry.getValue().version());
                buf.writeBoolean(entry.getValue().required());
            }
            writtenCount++;
            if (buf.readableBytes() < 60000) {
                continue;
            }
            reachedSizeLimit = true;
            break;
        }
        if (!reachedSizeLimit) {
            java.util.List<java.util.Map.Entry<class_2960, ChannelData>> nonModChannels =
                    this.channels.entrySet().stream()
                            .filter(c -> !this.mods.containsKey(c.getKey().method_12836()))
                            .collect(java.util.stream.Collectors.toList());
            buf.method_10804(nonModChannels.size());
            for (java.util.Map.Entry<class_2960, ChannelData> entry : nonModChannels) {
                buf.method_10812(entry.getKey());
                buf.method_10814(entry.getValue().version());
                buf.writeBoolean(entry.getValue().required());
            }
        } else {
            buf.setShort(1, writtenCount);
            buf.method_10804(0);
        }
        buf.setBoolean(0, reachedSizeLimit);
        return buf;
    }

    @Override
    public final String toString() {
        return "ServerStatusPing[channels=" + channels.size() + ", mods=" + mods.size()
                + ", fmlNetworkVersion=" + fmlNetworkVersion + ", truncated=" + truncated + "]";
    }

    /**
     * 上游的通道数据：资源位置 + 版本串 + 是否必需。
     *
     * <p>上游是 {@code extends java.lang.Record} 的 record，组件 {@code (ResourceLocation res, String version,
     * boolean required)}。这里改成同组件 record：成员描述符逐条不变（{@code equals}/{@code hashCode}/{@code toString}
     * 由 record 生成，语义与原来的按 res+version+required 比对一致），只把 {@code extends java.lang.Record}
     * 这一维补齐——模组按 {@code Record} 处理这条通道数据时才不会落空。
     */
    public record ChannelData(class_2960 res, String version, boolean required) {

        /** 上游 {@code ChannelData.CODEC}：{@code res}/{@code version}/{@code required} 三个键。 */
        public static final com.mojang.serialization.Codec<ChannelData> CODEC =
                com.mojang.serialization.codecs.RecordCodecBuilder.create(instance -> instance.group(
                        class_2960.field_25139.fieldOf("res").forGetter(ChannelData::res),
                        com.mojang.serialization.Codec.STRING.fieldOf("version").forGetter(ChannelData::version),
                        com.mojang.serialization.Codec.BOOL.fieldOf("required").forGetter(ChannelData::required))
                        .apply(instance, ChannelData::new));

        public ChannelData {
            if (res == null) {
                throw new IllegalArgumentException("通道的资源位置不得为空：没有它这条通道无从标识");
            }
        }
            // region forge1211gen2 net/minecraftforge/network/ServerStatusPing$ChannelData
        public ChannelData(net.minecraft.class_2960 a0, int a1, boolean a2) {
            this(a0, java.lang.String.valueOf(a1), a2);
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.network.ServerStatusPing.ChannelData#<init>(Lnet/minecraft/class_2960;IZ)V");
        }
        // endregion forge1211gen2
    }

    /**
     * 上游 {@code ServerStatusPing.ModInfo}（record）：{@code modId} + {@code modmarker}（模组版本标记）。
     * 纯数据 + 一个 {@code CODEC}（键名 {@code modId}/{@code modmarker}，与上游字节一致）。
     */
    public record ModInfo(String modId, String modmarker) {

        public static final com.mojang.serialization.Codec<ModInfo> CODEC =
                com.mojang.serialization.codecs.RecordCodecBuilder.create(instance -> instance.group(
                        com.mojang.serialization.Codec.STRING.fieldOf("modId").forGetter(ModInfo::modId),
                        com.mojang.serialization.Codec.STRING.fieldOf("modmarker").forGetter(ModInfo::modmarker))
                        .apply(instance, ModInfo::new));
    }
}
