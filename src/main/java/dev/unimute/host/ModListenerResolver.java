package dev.unimute.host;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * 从模组自己的字节码里解析监听器：把「回调类 + 回调方法」变成可调用对象，或一条明确的缺口理由。
 *
 * <p>只认真实存在的东西，不做任何猜测：
 * <ul>
 *   <li>回调类必须真的在<b>该模组</b>的制品里，且能被该模组的加载器装载；</li>
 *   <li>实例方法要有无参构造器；静态方法不需要实例；</li>
 *   <li>方法参数个数与事件对象必须相容：{@code (String)} 能接 {@code String} 负载，{@code (ServerStarting)}
 *       在我们还没有这个事件类型时解析失败——这正是缺口，不能假装调用成功。</li>
 * </ul>
 *
 * <p>接不上时不抛异常：返回 {@link HostEvents.Resolution.Unresolved}，理由随缺口行一起进加载报告。
 * 抛异常会把「宿主还没接上这条订阅」升级成整包拒绝——那是误杀合法模组。
 */
public final class ModListenerResolver implements HostEvents.ListenerResolver, ClientHooks.ListenerResolver {

    private final Map<String, ModClassLoader> loaders;

    public ModListenerResolver(Map<String, ModClassLoader> loaders) {
        this.loaders = Objects.requireNonNull(loaders, "loaders");
    }

    @Override
    public HostEvents.Resolution resolve(String modId, String callbackClass, String callbackMethod) {
        return bind(modId, callbackClass, callbackMethod, null);
    }

    /**
     * 带事件对象的解析：同名单参重载的类，由事件对象决定这一次调哪一条。
     *
     * <p>{@code architectury-9.2.14-forge} 的 {@code dev/architectury/event/forge/EventHandlerImplCommon} 有
     * 49 个 {@code public static void event(...)}。按名字取第一条，取到的是 {@code Type#getMethods()} 顺序
     * 里的那一条（真机上是 {@code event(FillBucketEvent)} 那一类）；派发
     * {@code server_lifecycle:server_starting} 时形参对不上，抛出加载器自己的 {@link IllegalArgumentException}，
     * 再被记成「模组派发失败」——回调没收到，账还记在模组头上。
     */
    @Override
    public HostEvents.Resolution resolve(String modId, String callbackClass, String callbackMethod, Object event) {
        return bind(modId, callbackClass, callbackMethod, event);
    }

    /**
     * 客户端钩子的监听器描述有两种形态：{@code Owner::method}（方法引用）与类名（SAM）。
     * 解析不出具体方法时给出理由，不返回 null、不抛异常。
     */
    @Override
    public HostEvents.Resolution resolve(String modId, String listener) {
        Objects.requireNonNull(listener, "listener");
        int separator = listener.indexOf("::");
        if (separator <= 0) {
            return new HostEvents.Resolution.Unresolved(
                    "监听器描述 " + listener + " 不是 Owner::method 形态，宿主无法从字节码里解析出方法");
        }
        return bind(modId, listener.substring(0, separator), listener.substring(separator + 2), null);
    }

    /** 接不上监听器也是一条拒绝记录（进报告的缺口栏），catch 块里的合法出路。 */
    private static HostEvents.Resolution refuseUnresolved(String reason) {
        return new HostEvents.Resolution.Unresolved(reason);
    }

