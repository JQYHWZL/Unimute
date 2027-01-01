package dev.unimute.host.shims;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Forge 扩展点登记表：键是 <b>（模组 id, 扩展点类型）</b>，值是供应者。
 *
 * <p><b>为什么需要它</b>：真实制品 {@code cloth-config-11.1.136-forge.jar} 的入口点在构造器里调
 * {@code ModLoadingContext.get().registerExtensionPoint(Class, Supplier)}，我们那版垫片没有这个成员，
 * 于是 {@code entrypoints failed mod=cloth_config slot=INIT code=MOD_CLASS_LINK_FAILED
 * NoSuchMethodError: 'void net.minecraftforge.fml.ModLoadingContext.registerExtensionPoint(Class, Supplier)'}。
 * 补成员只是第一步：上游这个调用**有后果**（登记之后按类型查得到），所以不能写成空方法返回假值。
 *
 * <p><b>上游语义（1.20.1 / 47.x）</b>：{@code ModLoadingContext#registerExtensionPoint} 把「扩展点类型 → 供应者」
 * 记进<b>当前活动容器</b>，之后按 {@code (容器, 类型)} 取用
 * （{@code ModContainer#getCustomExtension(Class)}、{@code ConfigScreenHandler#getScreenFactoryFor(IModInfo)}）。
 * 所以键里必须有模组 id：上游的容器是一个模组一份，登记表自然也是。
 *
 * <p><b>上一版把键写成「只有类型」是错的，而且是会杀正常模组的那种错。</b>上一个 Forge 模组与下一个 Forge
 * 模组都会登记 {@code ConfigScreenHandler.ConfigScreenFactory}（有配置屏的模组都这么写），按类型做唯一键时
 * 第二个模组进来就直接抛「登记了两次」——玩家看到的是一屏报错，而两个模组都是对的。所以键里必须有模组 id：
 * 上游的容器是一个模组一份，登记表自然也是。
 *
 * <p><b>同一模组重复登记同一类型：照上游 {@code ModContainer#registerExtensionPoint} 的
 * {@code extensionPoints.put(point, extension)} 覆盖（后到的胜），不抛。</b>上游 1.20.1 / 47.x 的
 * {@code ModContainer#registerExtensionPoint} 就是一行 {@code IdentityHashMap#put}，没有「已登记就拒绝」的
 * 判据；同一个模组把同一类型登记两次时后一次覆盖前一次。宿主此前把它判成调用方写错并抛
 * {@code IllegalArgumentException}，与上游不一致：真机形态是同一个模组主类被两条路径各构造一次
 * （journeymap 的 {@code JourneymapForge} 在构造器里 {@code registerExtensionPoint(DisplayTest, ...)}），
 * 第二次登记直接让入口点以 {@code SHIM_MEMBER_UNIMPLEMENTED} 失败——而同一个逻辑扩展点被登记两次不是冲突。
 *
 * <p><b>已知边界</b>：{@code getCustomExtension} 这一族还没在 {@code ModContainer} 上落地（见那个类的说明），
 * 现在读这张表的只有 {@code ConfigScreenHandler#getScreenFactoryFor}。
 */
public final class ExtensionPoints {

    /** 模组 id → （扩展点类型 → 供应者）；两层都用插入序，报告里按登记顺序列。 */
    private static final Map<String, Map<Class<?>, Supplier<?>>> REGISTERED = new LinkedHashMap<>();

    private ExtensionPoints() {}

    /**
     * 登记一个扩展点（上游 {@code ModContainer#registerExtensionPoint} = {@code extensionPoints.put(point, extension)}：
     * 同一（模组 id, 类型）重复登记时后到的覆盖先到的，不抛）。
     *
     * @param modId 登记它的模组 id（上游是「当前活动容器」的 id）
     * @param type 扩展点类型（上游是 {@code Class<? extends IExtensionPoint<T>>}，垫片按擦除后的 {@code Class} 收）
     * @param extension 扩展点实例的供应者；上游允许为 {@code null} 表示「显式不提供」，这里同样放行并记下来
     * @throws IllegalArgumentException 模组 id 为空，或类型为 {@code null}
     */
    public static synchronized void register(String modId, Class<?> type, Supplier<?> extension) {
        if (modId == null || modId.isBlank()) {
            throw new IllegalArgumentException("模组 id 为空：扩展点是按容器登记的，没有 id 就没有取用它的键");
        }
        Objects.requireNonNull(type, "扩展点类型不能为 null：上游的键就是这个 Class");
        Map<Class<?>, Supplier<?>> byType = REGISTERED.computeIfAbsent(modId, id -> new LinkedHashMap<>());
        // 上游就是 put：同一个容器同一类型再登记一次，后到的覆盖先到的（不拒绝、不抛）。
        byType.put(type, extension);
    }

    /**
     * 按（模组 id, 类型）取一个供应者。
     *
     * <p>不存在时回 {@link Optional#empty()}：这是「这个模组没登记过这个扩展点」的表示，与
     * 「登记过但显式给了 {@code null}」在类型上分得开——后者会在这里拿到一个非空 {@code Optional}，
     * 由调用方按上游语义决定怎么读。
     */
    public static synchronized Optional<Supplier<?>> find(String modId, Class<?> type) {
        Objects.requireNonNull(modId, "modId");
        Objects.requireNonNull(type, "type");
        Map<Class<?>, Supplier<?>> byType = REGISTERED.get(modId);
        return byType == null ? Optional.empty() : Optional.ofNullable(byType.get(type));
    }

    /** 已登记的条数（启动记录表用）。 */
    public static synchronized int size() {
        int total = 0;
        for (Map<Class<?>, Supplier<?>> byType : REGISTERED.values()) {
            total += byType.size();
        }
        return total;
    }

    /** 已登记的 {@code 模组:类型} 列表，按登记顺序；启动记录表用它给出「模组登记了什么」的正面证据。 */
    public static synchronized String describe() {
        StringBuilder text = new StringBuilder();
        REGISTERED.forEach((modId, byType) -> byType.keySet().forEach(type -> {
            if (text.length() > 0) {
                text.append(',');
            }
            text.append(modId).append(':').append(type.getName());
        }));
        return text.toString();
    }
}
