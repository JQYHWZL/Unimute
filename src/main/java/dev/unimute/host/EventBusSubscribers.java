package dev.unimute.host;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.ir.UmIr;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * {@code @Mod.EventBusSubscriber} 的**发现与注册**：Forge 最常见的订阅写法在这里才真的接上派发机。
 *
 * <h2>这段缺失长什么样（UNIM-227）</h2>
 *
 * <p>订阅扫描（{@link EventSubscriberScanner}）一直能看见「哪些类标了这个注解、里面哪些方法标了
 * {@code @SubscribeEvent}」，但它把结果只喂给**报告**。真正把监听器接进 {@link EventDispatch} 的只有两条：
 * 模组自己调 {@code MinecraftForge.EVENT_BUS.register(...)}（经 {@code ForgeBusBridge}），
 * 以及 {@code IEventBus.register} 的重载。**没有任何代码实例化/登记这些注解类**。
 * 后果：这类订阅一条也收不到事件，而日志只会说「{@code EVENT_DISPATCHED_BY_SHIM}」（那是「我们 post 得出去」，
 * 答的不是「有没有人收」）。
 *
 * <h2>三条判据</h2>
 *
 * <ol>
 *   <li><b>按侧</b>：{@code value = {Dist.CLIENT}} 只在客户端注册，{@code DEDICATED_SERVER} 只在服务端注册，
 *       没写则两侧都算。注册错侧会凭空多出副作用，所以这条不许猜。</li>
 *   <li><b>按总线</b>：{@code bus = Bus.MOD} 挂模组生命周期总线（只收 {@code postModBus} 的投递），
 *       默认 {@code Bus.FORGE} 收游戏事件。</li>
 *   <li><b>失败带码</b>：类解析不了 → 一条 {@code EVENT_LISTENER_UNRESOLVED} 缺口，条目点名到类，
 *       由调用方并进同一份报告（{@code --strict} 下由调用方转成拒绝）。**不静默当没有**。</li>
 * </ol>
 */
public final class EventBusSubscribers {

    private EventBusSubscribers() {}

