/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/service/MixinService.java
 *
 * 本文件原样抄入后内部化。上游的入口面（{@code getService()} / {@code getGlobalPropertyService()} / {@code boot()}）
 * 与「先缓冲日志、服务起来后冲刷」的形态保留；内部化改造的是**服务从哪来**：
 *   上游 new ServiceLoader 找 IMixinServiceBootstrap → bootstrap 该服务 → ServiceLoader 找 IMixinService
 *   我们  直接持有唯一的 {@link UnimuteMixinService}（本宿主只有一个服务；服务发现对我们的运行期没有意义）
 * 属性服务同理：上游由发现到的服务提供，我们用自己的 {@link PropertyStore}。
 * 这一步换来的是「这条入口不再是空壳」：模组调它拿到的是能真答话的对象。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见文件头含许可原文的 org/spongepowered/asm/service/IMixinService.java。
 */
package org.spongepowered.asm.service;

import java.util.ArrayList;
import java.util.List;
import org.spongepowered.asm.logging.ILogger;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.service.MixinService}：服务入口。
 *
 * <h2>语料证据</h2>
 *
 * <p>9 个制品调 {@code getService()}，4 个制品调 {@code getGlobalPropertyService()}。原垫片这两条都抛
 * {@code UnsupportedOperationException}（理由是没有混入服务发现）——但「没有发现机制」不等于「没有服务」：
 * 我们的宿主本来就有类加载、字节读取、侧别与日志，这些正是这个接口要的东西。
 *
 * <h2>内部化点</h2>
 *
 * <p>上游的服务由 {@code ServiceLoader} 从宿主 jar 的 {@code META-INF/services} 里发现；我们的服务是编译期
 * 唯一确定的 {@link UnimuteMixinService}。模组若想替换服务，走 {@link #install(IMixinService)}（我们的口子），
 * 而不是改 META-INF——这是我们对上游形态的改写，不是缺失。
 */
public final class MixinService {

    private static volatile IMixinService service = UnimuteMixinService.get();

    private static volatile IGlobalPropertyService propertyService = new PropertyStore();

    private MixinService() {
    }

    /** 上游: 把所有服务提前起来。我们的服务是常量实例，这条只需保证类已初始化。 */
    public static void boot() {
        MixinService.init();
    }

    private static void init() {
        // 触发两个持有者的类初始化，与上游 boot() 的效果等价（上游是跑一遍 bootstrap）。
        UnimuteMixinService.get().getLogger("mixin");
    }

    /** 上游: 当前服务。恒非 null。 */
    public static IMixinService getService() {
        return service;
    }

    /** 上游: 全局属性服务。恒非 null。 */
    public static IGlobalPropertyService getGlobalPropertyService() {
        return propertyService;
    }

    /**
     * 换掉服务实现（我们的扩展口子；上游对应「换一个 IMixinServiceBootstrap」）。
     *
     * <p>传 {@code null} 恢复默认实现——恢复而不是禁用，因为 {@link #getService()} 的契约是「恒有一个服务」。
     */
    public static void install(IMixinService candidate) {
        service = candidate == null ? UnimuteMixinService.get() : candidate;
    }

    /** 换掉属性服务实现（同上）。 */
    public static void installPropertyService(IGlobalPropertyService candidate) {
        propertyService = candidate == null ? new PropertyStore() : candidate;
    }

    /** 上游的日志缓冲在这里退化成「直接打一行」：我们的服务从第一行起就是可用的。 */
    static ILogger defaultLogger() {
        return UnimuteMixinService.get().getLogger("mixin");
    }

    /** 供诊断与冒烟用：本次运行时的服务实现类名。 */
    public static List<String> describe() {
        List<String> lines = new ArrayList<>();
        lines.add("service=" + service.getClass().getName() + " name=" + service.getName());
        lines.add("propertyService=" + propertyService.getClass().getName());
        return List.copyOf(lines);
    }
    public static class LogBuffer {
        public static class LogEntry {

            LogEntry(java.lang.String a0, java.lang.Object[] a1, java.lang.Throwable a2) {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.service.MixinService$LogBuffer$LogEntry member=<init>(Ljava/lang/String;[Ljava/lang/Object;Ljava/lang/Throwable;)V capability=needs_human");
            }
        }
    }
}
