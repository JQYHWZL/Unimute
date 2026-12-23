package net.minecraft.launchwrapper;

import java.util.HashMap;
import java.util.Map;

/**
 * launchwrapper 的启动入口与全局状态。
 *
 * <p>上游：{@code net.minecraft:launchwrapper:1.12}。
 *
 * <h2>已实现（真实行为）</h2>
 * <ul>
 *   <li>{@code public static Map<String, Object> blackboard}——上游是 Guava {@code MapMaker} 建的并发表，
 *       语义就是「所有 tweaker 与加载器共享的一张表」；这里用 {@link HashMap} 表达同一语义。
 *       模组侧（{@code MixinServiceLaunchWrapper} / {@code Blackboard} 服务）读写的就是它；</li>
 *   <li>{@code public static LaunchClassLoader classLoader}——上游在 {@code Launch#launch} 里赋值。
 *       我们不做 1.12 的整套启动链，所以它保持 {@code null}，<b>这是上游在启动前的合法状态</b>：
 *       引用方（{@code MixinPlatformAgentFMLLegacy} 等）本来就按「可能为 null」处理。</li>
 * </ul>
 *
 * <h2>未实现（调用即错，不返回假值）</h2>
 * <ul>
 *   <li>{@code main(String[])}——上游这里是 1.12 的整套启动流程（解析参数 → 建加载器 → 找 tweaker →
 *       反射调 {@code Tweaker}）。我们的目标版本是 1.20.1，没有 launchwrapper 启动链，
 *       用一个「什么都不做然后返回」的 {@code main} 等于告诉调用方「启动成功了」，那是最糟的答案。</li>
 * </ul>
 */
public class Launch {

    /** 启动期共享表；上游由 {@code Launch#launch} 创建，这里在类初始化时建好，语义相同。 */
    public static Map<String, Object> blackboard = new HashMap<>();

    /**
     * 启动期类加载器。
     *
     * <p>上游在 {@code Launch#launch} 里赋值；我们不跑那条链，所以这里是 {@code null}。
     * 这是上游文档允许的「尚未启动」状态，不是我们偷偷降级。
     */
    public static LaunchClassLoader classLoader;

    /** 上游的实例构造器是隐式的；显式写出来是为了让子类/反射的用法与上游一致。 */
    public Launch() {
    }

    /**
     * 上游的启动入口。
     *
     * @throws UnsupportedOperationException 恒抛——本仓不提供 launchwrapper 启动链
     */
    public static void main(String[] args) {
        throw new UnsupportedOperationException(
                "SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraft.launchwrapper.Launch"
                        + " member=main([Ljava/lang/String;)V capability=no-launchwrapper-bootstrap");
    }
}
