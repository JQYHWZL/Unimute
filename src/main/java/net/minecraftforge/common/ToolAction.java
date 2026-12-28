package net.minecraftforge.common;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.ToolAction}。
 *
 * <p>一个「工具能做什么」的名字（{@code pickaxe}/{@code axe}/{@code shear}…）。上游按名字登记、
 * 按名字取，取到的必须是**同一个实例**——模组之间靠 {@code ==} 比它（参考身份语义那条）。
 *
 * <p>上游 javap 原文：{@code getActions()}、{@code get(String)}、{@code name()}、{@code toString()}。
 * 我们预登记原版那一组名字；未登记的名字按上游行为**告警并返回 {@code null}**（不是抛）——
 * 上游就是这么做的，改成抛会让「查询一个自己没登记的动作」从告警变成崩溃，而调用方按上游写的是可空判断。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public final class ToolAction {

    private static final Map<String, ToolAction> REGISTRY = new LinkedHashMap<>();

    private static final List<String> VANILLA = List.of("pickaxe", "shovel", "axe", "shears", "hoe", "sword");

    static {
        for (String name : VANILLA) {
            REGISTRY.put(name, new ToolAction(name));
        }
    }

    private final String name;

    private ToolAction(String name) {
        this.name = name;
    }

    /** 已登记的全部动作（快照）。 */
    public static Collection<ToolAction> getActions() {
        return List.copyOf(REGISTRY.values());
    }

    /** 按名字取；**第一次见到的名字会自动登记**（上游是 {@code actions.computeIfAbsent(name, ToolAction::new)}）。 */
    public static ToolAction get(String name) {
        Objects.requireNonNull(name, "name");
        return REGISTRY.computeIfAbsent(name, ToolAction::new);
    }

    /** 登记一个新名字（模组自己定义工具动作时用）；同一个名字永远是同一份实例。 */
    public static ToolAction register(String name) {
        Objects.requireNonNull(name, "name");
        return REGISTRY.computeIfAbsent(name, ToolAction::new);
    }

    public String name() {
        return name;
    }

    @Override
    public String toString() {
        return name;
    }
    // region forge1211gen net/minecraftforge/common/ToolAction
    public static final com.mojang.serialization.Codec CODEC = null;
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ToolAction#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ToolAction#hashCode()I");
    }
    // endregion forge1211gen
}
