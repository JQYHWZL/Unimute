/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/mixin/transformer/MixinTransformer.java
 *
 * 本文件是**内部化改造**的产物，不是抄入件：上游 MixinTransformer 的行为依赖它自己的
 * {@code MixinProcessor}/{@code MixinConfig}/{@code TargetClassContext} 那条状态机，把那条状态机抄进来等于
 * 在我们的运行时里再养一个 mixin 引擎（唯一主导原则不允许）。所以本文件按上游**接口语义**实现，
 * 把「变换」这一步内部化成对我们的注入管线的委派：{@link ClassTransform} 是宿主注册进来的钩子，
 * 我们的装配器（{@code dev.unimute.inject.InjectionEngine} 那条路径）可以把它接上。
 *
 * 逐成员处置（与上游 {@code IMixinTransformer} 的 9 条对应）：
 *   getExtensions            真实现：返回本运行时唯一的扩展登记表
 *   transformClassBytes      委派给已注册的 {@link ClassTransform}；没注册就是能力缺口（带码抛）
 *   transformClass(byte[])   同上
 *   transformClass(ClassNode) 同上（节点版按节点重写字节后再走同一条委派）
 *   generateClass            同上（合成类生成不是我们这条管线的形态）
 *   computeFramesForClass    同上
 *   reload                   同上
 *   audit                    真实现：对登记表做一次「谁 active」重算，与上游同义
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.mixin.transformer;

import java.util.List;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;
import org.spongepowered.asm.mixin.transformer.ext.IExtensionRegistry;

/**
 * 本运行时的 {@link IMixinTransformer} 实现：把「拿字节换字节」这一步交给我们自己的注入管线。
 *
 * <p><b>为什么不是抄上游的 MixinTransformer</b>：上游那一条的正确行为由它自己的配置状态机决定
 * （哪个 mixin 打哪个目标、按什么顺序、在哪个阶段）。抄过来而状态机是空的，结果是「调用成功但什么也没改」——
 * 那比抛更糟：模组会以为注入生效了。所以这里只在**有真实管线**时工作，管线没接上时带码抛。
 *
 * <p><b>宿主怎么接上</b>：{@link #setClassTransform(ClassTransform)}，由装配器在建立注入管线之后调用一次。
 * 接上之后 {@code transformClassBytes} 的行为与上游一致：字节进去、变换后的字节出来。
 */
public final class UnimuteMixinTransformer implements IMixinTransformer {

    /** 本次运行时唯一的实例（{@code MixinEnvironment#getActiveTransformer()} 返回它）。 */
    private static final UnimuteMixinTransformer INSTANCE = new UnimuteMixinTransformer();

    /**
     * 扩展登记表：本类持有唯一一份，模组挂进来的扩展都落在这张表上。
     *
     * <p>上游构造器是 {@code Extensions(ISyntheticClassRegistry)}；我们的垫片不需要合成类注册表，
     * 那个参数在拒绝桩里未被使用，传 {@code null}。
     */
    private final Extensions extensions = new Extensions(null);

    private volatile ClassTransform classTransform;

    private UnimuteMixinTransformer() {
    }

    public static UnimuteMixinTransformer get() {
        return INSTANCE;
    }

    /**
     * 装配期由宿主接上「逐类变换」这一步（上游由 mixin 自己的 {@code MixinTransformer} 承担）。
     *
     * @param transform 变换钩子；{@code null} 表示撤销
     */
    public static void setClassTransform(ClassTransform transform) {
        INSTANCE.classTransform = transform;
    }

    @Override
    public IExtensionRegistry getExtensions() {
        return this.extensions;
    }

    /**
     * 同上，但返回本运行时的具体类型——宿主装配器与用例用它登记扩展（{@code add} 不在上游的
     * {@link IExtensionRegistry} 面上，上游也只在具体类上给这个方法）。
     */
    public Extensions registry() {
        return this.extensions;
    }

    @Override
    public void audit(MixinEnvironment environment) {
        this.extensions.select(environment);
    }

    @Override
    public byte[] transformClassBytes(String name, String transformedName, byte[] bytes) {
        ClassTransform transform = this.classTransform;
        if (transform == null) {
            throw unimplemented("transformClassBytes",
                    "逐类变换入口没有接上：本运行时的注入在装配期成批完成"
                            + "（dev.unimute.inject.InjectionEngine#apply），不是逐类回调");
        }
        return transform.transform(name, transformedName, bytes);
    }

    @Override
    public byte[] transformClass(MixinEnvironment environment, String name, byte[] bytes) {
        return transformClassBytes(name, name, bytes);
    }

    @Override
    public boolean transformClass(MixinEnvironment environment, String name, ClassNode classNode) {
        ClassTransform transform = this.classTransform;
        if (transform == null) {
            throw unimplemented("transformClass",
                    "逐类变换入口没有接上：注入在装配期成批完成，不是逐类回调");
        }
        ClassWriter writer = new ClassWriter(0);
        classNode.accept(writer);
        byte[] before = writer.toByteArray();
        byte[] after = transform.transform(name, name, before);
        if (after == before) {
            return false;
        }
        ClassNode replacement = new ClassNode();
        new org.objectweb.asm.ClassReader(after).accept(replacement, 0);
        classNode.superName = replacement.superName;
        classNode.interfaces = replacement.interfaces;
        classNode.fields = replacement.fields;
        classNode.methods = replacement.methods;
        return true;
    }

    @Override
    public List<String> reload(String mixinClass, ClassNode classNode) {
        throw unimplemented("reload", "热重载不是本运行时的形态：类一旦装配完成就是最终形态");
    }

    @Override
    public boolean computeFramesForClass(MixinEnvironment environment, String name, ClassNode classNode) {
        throw unimplemented("computeFramesForClass", "帧计算由我们的注入管线按需完成，不对外暴露为回调");
    }

    @Override
    public byte[] generateClass(MixinEnvironment environment, String name) {
        throw unimplemented("generateClass", "合成类（accessor 等）由我们的装配期生成器产出，不走这条入口");
    }

    @Override
    public boolean generateClass(MixinEnvironment environment, String name, ClassNode classNode) {
        throw unimplemented("generateClass", "合成类由我们的装配期生成器产出，不走这条入口");
    }

    private static UnsupportedOperationException unimplemented(String member, String reason) {
        return new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " unimute 垫片未实现 IMixinTransformer#" + member + "：" + reason
                + "；这是加载器的能力缺口（我方债），不是模组写错");
    }

    /** 宿主注册的逐类变换钩子（上游由 mixin 自己的变换器承担这一步）。 */
    public interface ClassTransform {

        byte[] transform(String name, String transformedName, byte[] bytes);
    }
}
