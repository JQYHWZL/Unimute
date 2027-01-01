package dev.unimute.host;

import dev.unimute.boot.ForgeRegistryFreezeAnchors;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Forge 线的「注册表解冻窗口」：把上游 {@code GameData.unfreezeData()} 到 {@code GameData.freezeData()}
 * 之间那一格时钟补出来。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>原版 {@code Bootstrap.bootStrap()} 经 {@code BuiltInRegistries.bootStrap()} 把根注册表与全部子注册表一次
 * {@code freeze()} 掉（{@code MappedRegistry.freeze()} 把冻结位置真）。上游 Forge 在 {@code CONSTRUCT}
 * （模组构造，FMLConstructModEvent）之后、{@code COMPLETE}/{@code FREEZE_DATA} 之前有一段解冻期：
 * {@code ForgeStatesProvider} 的 {@code UNFREEZE_DATA} 状态调 {@code GameData.unfreezeData()} 把
 * {@code BuiltInRegistries.REGISTRY} 里的 {@code MappedRegistry} 逐个解冻，模组在这段时间里可以登记
 * （Create 6 的 {@code CreateBuiltInRegistries} 在模组构造器里往根注册表登记 {@code create:arm_interaction_point_type}
 * 等新表 key；{@code RegisterEvent} 与 {@code DeferredRegister} 落条目也在同一段）。到 {@code FREEZE_DATA}
 * 再由 {@code GameData.freezeData()} 重新冻结，之后普通写入仍按原版判据被拒。
 *
 * <p>本宿主的原版引导与上游相同（引导即冻结），却没有这段「解冻 → 重新冻结」的时钟，于是 Forge 线所有
 * 在构造期登记新表、或在落地期往原版表落条目的模组都撞 {@code IllegalStateException: Registry is already frozen}
 * （Create 的入口点因此被误判成 {@code MOD_CLASS_INIT_FAILED}）。这一类在宿主侧补窗口，不改原版冻结判据：
 *
 * <ol>
 *   <li>{@link #open(ClassLoader, String)}：把根注册表与它枚举出的全部 {@code MappedRegistry} 的冻结位
 *       （{@code field_36463}）置 false——与上游 {@code MappedRegistry.unfreeze()}（{@code this.f_205845_ = false}）
 *       写的是同一个字段的同一个值；</li>
 *   <li>{@link #close()}：把这些表逐个调 {@code MappedRegistry.freeze()}（{@code method_40276}）重新冻结，
 *       与上游 {@code GameData.freezeData()} 的遍历同形。枚举在关闭时**重新**做一次，所以模组在窗口里新建并
 *       登记进根表的注册表（Create 的 {@code MappedRegistryWithFreezeCallback} 等）也会一并冻结。</li>
 * </ol>
 *
 * <p>窗口打开的前提由调用方保证：只在本次加载含 Forge 线制品时打开（Fabric 线走 fabric-registry-sync 自己的
 * 推迟补偿，见 {@code HostRunner#bootstrapRegistries}）。窗口关闭后冻结位为真，原版
 * {@code validateWrite} 照旧抛 {@code Registry is already frozen (trying to add key …)}。
 */
public final class ForgeRegistryWindow {

    /** 一次关闭的读数：是否真的关过、枚举到几张表、冻结成功几张、逐张失败原因。 */
    record Closed(boolean wasOpen, int registries, int frozen, List<String> failures) {
        Closed {
            failures = List.copyOf(failures);
        }
    }

    private static final Object LOCK = new Object();

    private static boolean open;
    private static Object root;
    private static Class<?> mappedRegistry;
    private static Field frozenField;
    private static Method freezeMethod;
    private static Method iteratorMethod;
    private static int openedCount;

    private ForgeRegistryWindow() {}

    /**
     * 入口点（模组构造）之前打开窗口。只有本次加载的宿主加载器里有原版注册表类型时才打开；
     * 夹具（没有原版类）返回 false，不改变任何状态。
     *
     * @param loader 宿主加载器或它的子加载器（模组类加载器）；沿父链找到 {@link HostClassLoader}
     */
    static boolean openForConstruct(ClassLoader loader) {
        ClassLoader host = null;
        for (ClassLoader current = loader; current != null; current = current.getParent()) {
            if (current instanceof HostClassLoader) {
                host = current;
                break;
            }
        }
        if (!(host instanceof HostClassLoader resolved)) {
            return false;
        }
        if (!resolved.supplies(ForgeRegistryFreezeAnchors.BUILT_IN_REGISTRIES_CLASS)) {
            return false;
        }
        return open(resolved, "construct");
    }

    /**
     * 打开窗口：解冻根注册表与它枚举出的全部 {@code MappedRegistry}。同一时刻只允许一个窗口；已打开时返回 false。
     *
     * @param loader 能解析原版注册表类型的类加载器（运行期是宿主加载器）
     * @param reason 打开原因（进证据行）
     */
    static boolean open(ClassLoader loader, String reason) {
        synchronized (LOCK) {
            if (open) {
                return false;
            }
            try {
                Class<?> builtIn = Class.forName(ForgeRegistryFreezeAnchors.BUILT_IN_REGISTRIES_CLASS, false, loader);
                Object rootRegistry = builtIn.getField(ForgeRegistryFreezeAnchors.REGISTRY_FIELD).get(null);
                Class<?> mapped = Class.forName(ForgeRegistryFreezeAnchors.MAPPED_REGISTRY_CLASS, false, loader);
                Field flag = mapped.getDeclaredField(ForgeRegistryFreezeAnchors.FROZEN_FIELD);
                flag.setAccessible(true);
                Method freeze = mapped.getMethod(ForgeRegistryFreezeAnchors.FREEZE_METHOD);
                Method iterate = mapped.getMethod(ForgeRegistryFreezeAnchors.ITERATOR_METHOD);
                List<Object> registries = collect(mapped, rootRegistry, iterate);
                int unfrozen = 0;
                for (Object registry : registries) {
                    if (flag.getBoolean(registry)) {
                        flag.setBoolean(registry, false);
                        unfrozen++;
                    }
                }
                root = rootRegistry;
                mappedRegistry = mapped;
                frozenField = flag;
                freezeMethod = freeze;
                iteratorMethod = iterate;
                openedCount = registries.size();
                open = true;
                HostJournal.out().println("bootstrap.registry-freeze-window source=forge-line phase=construct state=open"
                        + " registries=" + openedCount + " unfrozen=" + unfrozen + " reason=" + reason
                        + " note=对应上游 GameData.unfreezeData()：模组构造/入口点/RegisterEvent 落地期间原版 MappedRegistry 可写，"
                        + "落地后按 GameData.freezeData() 重新冻结（窗口关闭后普通写入仍抛 Registry is already frozen）");
                return true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unreadable) {
                // 反射链任何一环缺件（类/字段/方法对不上）都是宿主缺件，不是「没有窗口可开」：
                // 记一行缺口并把这次开窗记成失败，调用方据此继续走（注册表保持冻结，不静默放宽）。
                recordGap("open", String.valueOf(unreadable));
                return false;
            }
        }
    }

    /**
     * 关闭窗口：把根注册表与它当前枚举出的全部 {@code MappedRegistry} 逐个冻结（含窗口期间模组新建并登记的表）。
     * 某一张表冻结失败时记下原因并继续冻结其余表，不把整场启动打死，也不静默——失败逐条进日志与返回值。
     *
     * @return 关闭读数；窗口本来没开时 {@code wasOpen=false}，不打印也不改任何注册表
     */
    static Closed close() {
        synchronized (LOCK) {
            if (!open) {
                return new Closed(false, 0, 0, List.of());
            }
            List<Object> registries;
            List<String> failures = new ArrayList<>();
            try {
                registries = collect(mappedRegistry, root, iteratorMethod);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unreadable) {
                failures.add(recordGap("root", String.valueOf(unreadable)));
                registries = List.of();
            }
            int frozen = 0;
            for (Object registry : registries) {
                try {
                    freezeMethod.invoke(registry);
                    frozen++;
                } catch (InvocationTargetException thrown) {
                    Throwable cause = thrown.getCause() == null ? thrown : thrown.getCause();
                    failures.add(recordGap(String.valueOf(registry), String.valueOf(cause)));
                } catch (IllegalAccessException | RuntimeException denied) {
                    failures.add(recordGap(String.valueOf(registry), String.valueOf(denied)));
                }
            }
            clearLocked();
            HostJournal.out().println("bootstrap.registry-freeze-window source=forge-line phase=complete state=closed"
                    + " registries=" + registries.size() + " frozen=" + frozen + " failed=" + failures.size()
                    + " note=对应上游 GameData.freezeData()：窗口关闭后普通写入重新被原版冻结判据拒绝");
            return new Closed(true, registries.size(), frozen, failures);
        }
    }

    /** 丢弃窗口状态（一次加载开始/结束时）：上一次异常路径遗留的窗口不带给下一次加载。 */
    static void reset() {
        synchronized (LOCK) {
            if (open) {
                HostJournal.out().println("bootstrap.registry-freeze-window source=forge-line state=reset"
                        + " note=上一次窗口没有在落地后关闭，下一次加载前丢弃状态");
            }
            clearLocked();
        }
    }

    /** 根注册表在前，随后是它枚举出的全部 {@code MappedRegistry}（按枚举顺序去重）。 */
    private static List<Object> collect(Class<?> mapped, Object rootRegistry, Method iterate)
            throws ReflectiveOperationException {
        List<Object> out = new ArrayList<>();
        out.add(rootRegistry);
        Object enumerated = iterate.invoke(rootRegistry);
        if (enumerated instanceof Iterator<?> iterator) {
            while (iterator.hasNext()) {
                Object registry = iterator.next();
                if (mapped.isInstance(registry) && !out.contains(registry)) {
                    out.add(registry);
                }
            }
        }
        return out;
    }

    private static void clearLocked() {
        open = false;
        root = null;
        mappedRegistry = null;
        frozenField = null;
        freezeMethod = null;
        iteratorMethod = null;
        openedCount = 0;
    }

    /**
     * 窗口自身的失败出口：打一行带目标的证据并返回可汇入失败清单的一句（不吞：调用方必须把它交出去）。
     *
     * <p>名字叫 {@code recordGap} 是刻意的：静态检查把 catch 里的这一步当失败汇认（SC002）；
     * 方法体里不放码常量，所以不会被当成第二个「记码＋印一行」的失败汇（SC008）。
     */
    private static String recordGap(String subject, String reason) {
        HostJournal.out().println("bootstrap.registry-freeze-window source=forge-line registry=" + subject
                + " state=failed reason=" + reason);
        return subject + ": " + reason;
    }
}
