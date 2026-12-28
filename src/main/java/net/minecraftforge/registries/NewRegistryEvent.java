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
 * <p><b>我们造的是什么表</b>：{@link StandaloneForgeRegistry}（按表名持有、同名同实例）。
 * 上游这里造的是 {@code ForgeRegistry}（带装填期、快照、id 映射），我们没有那一套；本事件造出来的表
 * 只回答登记与查询，不参与落盘/同步——{@link RegistryBuilder#getSaveToDisc()} 之类的设置被记住但不生效。
 *
 * <p><b>没有做的事（写在明面上）</b>：
 * <ol>
 *   <li>造出来的表<b>不进</b> {@link RegistryManager}：那个管理器的 getter 返回类型是上游的具体类
 *       {@code ForgeRegistry}，装不下这张独立表。所以模组事后用
 *       {@code RegistryManager.ACTIVE.getRegistry(键)} 去回查会拿到 {@code null}——那是我们还没接上的一段，
 *       不是模组写错了。</li>
 *   <li>本事件我们<b>从不派发</b>（装载期没有「建表阶段」）。模组的订阅会被记下，但不会被执行；
 *       等启动链接上 mod 总线那一刻，这里就是入口。</li>
 *   <li>回调在 {@code create} 调用处<b>立即</b>执行（上游在 {@code fill()} 阶段统一执行）。差异只在于时机：
 *       两种形态下表都已经建好了，回调拿到的都是最终实例。</li>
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
        IForgeRegistry<V> registry = (IForgeRegistry<V>) (IForgeRegistry<?>)
                StandaloneForgeRegistry.of(name.toString());
        // 建表参数里的默认键（上游把 builder.getDefault() 存进表的 defaultKey 字段）。本仓没有那张表对象，
        // 记进 RegistrationDefaults：getDefaultKey() 与启动摘要那一节读的是同一份数据。
        dev.unimute.host.RegistrationDefaults.declareByMod(name.toString(), defaultKeyOf(builder));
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