    /**
     * @param event 这一次要派发的事件对象；{@code null} 表示调用方还没派发（只问「有没有这个方法」）——
     *              那时按描述符序取第一条，不在没有事件的情况下猜哪一条是对的
     */
    private HostEvents.Resolution bind(
            String modId, String callbackClass, String callbackMethod, Object event) {
        ModClassLoader loader = loaders.get(modId);
        if (loader == null) {
            return new HostEvents.Resolution.Unresolved("模组 " + modId + " 没有打开的类加载器");
        }
        if (!loader.contains(callbackClass)) {
            return new HostEvents.Resolution.Unresolved(
                    "回调类 " + callbackClass + " 不在模组 " + modId + " 的制品里（可能写作了 lambda 或匿名类）");
        }
        Class<?> type;
        try {
            type = loader.load(callbackClass);
        } catch (ModClassLoader.HostFailureException unloadable) {
            return refuseUnresolved("回调类 " + callbackClass + " 无法装载：" + unloadable.failure().detail());
        }
        // 候选**全部**收集：同名单参重载是常态（architectury 的 EventHandlerImplCommon 有 49 条 event(...)），
        // 取第一条等于按 JVM 的返回顺序挑——同一次启动里两次派发甚至可能挑到不同的一条。
        List<Method> candidates = new ArrayList<>();
        for (Method method : type.getMethods()) {
            if (method.getName().equals(callbackMethod) && method.getParameterCount() <= 1) {
                candidates.add(method);
            }
        }
        if (candidates.isEmpty()) {
            return new HostEvents.Resolution.Unresolved(
                    "回调类 " + callbackClass + " 没有可调用的 " + callbackMethod + "（参数不超过 1 个）");
        }
        // 次序必须与 JVM 的返回顺序无关：方法名之外只剩描述符。
        candidates.sort(Comparator.comparing(ModListenerResolver::shapeOf));
        Optional<Method> chosen = select(candidates, event);
        if (chosen.isEmpty()) {
            String shapes = String.join(", ", candidates.stream().map(ModListenerResolver::shapeOf).toList());
            String reason = "回调 " + callbackClass + "#" + callbackMethod + " 没有形参能接受 "
                    + event.getClass().getName() + " 的那一条（候选 " + shapes + "）：按名字挑方法会把事件交给错误的形状，"
                    + "这条订阅本派不出去（是加载器解析的债，不是模组写错）";
            HostJournal.out().println("event-listener-unresolved code="
                    + dev.unimute.failure.CapabilityGapCodes.Code.EVENT_LISTENER_UNRESOLVED.code()
                    + " listener=" + callbackClass + "#" + callbackMethod
                    + " event=" + event.getClass().getName() + " candidates=[" + shapes + "]");
            return refuseUnresolved(reason);
        }
        Method target = chosen.get();
        Object instance;
        if (java.lang.reflect.Modifier.isStatic(target.getModifiers())) {
            instance = null;
        } else {
            Constructor<?> constructor;
            try {
                constructor = type.getDeclaredConstructor();
                constructor.trySetAccessible();
            } catch (ReflectiveOperationException absentConstructor) {
                return refuseUnresolved("回调类 " + callbackClass + " 无法实例化："
                        + absentConstructor.getClass().getName());
            }
            String previousMod = HostBridge.currentMod();
            Thread thread = Thread.currentThread();
            ClassLoader previousContext = thread.getContextClassLoader();
            HostBridge.enter(modId);
            thread.setContextClassLoader(loader);
            try {
                instance = constructor.newInstance();
            } catch (ReflectiveOperationException | LinkageError notInstantiable) {
                return refuseUnresolved(
                        "回调类 " + callbackClass + " 无法实例化：" + notInstantiable.getClass().getName());
            } finally {
                thread.setContextClassLoader(previousContext);
                leaveModContext(previousMod);
            }
        }
        Method call = target;
        Object owner = instance;
        if (call.getParameterCount() == 0) {
            return new HostEvents.Resolution.Bound(
                    payload -> invokeUnwrapped(call, owner, new Object[0], modId, loader));
        }
        Class<?> parameter = call.getParameterTypes()[0];
        return new HostEvents.Resolution.Bound(payload -> {
            if (payload != null && !parameter.isInstance(payload)) {
                throw new IllegalArgumentException("监听器 " + callbackClass + "#" + callbackMethod + " 的参数类型是 "
                        + parameter.getName() + "，而宿主派发的是 " + payload.getClass().getName());
            }
            invokeUnwrapped(call, owner, new Object[] {payload}, modId, loader);
        });
    }

    /** 成对恢复 {@code HostBridge} 归属；进入前的归属为空时离场而不是「切回 null」。 */
    private static void leaveModContext(String previousMod) {
        if (previousMod != null) {
            HostBridge.enter(previousMod);
        } else {
            HostBridge.leave();
        }
    }

