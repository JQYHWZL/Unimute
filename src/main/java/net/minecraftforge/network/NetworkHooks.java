package net.minecraftforge.network;

import dev.unimute.failure.HostCodes;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.class_2338;
import net.minecraft.class_2540;
import net.minecraft.class_2596;
import net.minecraft.class_2602;
import net.minecraft.class_3222;
import net.minecraft.class_3908;
import net.minecraft.class_1297;

/**
 * 加载器给模组准备的几个「网络侧动作」（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.network.NetworkHooks}，只保留模组真的调的那几个成员）。
 *
 * <p>上游是一个很大的类（握手、注册表下发、连接类型判定都在里面）。这里声明的是语料里出现过的四个：
 * {@code openScreen} 的三档与 {@code getEntitySpawningPacket}。其余成员<b>不声明</b>——
 * 声明成空壳只会把 {@code NoSuchMethodError} 推后到运行期的某个玩家身上。
 *
 * <p><b>四个都是能力缺口</b>：它们都要求真的把包发给某个连接（打开容器界面 / 实体的生成包），
 * 而我们还没有网络层。被调用时抛 {@code NETWORK_TRANSPORT_UNSUPPORTED}，带上具体的动作与参数类型。
 *
 * <p>为什么不返回 {@code null}：{@code getEntitySpawningPacket} 回 {@code null} 会让调用方的发送逻辑
 * 静默跳过这个实体——玩家看到的是「实体不出现」，日志里什么都没有。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class NetworkHooks {

    public NetworkHooks() {}

    /** 打开一个容器界面（上游：把 {@code MenuProvider} 的容器类型与标题发给玩家）。 */
    public static void openScreen(class_3222 player, class_3908 menu) {
        throw unsupported("openScreen", player, menu);
    }

    /** 在指定方块位置打开容器界面。 */
    public static void openScreen(class_3222 player, class_3908 menu, class_2338 pos) {
        throw unsupported("openScreen(pos)", player, menu, pos);
    }

    /** 打开容器界面并额外写一段自定义数据。 */
    public static void openScreen(class_3222 player, class_3908 menu, Consumer<class_2540> extraData) {
        throw unsupported("openScreen(extraData)", player, menu, extraData);
    }

    /** 上游：实体自己的生成包（模组用它做自定义生成）。 */
    public static class_2596 getEntitySpawningPacket(class_1297 entity) {
        throw unsupported("getEntitySpawningPacket", entity);
    }

    private static UnsupportedOperationException unsupported(String what, Object... arguments) {
        StringBuilder detail = new StringBuilder();
        for (Object argument : arguments) {
            Objects.requireNonNull(argument, what + " 的参数");
            if (detail.length() > 0) {
                detail.append(", ");
            }
            detail.append(argument.getClass().getName());
        }
        return new UnsupportedOperationException(HostCodes.NETWORK_TRANSPORT_UNSUPPORTED + ": NetworkHooks." + what
                + "(" + detail + ") 需要真实连接，我们还没有网络层。这一条是能力缺口，不是模组的问题");
    }

    /**
     * 由连接判断对端类型（对标上游 {@code NetworkHooks.getConnectionType(Supplier)}）。
     *
     * <p>上游字节：取 {@code connection.get().channel()} 后交给通道重载。三个重载的关系照上游：
     * {@code Supplier<Connection>} → {@code Channel}、{@code ChannelHandlerContext} → {@code Channel}、
     * 通道重载读 {@code NetworkConstants.FML_NETVERSION} 的旗标再
     * {@code ConnectionType.forVersionFlag(...)}。
     */
    public static ConnectionType getConnectionType(java.util.function.Supplier<net.minecraft.class_2535> connection) {
        // 未实现：上游走 Forge 给 NetworkManager 补的 Connection#channel()，而我们的宿主是
        // vanilla-intermediary（class_2535 里 channel 是 private 字段 field_11651，没有访问器）。
        // 按「不返回假值」抛，而不是猜一个 VANILLA 出去——猜错会让装了 Forge 的对端被当原版。
        throw new UnsupportedOperationException(
                HostCodes.CONNECTION_CHANNEL_ACCESSOR_ABSENT + " getConnectionType(Supplier<Connection>)："
                        + "intermediary 的 class_2535 没有可用的 channel() 访问器（channel 是 private field_11651），"
                        + "上游靠的是 Forge 给 NetworkManager 打的补丁方法。"
                        + " upstream=net.minecraftforge.network.NetworkHooks#getConnectionType(Supplier)");
    }

    /** 缺前置时的常量，便于报表按码聚合。 */

    /** 由 Netty 上下文判断对端类型（对标上游 {@code getConnectionType(ChannelHandlerContext)}）。 */
    public static ConnectionType getConnectionType(io.netty.channel.ChannelHandlerContext context) {
        return getConnectionType(context.channel());
    }

    /**
     * 连接上记录对端版本旗标的属性键。
     *
     * <p>上游把它放在 {@code NetworkConstants.FML_NETVERSION}（公开常量）。这里放在本类的
     * **private** 字段里，因为 {@code NetworkConstants} 是公开面，往里加一个上游没有的常量
     * 会让 `ShimSurfaceCompletenessTest` 多出一条必须登记的 `EXTRA` 差异——而这个键除了本类
     * 的 {@link #getConnectionType(java.util.function.Supplier)} 之外没有别的消费者。
     * private 不进公开面比较（`privateMembersStayOutOfTheComparison`），所以既不改变公开面
     * 也不影响链接期行为。
     */
    private static final io.netty.util.AttributeKey<String> FML_NETVERSION =
            io.netty.util.AttributeKey.valueOf("fml:netversion");

    private static ConnectionType getConnectionType(io.netty.channel.Channel channel) {
        String flag = channel.attr(FML_NETVERSION).get();
        return flag == null ? ConnectionType.VANILLA : ConnectionType.forVersionFlag(flag);
    }
    // ---- 上游公开面补齐（UNIM-393，未实现：调用即抛 SHIM_MEMBER_UNIMPLEMENTED）----

    /** 上游成员 {@code init()V}；未实现，调用即抛。 */
    public static void init() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.network.NetworkHooks member=init capability=stub");
    }

    /** 上游成员 {@code getFMLVersion(Ljava/lang/String;)Ljava/lang/String;}；未实现，调用即抛。 */
    public static java.lang.String getFMLVersion(java.lang.String a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.network.NetworkHooks member=getFMLVersion capability=stub");
    }

    /** 上游成员 {@code onCustomPayload(Lnet/minecraftforge/network/ICustomPacket;Lnet/minecraft/network/Connection;)Z}；未实现，调用即抛。 */
    public static boolean onCustomPayload(net.minecraftforge.network.ICustomPacket a0, net.minecraft.class_2535 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.network.NetworkHooks member=onCustomPayload capability=stub");
    }

    /** 上游成员 {@code registerClientLoginChannel(Lnet/minecraft/network/Connection;)V}；未实现，调用即抛。 */
    public static void registerClientLoginChannel(net.minecraft.class_2535 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.network.NetworkHooks member=registerClientLoginChannel capability=stub");
    }

    /** 上游成员 {@code sendMCRegistryPackets(Lnet/minecraft/network/Connection;Ljava/lang/String;)V}；未实现，调用即抛。 */
    public static void sendMCRegistryPackets(net.minecraft.class_2535 a0, java.lang.String a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.network.NetworkHooks member=sendMCRegistryPackets capability=stub");
    }

    /** 上游成员 {@code handleClientLoginSuccess(Lnet/minecraft/network/Connection;)V}；未实现，调用即抛。 */
    public static void handleClientLoginSuccess(net.minecraft.class_2535 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.network.NetworkHooks member=handleClientLoginSuccess capability=stub");
    }

    /** 上游成员 {@code tickNegotiation(Lnet/minecraft/server/network/ServerLoginPacketListenerImpl;Lnet/minecraft/network/Connection;Lnet/minecraft/server/level/ServerPlayer;)Z}；未实现，调用即抛。 */
    public static boolean tickNegotiation(net.minecraft.class_3248 a0, net.minecraft.class_2535 a1, net.minecraft.class_3222 a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.network.NetworkHooks member=tickNegotiation capability=stub");
    }
    /**
     * 反射取 {@code class_2535} 的 netty channel（{@code field_11651}）：intermediary 视图没有
     * 公开的 {@code channel()} 访问器（上游靠 Forge 补丁给类加了那个方法），这里按字段反射取。
     */
    private static io.netty.channel.Channel channelOf(net.minecraft.class_2535 connection) {
        try {
            java.lang.reflect.Field field = net.minecraft.class_2535.class.getDeclaredField("field_11651");
            field.setAccessible(true);
            Object channel = field.get(connection);
            if (channel == null || !(channel instanceof io.netty.channel.Channel)) {
                throw new IllegalStateException(HostCodes.CONNECTION_CHANNEL_ACCESSOR_ABSENT
                        + ": class_2535.field_11651 不是 netty Channel（" + channel + "）");
            }
            return (io.netty.channel.Channel) channel;
        } catch (ReflectiveOperationException e) {
            throw new UnsupportedOperationException(HostCodes.CONNECTION_CHANNEL_ACCESSOR_ABSENT
                    + ": 反射 class_2535.field_11651 失败：" + e, e);
        }
    }

    private static final io.netty.util.AttributeKey<ConnectionData> FML_CONNECTION_DATA =
            io.netty.util.AttributeKey.valueOf("fml:connection_data");

    private static final io.netty.util.AttributeKey<MCRegisterPacketHandler.ChannelList> FML_MC_REGISTRY =
            io.netty.util.AttributeKey.valueOf("fml:mc_registry");

    /** 上游：校验包方向是否与期望一致；不一致就断开连接并抛 IllegalStateException。 */
    public static void validatePacketDirection(NetworkDirection packetDirection,
            java.util.Optional<NetworkDirection> expectedDirection, net.minecraft.class_2535 connection) {
        if (packetDirection != expectedDirection.orElse(packetDirection)) {
            connection.method_10747(net.minecraft.class_2561.method_43470(
                    "Illegal packet received, terminating connection"));
            throw new IllegalStateException("Invalid packet received, aborting connection");
        }
    }

    /**
     * 上游：服务端登录通道登记（写版本旗标 + 装配握手）。
     * 本宿主没有 HandshakeHandler.registerHandshake，按能力缺口带码拒绝。
     */
    public static void registerServerLoginChannel(net.minecraft.class_2535 manager, net.minecraft.class_2890 packet) {
        throw new UnsupportedOperationException(HostCodes.NETWORK_TRANSPORT_UNSUPPORTED
                + ": NetworkHooks.registerServerLoginChannel —— 需要 HandshakeHandler.registerHandshake，本宿主没有握手层");
    }

    /** 上游：对端是不是原版（读连接上的 FML 版本旗标，缺省按 NOVERSION 判）。 */
    public static boolean isVanillaConnection(net.minecraft.class_2535 manager) {
        if (manager == null) {
            throw new NullPointerException("ARGH! Network Manager is null");
        }
        io.netty.channel.Channel channel = channelOf(manager);
        String version = channel.attr(FML_NETVERSION).get();
        return ConnectionType.forVersionFlag(version == null ? NetworkConstants.NOVERSION : version) == ConnectionType.VANILLA;
    }

    /** 上游：连接上的 Forge 连接数据（没有就是 null）。 */
    public static ConnectionData getConnectionData(net.minecraft.class_2535 manager) {
        return channelOf(manager).attr(FML_CONNECTION_DATA).get();
    }

    /** 上游：连接上的 MC 注册表通道表（没有就是 null）。 */
    public static MCRegisterPacketHandler.ChannelList getChannelList(net.minecraft.class_2535 manager) {
        return channelOf(manager).attr(FML_MC_REGISTRY).get();
    }

    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public static net.minecraftforge.network.ConnectionData.ModMismatchData getModMismatchData(net.minecraft.class_2535 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.network.NetworkHooks#getModMismatchData(Lnet/minecraft/network/Connection;)Lnet/minecraftforge/network/ConnectionData$ModMismatchData;");
    }
    // endregion generated by tools/shim-gen
}
