package dev.unimute.host.builtin;

import dev.unimute.host.HostJournal;

import dev.unimute.failure.HostCodes;
import dev.unimute.host.HostBridge;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.concurrent.Executor;

/**
 * 模组登记的重载监听器在原版重载管线里的<b>唯一落点</b>：重载开始时把它并进 {@code createReload} 的监听器列表，
 * 原版逐个准备时调到这里，这里再按上游签名转给每条监听器。
 *
 * <h2>为什么用反射代理，而不直接 {@code implements class_3302}</h2>
 *
 * <p>这个类的所在位置会被两套编译视图各编一次：产品视图（带 1.20.1 客户端 jar）与 <b>atgen 视图</b>
 * （{@code compileAtgenJava} 只显式编 {@code CompileView}，其余靠 {@code -sourcepath} 拉闭包，
 * 而 that 视图的 classpath <b>没有</b>客户端 jar）。写一句 {@code implements class_3302} 会让 atgen 视图
 * 直接红在 {@code package net.minecraft does not exist}，而它跑在测试之前——整棵树一条测试都跑不了。
 *
 * <p>所以这里既不 import 客户端类型、也不把类型名硬编码后<b>不加载</b>：接口在运行期按名字、用<b>资源管理器自己的
 * 类加载器</b>解析（那是宿主加载器，客户端 jar 就在里面），解析不到就带码记账 —— 不返回一个「看起来能用」的壳。
 *
 * <h2>为什么是「一个代理」而不是把每个监听器直接塞进列表</h2>
 *
 * <ul>
 *   <li>参数一模一样地转发：barrier、资源管理器、两个 {@code ProfilerFiller}、两个执行器，都是原版交给我们的那一份，
 *       不新建、不替换——模组的重载器看到的上下文与上游 fabric-resource-loader 下完全相同；</li>
 *   <li>失败归属要能写清是哪一条模组的监听器：直接塞进去的话，原版只知道「某个监听器炸了」；</li>
 *   <li>返回所有监听器将来的汇总，等价于上游「各自塞进列表」之后等所有将来。</li>
 * </ul>
 */
public final class ReloadListenerFanout {

    /** 上游 {@code PreparableReloadListener}（intermediary {@code class_3302}）：运行期按这个二进制名解析。 */
    private static final String LISTENER_TYPE = "net.minecraft.class_3302";

    /** 上游 {@code reload(PreparationBarrier, ResourceManager, ProfilerFiller, ProfilerFiller, Executor, Executor)}。 */
    private static final String RELOAD_METHOD = "method_25931";

    /** 上游 {@code getName()}。 */
    private static final String NAME_METHOD = "method_22322";

    /** 列表与日志里认得出的名字。 */
    private static final String NAME = "unimute:mod-reload-listeners";

    private ReloadListenerFanout() {
    }

    /**
     * 造一个「原版能调用、我们把参数转给登记表」的监听器对象。
     *
     * @param resourceManager 本次重载的资源管理器；它的类加载器就是宿主加载器（客户端 jar 在里面）
     * @return 代理对象；接口在宿主加载器里解析不到时为空，并已带码记账（不静默、不返回假值）
     */
    public static Optional<Object> forManager(Object resourceManager) {
        ClassLoader loader = resourceManager.getClass().getClassLoader();
        try {
            Class<?> listenerType = Class.forName(LISTENER_TYPE, false, loader);
            return Optional.of(Proxy.newProxyInstance(
                    listenerType.getClassLoader(), new Class<?>[] {listenerType}, new Fanout()));
        } catch (ClassNotFoundException absent) {
            return refuseAbsent(absent, loader);
        }
    }

    /** 接口解析不到的唯一出路：带码记一条加载器侧缺口，说明这一次没有并进去。 */
    private static Optional<Object> refuseAbsent(ClassNotFoundException absent, ClassLoader loader) {
        HostBridge.recordGap(
                HostCodes.CLIENT_HOOK_FAILED,
                "client-resource-reload",
                "客户端重载监听器接口 " + LISTENER_TYPE + " 在 " + loader + " 里解析不到（"
                        + absent.getMessage() + "）：本次重载不并入任何模组登记的重载监听器。"
                        + "这是加载器侧的编译视图问题，不是模组的问题",
                HostBridge.ATTRIBUTION_OURS);
        HostJournal.out().println("reload-listeners merged=0 reason=接口解析不到 type=" + LISTENER_TYPE
                + " loader=" + loader);
        return Optional.empty();
    }

    /**
     * 代理的调用处理器：只认上游那两个方法，别的一律抛。
     *
     * <p>不认识的成员**不许返回 null / 默认值**——那会让原版或模组把一个「我们没实现」读成「它返回了这个」。
     */
    private static final class Fanout implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] arguments) {
            if (method.getDeclaringClass() == Object.class) {
                return objectMethod(proxy, method.getName(), arguments);
            }
            if (RELOAD_METHOD.equals(method.getName())) {
                return fire(arguments);
            }
            if (NAME_METHOD.equals(method.getName())) {
                return NAME;
            }
            throw new IllegalStateException("重载监听器代理不认识成员 " + method.getName()
                    + "：加载器的代理面与这一份客户端 jar 对不上（没有返回假值）");
        }

        /** {@code equals/hashCode/toString} 按<b>同一性</b>回答：列表去重靠它，不靠转发给模组。 */
        private static Object objectMethod(Object proxy, String name, Object[] arguments) {
            return switch (name) {
                case "equals" -> proxy == arguments[0];
                case "hashCode" -> System.identityHashCode(proxy);
                case "toString" -> NAME;
                default -> throw new IllegalStateException("重载监听器代理不认识 Object 成员 " + name);
            };
        }

        /** 上游签名的六个参数原样交下去，返回所有监听器将来的汇总。 */
        private static Object fire(Object[] arguments) {
            if (arguments == null || arguments.length != 6) {
                throw new IllegalStateException("重载监听器的参数个数是 " + (arguments == null ? "null" : arguments.length)
                        + "，上游是 6 个：代理面与这一份客户端 jar 对不上");
            }
            return ReloadListeners.fire(new ReloadListeners.Call(
                            arguments[0], arguments[1], arguments[2], arguments[3],
                            (Executor) arguments[4], (Executor) arguments[5]))
                    .completed();
        }
    }
}