    /**
     * 反射调一次监听器，并把 {@link java.lang.reflect.InvocationTargetException} 拆成监听器自己抛出的那个异常：
     * {@code RuntimeException}/{@link Error} 原样抛回，受检异常包成 {@link IllegalStateException} 并保留原因链。
     *
     * <p>不拆的后果是实打实的：派发侧拿到的异常类名永远是 {@code InvocationTargetException}、消息永远是
     * {@code null}，拒绝/缺口记录里只剩一个反射外壳（xaerominimap 的 {@code CommonEventsForge#serverStarting}
     * 就是这样被记成「模组派发失败：InvocationTargetException」）。拆开后读到的是模组代码里真正抛出的那一行。
     */
    private static void invokeUnwrapped(
            Method call, Object owner, Object[] args, String modId, ModClassLoader loader) throws Exception {
        // 派发上下文与入口点执行同一口径：线程 TCCL = 本模组的加载器、HostBridge 归属 = 本模组。
        // 监听器是模组代码的第一段执行点（有时早于入口点，例如 server_starting）：它里面
        // ServiceLoader.load(X.class) 走 TCCL，此前拿到的是宿主加载器，看不到制品（尤其嵌套 jar）的
        // META-INF/services → 空 Optional → 模组 <clinit> 抛 NPE（xaerolib 的 Services 正是这条）。
        String previousMod = HostBridge.currentMod();
        Thread thread = Thread.currentThread();
        ClassLoader previousContext = thread.getContextClassLoader();
        HostBridge.enter(modId);
        thread.setContextClassLoader(loader);
        try {
            call.invoke(owner, args);
        } catch (java.lang.reflect.InvocationTargetException thrown) {
            Throwable cause = thrown.getCause() == null ? thrown : thrown.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("监听器 " + call.getDeclaringClass().getName() + "#" + call.getName()
                    + " 抛出受检异常：" + cause.getClass().getName() + ": " + cause.getMessage(), cause);
        } finally {
            thread.setContextClassLoader(previousContext);
            leaveModContext(previousMod);
        }
    }

    /**
     * 从候选里按**形参可赋值性**挑这一次要调的那一条；挑不出来返回空，由调用方带码记缺口。
     *
     * <p>三条次序，缺一条都会出现「落点存在，回调却落到别的重载上」：
     * <ol>
     *   <li>形参类**正好是**事件类的优先（同名重载一一对应某个事件类的形态全都命中这一条）；</li>
     *   <li>其次是能接受这个事件的**最窄**形参（{@code Event} 这类宽形参排在具体事件类之后）；</li>
     *   <li>无参回调只在没有任何一条能接受事件时才用（改动前的行为，不收紧）。</li>
     * </ol>
     *
     * @param event {@code null} 表示调用方还没派发：那时按描述符序取第一条，不在没有事件的情况下猜
     */
    private static Optional<Method> select(List<Method> candidates, Object event) {
        if (event == null) {
            return Optional.of(candidates.get(0));
        }
        List<Method> accepting = new ArrayList<>();
        for (Method candidate : candidates) {
            if (candidate.getParameterCount() == 1 && candidate.getParameterTypes()[0].isInstance(event)) {
                accepting.add(candidate);
            }
        }
        if (accepting.isEmpty()) {
            return candidates.stream().filter(candidate -> candidate.getParameterCount() == 0).findFirst();
        }
        for (Method candidate : accepting) {
            if (candidate.getParameterTypes()[0] == event.getClass()) {
                return Optional.of(candidate);
            }
        }
        for (Method candidate : accepting) {
            Class<?> parameter = candidate.getParameterTypes()[0];
            boolean narrowest = true;
            for (Method other : accepting) {
                if (other != candidate && !other.getParameterTypes()[0].isAssignableFrom(parameter)) {
                    narrowest = false;
                    break;
                }
            }
            if (narrowest) {
                return Optional.of(candidate);
            }
        }
        return Optional.of(accepting.get(0));
    }

    /** 形参形状的可读形式（候选排序与缺口行共用）：{@code event(net.minecraftforge.event...,)}。 */
    private static String shapeOf(Method method) {
        StringBuilder shape = new StringBuilder(method.getName()).append('(');
        for (Class<?> parameter : method.getParameterTypes()) {
            shape.append(parameter.getTypeName()).append(',');
        }
        return shape.append(')').toString();
    }
}
