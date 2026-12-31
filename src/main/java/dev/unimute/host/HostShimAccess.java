package dev.unimute.host;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import dev.unimute.ir.UmIr;

/**
 * 宿主侧（应用加载器里的）编排代码访问「宿主加载器独占定义的垫片」的唯一通道。
 *
 * <h2>为什么需要这一层</h2>
 *
 * <p>{@code dev.unimute.host.shims.*} 按自研分层由<b>宿主加载器</b>独占定义
 * （{@code HostClassLoader.EXCLUSIVE_PREFIXES} 含 {@code dev/unimute/host/shims/}），模组看到的是宿主那一份；
 * 而 {@code HostRunner} / {@code PendingEntrypoints} 这些编排代码住在<b>应用加载器</b>里，它们若直接写
 * {@code ForgeModContainers.reset()}，链接到的是应用加载器<b>自己定义的另一份</b>同名类（实测两份 Class 不同），
 * 于是同一个静态表裂成两半：
 *
 * <ul>
 *   <li>{@code ForgeModContainers}：宿主侧在应用副本里声明容器元数据，模组侧从宿主副本的 {@code BY_MOD_ID}
 *       查表，查到一个没声明过的新容器——{@code ModContainer.getModInfo()} 抛「模组 X 的元数据还没有声明」
 *       （embeddium 的 {@code SodiumClientMod.<init>} 直接踩中这个点）；</li>
 *   <li>{@code ExtensionPoints}：模组把扩展点登记进宿主副本，台账读应用副本，恒报
 *       {@code extension-points registered=0}——「把登记吞了」与「模组没登记」在日志里长得一样。</li>
 * </ul>
 *
 * <h2>两种形态</h2>
 *
 * <p>父加载器是 {@link HostClassLoader} 时，经它反射调用宿主那一份（这是产品两条路径：
 * {@code LoaderMain --run} 与 {@code HostLauncher}，父都是 {@code hostLoader}）；否则（单测：父是应用或平台
 * 加载器）退回直接调用——单测里只有一份类，直接调用就是它自己，行为与修复前逐字相同。
 *
 * <p>与 {@code RegistryBridge} 经 {@code requireLoader()} 反射宿主 shim 的既有做法是同一条规矩：
 * 跨这条加载器边界只递 JDK 里就有的类型（字符串、List、int），不递任何一侧加载器定义的类型。
 */
final class HostShimAccess {

    private static final String FORGE_CONTAINERS = "dev.unimute.host.shims.ForgeModContainers";

    private static final String MOD_VERSION_VIEW = "dev.unimute.host.shims.ModVersionView";

    private static final String EXTENSION_POINTS = "dev.unimute.host.shims.ExtensionPoints";

    private HostShimAccess() {}

    /** {@code parent} 是宿主加载器时返回它本身（即宿主视图的入口），否则返回 {@code null}（走直调回退）。 */
    static ClassLoader hostViewOf(ClassLoader parent) {
        return parent instanceof HostClassLoader ? parent : null;
    }

    /** 清空容器表（{@link #declareContainerMetadata} 与模组侧 {@code ModList} 读的是同一张表）。 */
    static void resetForgeContainers(ClassLoader hostView) {
        if (hostView == null) {
            dev.unimute.host.shims.ForgeModContainers.reset();
            return;
        }
        invokeStatic(hostView, FORGE_CONTAINERS, "reset", new Class<?>[0]);
    }

    /**
     * 给某个模组的容器声明四项真数据（显示名、版本、依赖版本表）。
     *
     * <p>容器对象必须由<b>宿主加载器那一份</b> {@code ForgeModContainers.forMod} 创建：模组拿到的
     * {@code ModList.get().getModContainerById(id)} 是从宿主副本的表里取的，类型也必须是宿主的
     * {@code ModContainer}——应用副本造出来的容器对模组来说是个不认识的类型。
     */
    static void declareContainerMetadata(ClassLoader hostView, String modId, String displayName, String version,
            List<UmIr.Dependency> dependencies) {
        if (hostView == null) {
            dev.unimute.host.shims.ForgeModContainers.forMod(modId)
                    .declareMetadata(displayName, version,
                            dev.unimute.host.shims.ModVersionView.fromDependencies(dependencies));
            return;
        }
        Object container = invokeStatic(hostView, FORGE_CONTAINERS, "forMod",
                new Class<?>[] {String.class}, modId);
        Object versions = invokeStatic(hostView, MOD_VERSION_VIEW, "fromDependencies",
                new Class<?>[] {List.class}, dependencies);
        invokeOn(container, "declareMetadata",
                new Class<?>[] {String.class, String.class, List.class}, displayName, version, versions);
    }

    /** 本次加载里模组登记过的扩展点条数（读宿主那一份的静态表）。 */
    static int extensionPointCount(ClassLoader hostView) {
        if (hostView == null) {
            return dev.unimute.host.shims.ExtensionPoints.size();
        }
        Object size = invokeStatic(hostView, EXTENSION_POINTS, "size", new Class<?>[0]);
        return ((Number) size).intValue();
    }

    /** 本次加载里模组登记过的扩展点类型名（读宿主那一份的静态表）。 */
    static String extensionPointDescription(ClassLoader hostView) {
        if (hostView == null) {
            return dev.unimute.host.shims.ExtensionPoints.describe();
        }
        return String.valueOf(invokeStatic(hostView, EXTENSION_POINTS, "describe", new Class<?>[0]));
    }

    private static Object invokeStatic(ClassLoader hostView, String className, String method, Class<?>[] types,
            Object... args) {
        Method target;
        try {
            target = shimClass(hostView, className).getMethod(method, types);
        } catch (ReflectiveOperationException absent) {
            throw loaderDefect(className + "#" + method + " 在宿主加载器里找不到（垫片应由宿主加载器独占定义）",
                    absent);
        }
        return call(target, null, args, className + "#" + method);
    }

    private static Object invokeOn(Object target, String method, Class<?>[] types, Object... args) {
        Method chosen;
        try {
            chosen = target.getClass().getMethod(method, types);
        } catch (ReflectiveOperationException absent) {
            throw loaderDefect(target.getClass().getName() + "#" + method + " 找不到（垫片成员表与实现不一致）",
                    absent);
        }
        return call(chosen, target, args, target.getClass().getName() + "#" + method);
    }

    private static Object call(Method target, Object receiver, Object[] args, String what) {
        try {
            return target.invoke(receiver, args);
        } catch (InvocationTargetException failure) {
            // 原样抛回被调方的异常：垫片的拒绝（例如「元数据已经声明过了」）带的是自己的码与文案，
            // 包一层 ReflectiveOperationException 会把那份语义洗掉。
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw loaderDefect(what + " 抛出检查异常", cause);
        } catch (ReflectiveOperationException broken) {
            throw loaderDefect(what + " 调不动", broken);
        }
    }

    private static Class<?> shimClass(ClassLoader hostView, String className) throws ClassNotFoundException {
        return Class.forName(className, true, hostView);
    }

    private static IllegalStateException loaderDefect(String message, Throwable cause) {
        return new IllegalStateException("宿主垫片调用失败：" + message, cause);
    }
}
