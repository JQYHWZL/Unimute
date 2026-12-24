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
