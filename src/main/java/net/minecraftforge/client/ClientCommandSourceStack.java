package net.minecraftforge.client;

import dev.unimute.failure.HostCodes;
import java.util.Collection;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.class_1297;
import net.minecraft.class_161;
import net.minecraft.class_1657;
import net.minecraft.class_1863;
import net.minecraft.class_1937;
import net.minecraft.class_2165;
import net.minecraft.class_2168;
import net.minecraft.class_241;
import net.minecraft.class_243;
import net.minecraft.class_2561;
import net.minecraft.class_269;
import net.minecraft.class_2960;
import net.minecraft.class_310;
import net.minecraft.class_5321;
import net.minecraft.class_5455;
import net.minecraft.class_634;
import net.minecraft.class_3218;
import net.minecraft.class_638;
import net.minecraft.server.MinecraftServer;

/**
 * 让 {@code CommandSourceStack} 在客户端也能跑的那层覆写（对标 Forge 1.20.1 / 47.4.28 的
 * {@code net.minecraftforge.client.ClientCommandSourceStack}）。
 *
 * <p>上游：构造器把 {@code ServerLevel} 与 {@code MinecraftServer} 都传 {@code null}（客户端没有这两个），
 * 再把「发消息 / 取队伍 / 取等级 / 取配方 / 取成就」这些方法全部改到客户端对象上。
 *
 * <p><b>已实现</b>：构造器、{@code sendSuccess}（{@code m_288197_}，语料在方法体里调用它）、
 * {@code getUnsidedLevel()}/{@code getScoreboard()}/{@code getRecipeManager()}（都取客户端 level 上的同一份对象），
 * 以及 {@code getLevel()}/{@code getServer()}（客户端没有，回 {@code null}——上游同样如此）。
 *
 * <p><b>未实现</b>：{@code getAdvancement}、{@code getOnlinePlayerNames}/{@code getTeamNames}/
 * {@code getAvailableSoundEvents}/{@code getSelectedEntities}/{@code registryAccess}。
 * 它们上游从客户端 level 现取集合，每条都要再核三到四个成员名；语料从未调用（{@code phase=-}），
 * 所以这里不写「看起来像实现」的猜测。缺失的表现是 {@code NoSuchMethodError}——指向我们没做，
 * 而不是一个假值。{@code getAdvancement} 例外：它显式抛，因为回 {@code null} 会让
 * 「这个成就存在」与「我们查不到」变成同一个结果。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ClientCommandSourceStack extends class_2168 {

    public ClientCommandSourceStack(class_2165 source, class_243 position, class_241 rotation, int permission,
            String plainTextName, class_2561 displayName, class_1297 executing) {
        super(source, position, rotation, (class_3218) null, permission, plainTextName, displayName,
                (MinecraftServer) null, executing);
    }

    /** 上游：{@code Minecraft.player.displayClientMessage(message.get(), false)}——不走服务端的管理员列表。 */
    @Override
    public void method_9226(Supplier<class_2561> message, boolean sendToAdmins) {
        class_310 client = class_310.method_1551();
        if (client.field_1724 != null) {
            ((class_1657) client.field_1724).method_7353(message.get(), false);
        }
    }

    /** 上游：客户端 level（原版 {@code getLevel()} 要 {@code ServerLevel}）。 */
    public class_1937 getUnsidedLevel() {
        return class_310.method_1551().field_1687;
    }

    /** 上游：{@code Minecraft.level.getScoreboard()}。 */
    public class_269 getScoreboard() {
        class_638 level = class_310.method_1551().field_1687;
        return level == null ? null : level.method_8428();
    }

    /** 上游：{@code Minecraft.level.getRecipeManager()}。 */
    public class_1863 getRecipeManager() {
        class_638 level = class_310.method_1551().field_1687;
        return level == null ? null : level.method_8433();
    }

    /** 上游 {@code m_5983_}：{@code Minecraft.level.getScoreboard().getPlayerTeams()}，客户端队伍名集合。 */
    @Override
    public Collection<String> method_9267() {
        return class_310.method_1551().field_1687.method_8428().method_1196();
    }

    /** 上游 {@code m_5982_}：{@code Minecraft.getConnection().getOnlinePlayers()} 逐个取 {@code getProfile().getName()}。 */
    @Override
    public Collection<String> method_9262() {
        return class_310.method_1551().method_1562().method_2880().stream()
                .map(player -> player.method_2966().getName())
                .collect(Collectors.toList());
    }

    /** 上游 {@code m_6860_}：客户端配方表里的配方 id（{@code getRecipeManager().getRecipeIds()}）。 */
    @Override
    public Stream<class_2960> method_9273() {
        return class_310.method_1551().method_1562().method_2877().method_8127();
    }

    /** 上游 {@code m_6553_}：客户端连接里的维度键集合。 */
    @Override
    public Set<class_5321<class_1937>> method_29310() {
        return class_310.method_1551().method_1562().method_29356();
    }

    /** 上游 {@code m_5894_}：客户端连接的 {@code RegistryAccess}。 */
    @Override
    public class_5455 method_30497() {
        return class_310.method_1551().method_1562().method_29091();
    }

    /**
     * 上游：{@code Minecraft.getConnection().getAdvancements().getAdvancement(id)}。
     *
     * <p>未实现（语料 {@code phase=-}）：{@code ClientAdvancements} 那条链的成员名本仓没核过。
     * 这里响亮失败而不是回 {@code null}——回 null 会让「这个成就存在」与「我们查不到」变成同一个结果。
     */
    public class_161 getAdvancement(class_2960 id) {
        throw new UnsupportedOperationException(
                HostCodes.CLIENT_COMMAND_SOURCE_UNIMPLEMENTED + ": ClientCommandSourceStack#getAdvancement(" + id
                        + ") —— 需要 ClientAdvancements 那条链，本仓未核过其成员名，不返回 null 冒充「查不到」");
    }

    /** 上游：客户端没有 {@code ServerLevel}，回 {@code null}。 */
    @Override
    public class_3218 method_9225() {
        return null;
    }

    /** 上游：客户端没有 {@code MinecraftServer}，回 {@code null}。 */
    @Override
    public MinecraftServer method_9211() {
        return null;
    }
    // ---- 上游公开面补齐（UNIM-393，未实现：调用即抛 SHIM_MEMBER_UNIMPLEMENTED）----

    /** 上游成员 {@code m_288197_(Ljava/util/function/Supplier;Z)V}；未实现，调用即抛。 */
    public void m_288197_(java.util.function.Supplier a0, boolean a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ClientCommandSourceStack member=m_288197_ capability=stub");
    }

    /** 上游成员 {@code m_5983_()Ljava/util/Collection;}；未实现，调用即抛。 */
    public java.util.Collection m_5983_() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ClientCommandSourceStack member=m_5983_ capability=stub");
    }

    /** 上游成员 {@code m_5982_()Ljava/util/Collection;}；未实现，调用即抛。 */
    public java.util.Collection m_5982_() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ClientCommandSourceStack member=m_5982_ capability=stub");
    }

    /** 上游成员 {@code m_6860_()Ljava/util/stream/Stream;}；未实现，调用即抛。 */
    public java.util.stream.Stream m_6860_() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ClientCommandSourceStack member=m_6860_ capability=stub");
    }

    /** 上游成员 {@code m_6553_()Ljava/util/Set;}；未实现，调用即抛。 */
    public java.util.Set m_6553_() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ClientCommandSourceStack member=m_6553_ capability=stub");
    }

    /** 上游成员 {@code m_5894_()Lnet/minecraft/core/RegistryAccess;}；未实现，调用即抛。 */
    public net.minecraft.class_5455 m_5894_() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ClientCommandSourceStack member=m_5894_ capability=stub");
    }

    /** 上游成员 {@code m_81377_()Lnet/minecraft/server/MinecraftServer;}；未实现，调用即抛。 */
    public net.minecraft.server.MinecraftServer m_81377_() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ClientCommandSourceStack member=m_81377_ capability=stub");
    }

    /** 上游成员 {@code m_81372_()Lnet/minecraft/server/level/ServerLevel;}；未实现，调用即抛。 */
    public net.minecraft.class_3218 m_81372_() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ClientCommandSourceStack member=m_81372_ capability=stub");
    }
    // region forge1211gen net/minecraftforge/client/ClientCommandSourceStack
    public java.util.Collection getAllTeams() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ClientCommandSourceStack#getAllTeams()Ljava/util/Collection;");
    }
    public java.util.Collection getOnlinePlayerNames() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ClientCommandSourceStack#getOnlinePlayerNames()Ljava/util/Collection;");
    }
    public java.util.stream.Stream getRecipeNames() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ClientCommandSourceStack#getRecipeNames()Ljava/util/stream/Stream;");
    }
    public net.minecraft.server.MinecraftServer getServer() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ClientCommandSourceStack#getServer()Lnet/minecraft/server/MinecraftServer;");
    }
    public java.util.Set levels() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ClientCommandSourceStack#levels()Ljava/util/Set;");
    }
    public net.minecraft.class_5455 registryAccess() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ClientCommandSourceStack#registryAccess()Lnet/minecraft/class_5455;");
    }
    public void sendSuccess(java.util.function.Supplier a0, boolean a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ClientCommandSourceStack#sendSuccess(Ljava/util/function/Supplier;Z)V");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/client/ClientCommandSourceStack
    public net.minecraft.class_3218 getLevel() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ClientCommandSourceStack#getLevel()Lnet/minecraft/class_3218;");
    }
    // endregion forge1211gen2
}
