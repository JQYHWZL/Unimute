/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/mixin/transformer/ext/Extensions.java
 *
 * 本文件原样抄入后内部化。改动：
 *   ① 按上游实现 {@code implements IExtensionRegistry}，补 {@code getExtension(Class)}、{@code getSyntheticClassRegistry()}、
 *      {@code preApply}/{@code postApply}（原垫片只在自己身上有 add/getExtensions/select，接口对不上）；
 *   ② 上游的 {@code masterList}/{@code extensionMap} 两张表在本文件里合成「一张有序表 + 一张按类索引」，
 *      与上游语义相同（登记顺序 = 遍历顺序，按类查走索引）；
 *   ③ 上游 {@code syntheticClassRegistry} 来自宿主服务；我们用一张**空登记表**而不是 null，语义是「本次加载没有
 *      由服务提供的合成类」——上游在服务不提供时同样是空表行为。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.mixin.transformer.ext;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.service.ISyntheticClassInfo;
import org.spongepowered.asm.service.ISyntheticClassRegistry;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.transformer.ext.Extensions}：扩展点的登记表。
 *
 * <p>本类是我们运行期**真的在用**的那一张表（{@code MixinEnvironment#getActiveTransformer().getExtensions()} 返回的就是它）：
 * 模组挂进来的扩展真的进表、{@code select(environment)} 真的按 {@code checkActive} 重算 active 子集、
 * {@code getExtension(Class)} 真的按类查到同一个实例。
 *
 * <p><b>与上游的一处行为差</b>：{@link #export} 上游把类写进调试导出目录；我们不复刻这套导出，调用时带码抛
 * （{@code SHIM_MEMBER_UNIMPLEMENTED}）。这一条不是静默：抛的是明确的能力缺口，属我方债。
 */
public final class Extensions implements IExtensionRegistry {

    private final Map<Class<? extends IExtension>, IExtension> byType = new LinkedHashMap<>();

    private final List<IExtension> extensions = new ArrayList<>();

    private final Map<Class<? extends IClassGenerator>, IClassGenerator> generatorsByType = new LinkedHashMap<>();

    private final List<IClassGenerator> generators = new ArrayList<>();

    private final ISyntheticClassRegistry syntheticClassRegistry = name -> null;

    private List<IExtension> activeExtensions = new ArrayList<>();

    /** 上游: 登记一个扩展（登记的同一类只留第一个，与上游 {@code extensionMap.putIfAbsent} 同义）。 */
    public void add(IExtension extension) {
        java.util.Objects.requireNonNull(extension, "扩展不得为空：上游按扩展的实现类登记，空对象会毁掉整张表");
        if (this.byType.putIfAbsent(extension.getClass(), extension) == null) {
            this.extensions.add(extension);
        }
    }

    /** 上游: 登记一个类生成器。 */
    public void add(IClassGenerator generator) {
        java.util.Objects.requireNonNull(generator, "生成器不得为空：上游按实现类登记，空对象会毁掉整张表");
        if (this.generatorsByType.putIfAbsent(generator.getClass(), generator) == null) {
            this.generators.add(generator);
        }
    }

    @Override
    public List<IExtension> getExtensions() {
        return List.copyOf(this.extensions);
    }

    @Override
    public List<IExtension> getActiveExtensions() {
        return List.copyOf(this.activeExtensions);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends IExtension> T getExtension(Class<? extends IExtension> extensionClass) {
        return extensionClass == null ? null : (T) this.byType.get(extensionClass);
    }

    @Override
    public ISyntheticClassRegistry getSyntheticClassRegistry() {
        return this.syntheticClassRegistry;
    }

    /** 上游: 按环境重算 active 子集（{@code IExtension#checkActive} 真的被调用）。 */
    public void select(MixinEnvironment environment) {
        List<IExtension> selected = new ArrayList<>();
        for (IExtension extension : this.extensions) {
            if (extension.checkActive(environment)) {
                selected.add(extension);
            }
        }
        this.activeExtensions = selected;
    }

    /** 上游: 变换前按 active 顺序派发。 */
    public void preApply(ITargetClassContext context) {
        for (IExtension extension : this.activeExtensions) {
            extension.preApply(context);
        }
    }

    /** 上游: 变换后按 active 顺序派发。 */
    public void postApply(ITargetClassContext context) {
        for (IExtension extension : this.activeExtensions) {
            extension.postApply(context);
        }
    }

    /** 上游: 登记的类生成器。 */
    public List<IClassGenerator> getGenerators() {
        return List.copyOf(this.generators);
    }

    /** 上游: 按类取生成器。 */
    @SuppressWarnings("unchecked")
    public <T extends IClassGenerator> T getGenerator(Class<? extends IClassGenerator> generatorClass) {
        return generatorClass == null ? null : (T) this.generatorsByType.get(generatorClass);
    }

    /** 上游: 导出到磁盘。未实现——见类注释（这条是能力缺口，带码抛）。 */
    public void export(MixinEnvironment environment, String name, boolean force, ClassNode classNode) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " unimute 垫片未实现 Extensions#export：上游把类写进 mixin 的调试导出目录，我们不复刻这套导出；"
                + "这是加载器的能力缺口（我方债），不是模组写错");
    }

    /** 上游的 {@code SyntheticClassRegistry} 为空时，{@code findSyntheticClass} 恒返回 null；这里同义。 */
    static ISyntheticClassInfo absentSyntheticClass(String name) {
        return null;
    }
    // region generated by tools/shim-gen from org.spongepowered:mixin:0.8.5 sha256=ca15a907e4d1f6b38cefed51d7df96a83347dcfb0bc8ced53111519e991d887d；不要手改，改请改生成器
    public Extensions(org.spongepowered.asm.service.ISyntheticClassRegistry a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.transformer.ext.Extensions#<init>(Lorg/spongepowered/asm/service/ISyntheticClassRegistry;)V");
    }
    // endregion generated by tools/shim-gen
}
