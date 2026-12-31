package net.minecraftforge.registries;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.class_2960;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.event.IModBusEvent;

/**
 * 「我要建一张自己的注册表」事件（对标 Forge 1.20.1-47.4.28 的
 * {@code net.minecraftforge.registries.NewRegistryEvent}）。
 *
 * <p>模组的固定写法是在 mod 总线上订阅它：
 * {@code event.create(new RegistryBuilder<X>().setName(id), reg -> ...)}，拿回的 {@code Supplier} 再交给
 * {@code DeferredRegister.create(...)}。所以这里的 {@code create} 必须真的造出一张<b>同一实例</b>的表——
 * 每次 {@code get()} 都 new 一个的话，模组拿它做身份比较就静默为假。
 *
 * <p><b>我们造的是什么表</b>：{@link StandaloneForgeRegistry}（按表名持有、同名同实例，且是
 * {@link ForgeRegistry} 的子类）。上游这里造的是带装填期、快照、id 映射的 {@code ForgeRegistry}；本事件造出来的表
 * 只回答登记与查询，不参与落盘/同步——{@link RegistryBuilder#getSaveToDisc()} 之类的设置被记住但不生效。
 *
 * <p><b>建表后的去向</b>：
 * <ol>
 *   <li>建出来的表同时登记进 {@link RegistryManager#ACTIVE} 与注册桥的动态表索引：模组的
 *       {@code RegistryManager.ACTIVE.getRegistry(注册表键)} 与延迟项落地都能查回这同一个实例；</li>
 *   <li>回调在 {@code create} 调用处<b>立即</b>执行（上游在 {@code fill()} 阶段统一执行）。差异只在于时机：
 *       两种形态下表都已经建好了，回调拿到的都是最终实例；</li>
 *   <li>本事件由 {@link RegistryManager#postNewRegistryEvent()} 投递给各模组的 mod 总线；本仓启动路径
 *       没有单独的建表阶段，{@code DeferredRegister#register(IEventBus)} 会在落地前为当前模组补投一次。</li>
 * </ol>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class NewRegistryEvent extends Event implements IModBusEvent {

    public NewRegistryEvent() {}

    /** 建一张表、不回调（上游省略版）。 */
    public <V> Supplier<IForgeRegistry<V>> create(RegistryBuilder<V> builder) {
        return create(builder, null);
    }

    /**
     * 建一张表并对它执行一次 {@code callback}（可为 {@code null}）。
     *
     * @throws IllegalStateException builder 没设名字——上游此时在建表阶段才炸，我们在调用处就给出来，
     *                               因为「一张没有名字的表」在这之后无处可查
     */
    @SuppressWarnings("unchecked")
    public <V> Supplier<IForgeRegistry<V>> create(RegistryBuilder<V> builder,
            Consumer<IForgeRegistry<V>> callback) {
        Objects.requireNonNull(builder, "builder");
        class_2960 name = builder.name();
        if (name == null) {
            throw new IllegalStateException("RegistryBuilder 没有 setName：上游在建表时同样无法给这张表一个身份；"
                    + "本加载器在 create 这一行就报，因为之后没有任何地方能再确认它是哪张表");
        }
        String registryName = name.toString();
        StandaloneForgeRegistry<V> standalone = StandaloneForgeRegistry.of(registryName);
        IForgeRegistry<V> registry = standalone;
        // 上游建表后表由 RegistryManager 持有；模组的 makeRegistry 返回的 RegistryHolder 与
        // RegistryManager.ACTIVE.getRegistry(ResourceKey) 都必须查回这同一个实例（StandaloneForgeRegistry
        // 现在就是 ForgeRegistry 的子类，所以这个格子里放得下它，不是另造一张包装表）。
        RegistryManager.ACTIVE.putRegistry(name, standalone);
        // 落地侧按表名找表：动态表不进原版 BuiltInRegistries，登记延迟项时必须转到这张表自己的 register。
        dev.unimute.host.RegistryBridge.registerDynamicTable(registryName, standalone);
        // 建表参数里的默认键（上游把 builder.getDefault() 存进表的 defaultKey 字段）。本仓没有那张表对象，
        // 记进 RegistrationDefaults：getDefaultKey() 与启动摘要那一节读的是同一份数据。
        dev.unimute.host.RegistrationDefaults.declareByMod(registryName, defaultKeyOf(builder));
        if (callback != null) {
            callback.accept(registry);
        }
        return () -> registry;
    }

    /**
     * 建表参数里声明的默认键（{@code RegistryBuilder#setDefaultKey(...)}），没有声明时是 {@code null}。
     *
     * <p>上游在这一步把 {@code builder.getDefault()} 存进表的 {@code defaultKey} 字段；本仓没有那张表对象，
     * 所以把它交给建表工厂记进 {@code RegistrationDefaults}——那是同一份数据的唯一存放处，
     * {@code getDefaultKey()} 与启动摘要都从那里读。
     */
    private static String defaultKeyOf(RegistryBuilder<?> builder) {
        class_2960 declared = builder.getDefault();
        return declared == null ? null : declared.toString();
    }

    @Override
    public String toString() {
        return "RegistryEvent.NewRegistry";
    }

    /** 上游包内类 {@code NewRegistryEvent.RegistryHolder}：建表后持有注册表的可写单元格（{@link java.util.function.Supplier}）。 */
    static class RegistryHolder<V> implements java.util.function.Supplier<IForgeRegistry<V>> {

        IForgeRegistry<V> registry;

        @Override
        public IForgeRegistry<V> get() {
            return registry;
        }

    private RegistryHolder() {
    }
    }

    /** 上游包内 record {@code NewRegistryEvent.RegistryData}：一条建表请求（builder + 持有者 + 回调）。纯数据。 */
    record RegistryData<V>(RegistryBuilder<V> builder, RegistryHolder<V> registryHolder,
            java.util.function.Consumer<IForgeRegistry<V>> onFill) {

    }
}