    /**
     * 把这一轮全部类级订阅者接进派发机。
     *
     * @param mods         这一轮被接受的模组（与报告里的制品同源）
     * @param declarations 扫描结果（{@link HostRunner.ModDeclarations#busSubscribers()} 是唯一输入，不重扫）
     * @param loaders      模组 id → 模组类加载器（订阅者类必须由**它自己的**加载器解析）
     * @param clientSide   本次运行是不是客户端侧（决定 {@code Dist} 过滤方向）
     * @param out          记录表输出：注册了几条、跳过了哪几条、为什么
     * @return 解析不了的订阅者，每条一个缺口（不是拒绝：制品已在运行期，缺的是这一条订阅）
     */
    static List<HostRunner.Gap> register(
            List<UmIr.Mod> mods,
            Map<String, HostRunner.ModDeclarations> declarations,
            Map<String, ModClassLoader> loaders,
            boolean clientSide,
            Consumer<String> out) {
        List<HostRunner.Gap> gaps = new ArrayList<>();
        Map<String, Integer> registeredPerMod = new LinkedHashMap<>();
        for (UmIr.Mod mod : mods) {
            String modId = mod.mod().id();
            HostRunner.ModDeclarations declared =
                    declarations.getOrDefault(modId, HostRunner.ModDeclarations.none());
            // 键是**模组 id**（{@code HostRunner.openModLoaders} 里 `opened.put(mod.mod().id(), loader)`）。
            ModClassLoader loader = loaders.get(modId);
            int registered = 0;
            for (EventSubscriberScanner.SubscriberClass subscriber : declared.busSubscribers()) {
                String side = sideOf(subscriber, clientSide);
                if (side == null) {
                    // 侧别不符是我们的判断，不是缺口：上游此时也不会注册它。照打一行，读者不必猜。
                    out.accept("event-subscriber skipped mod=" + modId + " class=" + subscriber.internalName()
                            + " sides=" + subscriber.dists() + " 本次运行侧=" + (clientSide ? "CLIENT" : "SERVER")
                            + "：注解声明只在另一侧生效，上游此刻也不会注册它");
                    continue;
                }
                if (loader == null) {
                    gaps.add(new HostRunner.Gap(
                            CapabilityGapCodes.Code.EVENT_LISTENER_UNRESOLVED.code(),
                            modId,
                            subscriber.internalName() + "：这件制品没有类加载器，类级订阅者无法解析"));
                    continue;
                }
                String binary = subscriber.internalName().replace('/', '.');
                Class<?> type;
                try {
                    // false = 不要初始化：上游在登记时也不跑它的 <clinit>（那要等真正定义期）。
                    type = Class.forName(binary, false, loader);
                } catch (ClassNotFoundException | LinkageError absent) {
                    gaps.add(refuseSubscriberUnresolved(modId, binary + "：类级订阅者的类解析不了（" + absent + "）"));
                    continue;
                }
                List<EventDispatch.Subscriber> created;
                try {
                    created = EventDispatch.registerStatic(type, modId, subscriber.bus());
                } catch (LinkageError | RuntimeException broken) {
                    // 类本身解析得到、但它的方法签名解析不到（形参类型不在制品/宿主里）：这是「装不上」，
                    // 按第三条判据带码记账，不许让它把整场绑定打成 EXCEPTION。
                    gaps.add(refuseSubscriberUnresolved(modId, binary + "：类级订阅者的方法签名解析不了（" + broken + "）"));
                    continue;
                }
                long dispatchable = created.stream().filter(entry -> entry.reason().isEmpty()).count();
                registered += (int) dispatchable;
                out.accept("event-subscriber mod=" + modId + " class=" + binary
                        + " bus=" + subscriber.bus() + " side=" + side
                        + " methods=" + created.size() + " dispatchable=" + dispatchable
                        + (dispatchable == 0 ? "：这个订阅者一条也派发不到（原因见下逐条）" : ""));
                for (EventDispatch.Subscriber entry : created) {
                    if (!entry.reason().isEmpty()) {
                        out.accept("event-subscriber-unresolved mod=" + modId + " " + entry.line());
                    }
                }
            }
            if (!declared.busSubscribers().isEmpty()) {
                registeredPerMod.put(modId, registered);
            }
        }
        out.accept("event-subscriber-section mods=" + registeredPerMod.size()
                + " registered=" + registeredPerMod.values().stream().mapToInt(Integer::intValue).sum()
                + " unresolved=" + gaps.size());
        return List.copyOf(gaps);
    }

    /**
     * 「这条订阅装不上」的**唯一失败汇**：带码的拒绝记录（不是日志行）。
     *
     * <p>名字以 {@code refuse} 开头不是风格问题：SC002 的判据是「catch 块既不抛出也不生成拒绝记录」，
     * 认的正是 throw 与「名为拒绝汇的调用」两种形态。这里把两条 catch 的产出收成一个方法，
     * 于是每个 catch 里都有一条明确的出路口，同时**只有一个名字**（第二个失败汇名会被 SC008 拦下）。
     *
     * @param modId       声明这条订阅的模组
     * @param declaration 点名到类与根因的原文
     */
    private static HostRunner.Gap refuseSubscriberUnresolved(String modId, String declaration) {
        return new HostRunner.Gap(
                CapabilityGapCodes.Code.EVENT_LISTENER_UNRESOLVED.code(), modId, declaration);
    }

    /**
     * 这条订阅者在本次运行侧生不生效。
     *
     * @return 生效时返回 {@code CLIENT}/{@code SERVER} 字样（进记录表），不生效返回 {@code null}
     */
    private static String sideOf(
            EventSubscriberScanner.SubscriberClass subscriber, boolean clientSide) {
        String mine = clientSide ? "CLIENT" : "DEDICATED_SERVER";
        if (subscriber.dists().isEmpty()) {
            // 注解没写 value：上游两侧都注册。
            return mine;
        }
        for (String declared : subscriber.dists()) {
            if (mine.equals(declared)) {
                return mine;
            }
            // 上游把客户端也当成「专用服务端之外的运行环境」：`Dist.DEDICATED_SERVER` 与 `Dist.CLIENT`
            // 是互斥的两侧，`Dist.SERVER` 在 1.20.1 已不存在，所以只做逐字比较，不做包含关系猜测。
        }
        return null;
    }
}
