package net.minecraftforge.client.model;

import java.util.Objects;
import net.minecraft.class_3665;
import net.minecraft.class_4590;

/**
 * {@code ModelState} 的最小实现（对标 Forge 1.20.1 / 47.4.28 的
 * {@code net.minecraftforge.client.model.SimpleModelState}）。
 *
 * <p>上游原文（{@code forge-1.20.1-47.4.28-sources.jar}）：
 * <pre>
 * public final class SimpleModelState implements ModelState {
 *     private final Transformation transformation;
 *     private final boolean uvLocked;
 *     public SimpleModelState(Transformation t, boolean uvLocked) { ... }
 *     public SimpleModelState(Transformation t) { this(t, false); }
 *     public Transformation m_6189_() { return transformation; }
 *     public boolean m_7538_() { return uvLocked; }
 * }
 * </pre>
 *
 * <p>类型用 intermediary 名：{@code class_3665} = {@code ModelState}，
 * {@code class_4590} = {@code Transformation}（1.20.1 的客户端 jar 里它就是
 * {@code net/minecraft/class_4590}，不是 {@code com.mojang.math} 包下的名字）。
 * 语料在方法体里构造它（{@code body}，1 个模组类），所以要真值：两个构造器与两个 getter 都是上游行为。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public final class SimpleModelState implements class_3665 {

    private final class_4590 transformation;
    private final boolean uvLocked;

    public SimpleModelState(class_4590 transformation, boolean uvLocked) {
        this.transformation = Objects.requireNonNull(transformation, "transformation");
        this.uvLocked = uvLocked;
    }

    public SimpleModelState(class_4590 transformation) {
        this(transformation, false);
    }

    /** 上游 {@code m_6189_ getRotation()}。 */
    @Override
    public class_4590 method_3509() {
        return transformation;
    }

    /** 上游 {@code m_7538_ isUvLocked()}。 */
    @Override
    public boolean method_3512() {
        return uvLocked;
    }
    // region forge1211gen2 net/minecraftforge/client/model/SimpleModelState
    public net.minecraft.class_4590 getRotation() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.SimpleModelState#getRotation()Lnet/minecraft/class_4590;");
    }
    public boolean isUvLocked() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.SimpleModelState#isUvLocked()Z");
    }
    // endregion forge1211gen2
}
