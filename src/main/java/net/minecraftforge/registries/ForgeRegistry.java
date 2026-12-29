package net.minecraftforge.registries;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import dev.unimute.host.RegistryBridge;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.minecraft.class_2378;
import net.minecraft.class_2487;
import net.minecraft.class_2540;
import net.minecraft.class_2960;
import net.minecraft.class_5321;
import net.minecraft.class_6880;

/**
 * 一张注册表（对标 Forge 1.20.1 / 47.4.28 的 {@code net.minecraftforge.registries.ForgeRegistry}）。
 *
 * <p>上游 {@code IForgeRegistry} 是接口，{@code RegistryManager#getRegistry} 返回的却是这个<b>具体类</b>
 * ——所以只提供接口不够：模组拿 {@code ForgeRegistry<Item> reg = RegistryManager.ACTIVE.getRegistry(...)}
 * 之后会直接调这个类的方法，方法描述符里写的也是它。我们运行期不能没有这个类型（唯一主导原则：
 * 上游 jar 不进 classpath，这类类型由我们作答）。
 *
 * <h2>两个身份入口，名字不许混用</h2>
 *
 * <ul>
 *   <li>{@link #registryKeyName()}：<b>宿主侧</b>的内部名字（{@code minecraft:item}），返回 {@code String}。
 *       它是 {@code RegistryBridge.REGISTRY_NAME_METHOD} 指向的那个方法——落地台账按它识别表。</li>
 *   <li>{@link #getRegistryName()}：<b>上游面</b>的签名，返回 {@code ResourceLocation}（上游:30）。
 *       同名不同返回类型会让模组链接期 {@code NoSuchMethodError}，所以两者必须分开。</li>
 * </ul>
 *
 * <h2>已实现（逐条对上游）</h2>
 *
 * <p>{@code register(String,V)}、{@code register(ResourceLocation,V)}、{@code containsKey}、{@code containsValue}、
 * {@code isEmpty}、{@code getValue}、{@code getKey}、{@code getResourceKey}、{@code getKeys}、{@code getValues}、
 * {@code getEntries}、{@code getDefaultKey}、{@code getRegistryKey}、{@code getRegistryName}、{@code tags}、
 * 以及 {@code Iterable}（模组 {@code for (var e : ForgeRegistries.ITEMS)} 走的就是它）。
 * 取值一律来自这一次运行的原版注册表；表不在或宿主没挂上时带码抛——那两种情形下的空值会被模组读成
 * 「这个东西不存在」，把我们的视野缺失算成模组数据缺失。
 *
 * <h2>数字 id（{@code getID} 家族）：本次运行内稳定，如实标注</h2>
 *
 * <p>上游在装填期按 id 映射表给每个值分配一个 int（{@code IdMappingEvent} 的来源），
 * <b>我们不做那份映射</b>。所以这里给的是<b>本次运行内</b>按首次问答顺序分配、之后不再变化的代用 id，
 * 只保证「同一个值在同一次运行里恒等 / 不同值不同 id / 不在表里给 -1（上游同样给 -1）」。
 * 它不跨运行稳定，也不与上游的 id 数值一致——这一点写在这里，因为模组若把它持久化到存档，
 * 那就不是我们能保证的语义；跟着它走的分支会拿到一个自洽但非上游数值的 id。
 *
 * <p><b>未实现的成员不声明</b>：{@code bake}/{@code freeze}/{@code unfreeze}/{@code makeSnapshot} 等装填期方法，
 * 以及 {@code setSlaveMap}。不声明意味着模组在 <b>链接期</b>拿到 {@code NoSuchMethodError}，而不是拿到一个
 * 编出来的假值继续跑到别的分支上去崩。
 *
 * <p><b>{@code getCodec()} 与 {@code getHolder*}/{@code getDelegate*} 的落地方式</b>：编解码走
 * {@link ForgeRegistryCodec}（与 {@link StandaloneForgeRegistry} 同一份判据）；Holder 一律问
 * <b>这一次运行的原版注册表</b>的 {@code method_40264(ResourceKey)}（= {@code Registry#getHolder}），
 * 也就是上游 {@code NamespacedWrapper.getHolder} 读的同一份数据。表不存在时上游的
 * {@code Optional.ofNullable(getWrapper())} 给出空，这里同样给空——那是上游「这张表没挂」的真实取值。
 * {@code getDelegate*} 从 Holder 里取 {@code Holder.Reference}：我们不做上游的 {@code delegatesByName}
 * 台账（它由装填期 bind 写入），而注册表里那条记录的 Holder 本来就是 {@code Reference}。
 *
 * @param <T> 注册值类型（{@code Item}、{@code Block}、{@code EntityType} …）
 *
 * <p><b>与模组的优先级</b>：本类是我们<b>主路径上的实现</b>——我们自己的宿主代码会直接调用它；
 * 模组若自带同名类，那一份仍可覆盖（一个名字一个定义者），但本类不是兜底。
 */
public class ForgeRegistry<T> implements IForgeRegistryInternal<T>, IForgeRegistryModifiable<T> {

    /**
     * 上游 {@code private static final Marker REGISTRIES = MarkerManager.getMarker("REGISTRIES")}。
     *
     * <p>这个标记只用来给注册表相关的日志行分类，取值就是同名标记；我们照上游声明成
     * {@code public static final}（access=25），因为缺口表里它是被语料按字段引用的那一面。
     */
    public static final org.apache.logging.log4j.Marker REGISTRIES =
            org.apache.logging.log4j.MarkerManager.getMarker("REGISTRIES");

    /** 这张表的键（{@code minecraft:item}），宿主侧内部名字。 */
    private final String registryName;

    /**
     * 上游同名字段：{@code private final IForgeRegistry.AddCallback<V> add}（{@code javap -p -s} 实测）。
     *
     * <p>模组的 {@code @Accessor("add")} 直接打在这个字段上（PuzzlesLib 的注册表扩展就这么拿）：
     * 不声明它，访问器只能落到「成员不存在」——那会把一条正常声明记成加载器的视野缺口。
     * 我们的装填期还没接（没有任何地方会调这个回调），所以它保持 null，语义与「注册表装填期回调未接线」一致。
     */
    private final IForgeRegistry.AddCallback<T> add;

    /** 标签管理面：懒建、按实例缓存。 */
    private net.minecraftforge.registries.tags.ITagManager<T> tagManager;

    /** 本次运行的数字 id 分配表（见类文档）。只增不改，保证同一次运行内恒等。 */
    private final Map<Object, Integer> numericIds = new LinkedHashMap<>();

    /**
     * 编解码器（上游是同一个字段，建成之后同一个实例）。
     *
     * <p>在构造器里建、不在字段初始化器里建：字段初始化器先于构造器体跑，那时 {@code registryName} 还是 null，
     * 编出来的 codec 会把 {@code null} 写进错误消息里——「表名为什么是 null」这类问题最难查。
     */
    private final Codec<T> codec;

    /** {@code getSlaveMap} 的槽：由 {@code IForgeRegistryInternal#setSlaveMap} 填（装填期那一步我们还没接）。 */
    private final Map<class_2960, Object> slaves = new LinkedHashMap<>();

    /** 历史名 → 现行名（上游在装填期由 {@code addAlias} 填，读存档做 id 重映射时查它）。 */
    private final Map<class_2960, class_2960> aliases = new LinkedHashMap<>();

    /**
     * 被 {@link #remove} / {@link #clear} 拿掉的那些条目（键 → 被拿掉时的值）。
     *
     * <p><b>为什么是一层遮盖而不是真的删</b>：真值来自这一次运行的原版注册表，而 {@code Registry}
     * 没有「删除」这个操作（1.20.1 的注册表只在装填期写入，之后只读）。上游 {@code ForgeRegistry#remove}
     * 是把自己的表条目摘掉；我们能把同一件事做对的唯一位置是<b>本类自己的读路径</b>——
     * 对模组而言「拿掉」的含义就是「以后查不到它」，所以我们在这条路径上不再返回它。
     * 反过来更糟：返回一条我们已经答应删掉的值，模组会以为删除失败了。
     */
    private final Map<class_2960, T> removed = new LinkedHashMap<>();

    /**
     * 构造一张表。
     *
     * <p>可见性是 {@code protected} 而不是 {@code public}：上游的构造器要
     * {@code RegistryManager}/{@code RegistryBuilder} 才能给全参数，而我们这边只有宿主侧的句柄工厂
     * 知道「同一张表必须同一实例」。让任何人随手 new 一张同名的表，正是「同名两个身份」的来源——
     * 模组拿它做身份比较时静默为假，最后记到模组头上。唯一实例由
     * {@code dev.unimute.host.shims.ForgeRegistryHandle#of} 保证。
     */
    protected ForgeRegistry(String registryName) {
        this.registryName = Objects.requireNonNull(registryName, "registryName");
        this.add = null;
        this.codec = new RegistryCodec<>(new ForgeRegistryCodec<>(registryName, this, this::getValue, this::getID));
    }

    /**
     * 上游 {@code ForgeRegistry$RegistryCodec}：本表的编解码器。
     *
     * <p>判据只有一份：{@link ForgeRegistryCodec}——在 {@link ForgeRegistry} 构造器里建好交进来，
     * 这里只是上游内嵌类的形态。上游该类只声明 {@code decode}/{@code encode} 两个成员，
     * 所以这里不覆盖 {@code toString}（那会多出一个模组看得到的可见成员）。
     */
    private static final class RegistryCodec<T> implements Codec<T> {

        private final Codec<T> delegate;

        private RegistryCodec(Codec<T> delegate) {
            this.delegate = delegate;
        }

        @Override
        public <O> DataResult<Pair<T, O>> decode(DynamicOps<O> ops, O input) {
            return delegate.decode(ops, input);
        }

        @Override
        public <O> DataResult<O> encode(T input, DynamicOps<O> ops, O prefix) {
            return delegate.encode(input, ops, prefix);
        }
    }

    /**
     * 这张表的键（{@code minecraft:item}），<b>宿主侧</b>的内部名字。
     *
     * <p>方法名是契约：{@code RegistryBridge} 按这个名字问注册表实例的身份（{@code REGISTRY_NAME_METHOD}）。
     * 上游面的 {@link #getRegistryName()} 是另一个方法，返回 {@code ResourceLocation}。
     */
    public String registryKeyName() {
        return this.registryName;
    }

    /** 这张表的标签管理器；同一个实例永远给同一个管理器。 */
    @Override
    @SuppressWarnings("unchecked")
    public net.minecraftforge.registries.tags.ITagManager<T> tags() {
        net.minecraftforge.registries.tags.ITagManager<T> manager = this.tagManager;
        if (manager == null) {
            manager = (net.minecraftforge.registries.tags.ITagManager<T>)
                    (net.minecraftforge.registries.tags.ITagManager<?>)
                            dev.unimute.host.shims.ForgeTagManager.of(this.registryName);
            this.tagManager = manager;
        }
        return manager;
    }

    @Override
    public class_2960 getRegistryName() {
        return (class_2960) RegistryBridge.identifierOf(namespace(), path());
    }

    @Override
    public class_5321<?> getRegistryKey() {
        return (class_5321<?>) RegistryBridge.registryKeyOf(this.registryName);
    }

    /**
     * 立即注册一个值。
     *
     * <p>上游在这里直接落进注册表。我们的落地要经过总线时机，所以转成延迟项：
     * {@code key} 是 {@code namespace:path}，供应者就是这个值本身。落地失败会带码进报告
     * （{@code DuplicateKey}/{@code NotBootstrapped} 一类），不会静默丢掉。
     */
    @Override
    public void register(String key, T value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        RegistryBridge.deferred(namespaceOf(key), pathOf(key), this, () -> value);
    }

    /** 与 {@link #register(String, Object)} 同一条路径，键已经是标识符。 */
    @Override
    public void register(class_2960 key, T value) {
        Objects.requireNonNull(key, "key");
        register(key.method_12836() + ":" + key.method_12832(), value);
    }

    /**
     * 按标识符查这张表里的值。
     *
     * <p>真值来自<b>这一次运行的原版注册表</b>。上游在这里找不到时返回 {@code null}，模组也照此判空——
     * 所以「表里没有这一条」给 {@code null} 是<b>真实答案</b>，不是我们的降级；
     * 只有「这张表本身不存在」或「宿主还没挂上」才带码抛。
     */
    @Override
    public T getValue(class_2960 key) {
        Objects.requireNonNull(key, "key");
        if (removed.containsKey(key)) {
            return null;
        }
        @SuppressWarnings("unchecked")
        T value = (T) RegistryBridge
                .valueOf(this.registryName, key.method_12836(), key.method_12832())
                .orElse(null);
        return value;
    }

    /** 按值反查标识符；值不在这张表里时给 {@code null}（上游同样如此）。缺失的两种情形见 {@link #getValue}。 */
    @Override
    public class_2960 getKey(T value) {
        Objects.requireNonNull(value, "value");
        if (removed.containsValue(value)) {
            return null;
        }
        return (class_2960) RegistryBridge.keyOf(this.registryName, value).orElse(null);
    }

    /** 上游:39——`getValue` 非空即为包含；两条判据不各写一遍，避免「包含但不取值」。 */
    @Override
    public boolean containsKey(class_2960 key) {
        return getValue(key) != null;
    }

    /** 上游:40——`getKey` 非空即为包含。 */
    @Override
    public boolean containsValue(T value) {
        return getKey(value) != null;
    }

    /** 上游:41。 */
    @Override
    public boolean isEmpty() {
        return getEntries().isEmpty();
    }

    /**
     * 上游:45——这张表的默认项。
     *
     * <p>数据来自 {@code dev.unimute.host.RegistrationDefaults}：上游在 {@code GameData#init()} 里用
     * {@code RegistryBuilder#setDefaultKey(...)} 逐张表声明（{@code minecraft:item → minecraft:air} 这类，
     * 逐条见那个类的 javadoc），构造器把它存进 {@code defaultKey} 字段，本方法原样返回。
     *
     * <p>此前这里<b>无条件返回 {@code null}</b>：模组拿默认键做兜底（{@code getValue(getDefaultKey())}、
     * {@code Objects.requireNonNull(...)}）时，分不清「上游没有默认项」与「我们把声明的那个丢了」，
     * 而后者会让本来正常的模组在我们这边崩。没有默认项的表仍然返回 {@code null}——上游同一取值，
     * 编一个会让 {@code getValue(getDefaultKey())} 静默取到与该表无关的值。
     */
    @Override
    public class_2960 getDefaultKey() {
        String declared = dev.unimute.host.RegistrationDefaults.declaredDefault(this.registryName);
        return declared == null ? null : new class_2960(declared);
    }

    /**
     * 上游:46——键读得出来就给 {@code ResourceKey}，值不在表里则 {@code Optional.empty()}。
     *
     * <p>用 {@link Optional#ofNullable} 链表达「缺席」而不是写一个「读到 null 就 return」的空分支：
     * 分支一存在就等于「静默返回默认值」，那是 SC003 明令要拦的形态。
     */
    @Override
    @SuppressWarnings("unchecked")
    public Optional<class_5321<T>> getResourceKey(T value) {
        return Optional.ofNullable(getKey(value))
                .map(key -> (class_5321<T>) RegistryBridge.resourceKeyOf(this.registryName, key));
    }

    /** 上游:48——全部键，来自同一次读取（与 {@link #getValues()}、{@link #getEntries()} 同一份内容）。 */
    @Override
    public Set<class_2960> getKeys() {
        Set<class_2960> keys = new LinkedHashSet<>();
        for (Map.Entry<class_5321<T>, T> entry : getEntries()) {
            keys.add((class_2960) entry.getKey().method_29177());
        }
        return Set.copyOf(keys);
    }

    /** 上游:49。 */
    @Override
    public Collection<T> getValues() {
        Collection<T> values = new java.util.ArrayList<>();
        for (Map.Entry<class_5321<T>, T> entry : getEntries()) {
            values.add(entry.getValue());
        }
        return java.util.List.copyOf(values);
    }

    /**
     * 上游:50——全部「键 → 值」条目。
     *
     * <p>读的是这张表的 {@code entrySet()}（活视图），随后复制成不可变副本：把活视图交给模组，
     * 模组在遍历中注册新值会抛 {@code ConcurrentModificationException}，而栈顶看起来像模组的问题。
     */
    @Override
    @SuppressWarnings("unchecked")
    public Set<Map.Entry<class_5321<T>, T>> getEntries() {
        Set<Map.Entry<class_5321<T>, T>> entries = new LinkedHashSet<>();
        for (Object raw : RegistryBridge.entriesOf(this.registryName)) {
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) raw;
            if (removed.containsKey((class_2960) ((class_5321<?>) entry.getKey()).method_29177())) {
                continue;
            }
            entries.add(Map.entry((class_5321<T>) entry.getKey(), (T) entry.getValue()));
        }
        return Set.copyOf(entries);
    }

    /** 上游继承自 {@code Iterable<V>}（上游:27）：模组 {@code for (var e : ForgeRegistries.ITEMS)} 走这里。 */
    @Override
    public Iterator<T> iterator() {
        return new ForgeRegistry$1<>(this);
    }

    // ---- 编解码与 Holder（上游:55-95） ----

    /** 上游:55——本表的编解码器；同一个实例永远同一个（模组会把它存进静态字段）。 */
    @Override
    public Codec<T> getCodec() {
        return this.codec;
    }

    /**
     * 上游:63——按 {@code ResourceKey} 取这条记录在本表里的 {@code Holder}。
     *
     * <p>数据源是这一次运行的原版注册表自身的 {@code method_40264(ResourceKey)}（{@code Registry#getHolder}），
     * 与上游 {@code NamespacedWrapper} 读的是同一份。表没挂上时上游的 {@code Optional.ofNullable(getWrapper())}
     * 给空，这里同样给空。
     */
    @Override
    public Optional<class_6880<T>> getHolder(class_5321<T> key) {
        Objects.requireNonNull(key, "key");
        return registryOfThisTable().flatMap(registry -> registry.method_40264(key));
    }

    /** 上游:65——按标识符取 Holder；条目不在表里时上游的包装注册表给空，这里同样给空。 */
    @Override
    public Optional<class_6880<T>> getHolder(class_2960 key) {
        Objects.requireNonNull(key, "key");
        return Optional.ofNullable(getValue(key)).flatMap(this::getHolder);
    }

    /** 上游:67——按值取 Holder；先按值反查键，再按键取。 */
    @Override
    public Optional<class_6880<T>> getHolder(T value) {
        Objects.requireNonNull(value, "value");
        return getResourceKey(value).flatMap(this::getHolder);
    }

    /** 上游:80。 */
    @Override
    public Optional<class_6880.class_6883<T>> getDelegate(class_5321<T> key) {
        return getHolder(key).flatMap(ForgeRegistry::referenceOrEmpty);
    }

    /** 上游:82——没有就抛；异常类型与句式照抄上游。 */
    @Override
    public class_6880.class_6883<T> getDelegateOrThrow(class_5321<T> key) {
        return getDelegate(key).orElseThrow(() -> new IllegalArgumentException(
                "No delegate exists for key " + key));
    }

    /** 上游:84。 */
    @Override
    public Optional<class_6880.class_6883<T>> getDelegate(class_2960 key) {
        return getHolder(key).flatMap(ForgeRegistry::referenceOrEmpty);
    }

    /** 上游:86。 */
    @Override
    public class_6880.class_6883<T> getDelegateOrThrow(class_2960 key) {
        return getDelegate(key).orElseThrow(() -> new IllegalArgumentException(
                "No delegate exists for key " + key));
    }

    /** 上游:88。 */
    @Override
    public Optional<class_6880.class_6883<T>> getDelegate(T value) {
        return getHolder(value).flatMap(ForgeRegistry::referenceOrEmpty);
    }

    /** 上游:90。 */
    @Override
    public class_6880.class_6883<T> getDelegateOrThrow(T value) {
        return getDelegate(value).orElseThrow(() -> new IllegalArgumentException(
                "No delegate exists for value " + value));
    }

    /** 上游:95——上游没挂过这个名字时给 {@code null}；接口上没有写入口，所以这里恒为 {@code null}。 */
    @Override
    @SuppressWarnings("unchecked")
    public <S> S getSlaveMap(class_2960 name, Class<S> type) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        synchronized (this.slaves) {
            return (S) this.slaves.get(name);
        }
    }

    /** 把 Holder 折成 {@code Holder.Reference}（上游的 {@code delegatesByName} 装的正是这个类型）。 */
    @SuppressWarnings("unchecked")
    private static <T> Optional<class_6880.class_6883<T>> referenceOrEmpty(class_6880<T> holder) {
        return holder instanceof class_6880.class_6883<?> reference
                ? Optional.of((class_6880.class_6883<T>) reference)
                : Optional.empty();
    }

    /**
     * 这一次运行里本表对应的原版注册表实例；没有这张表时给空（上游此时 {@code getWrapper()==null}）。
     *
     * <p>取回的实例就是宿主加载器里的 {@code net.minecraft.class_2378}，与 {@link #getValue} 读的是同一个对象，
     * 所以「Holder 里的值」与「getValue 的值」不会来自两次不同的读取。
     */
    @SuppressWarnings("unchecked")
    private Optional<class_2378<T>> registryOfThisTable() {
        return RegistryBridge.registryByName(this.registryName).map(raw -> (class_2378<T>) raw);
    }

    /**
     * 上游:159 附近——登记一个历史名别名（旧版本用过的注册名 → 现行名）。
     *
     * <p>上游的判据两条：表已经锁定时抛 {@code IllegalStateException("Attempted to register the alias %s -> %s too late")}；
     * 别名自反（{@code from.equals(to)}）时只警告、不写表。我们<b>没有锁定阶段</b>（表从建出来那一刻就是可查的），
     * 所以第一条在这里不会发生——真锁定的接口我们也没有，故不假造一个锁定状态位。第二条照做：不写自反别名。
     *
     * <p><b>别名什么时候被查</b>：上游在「读存档、比对 id 映射表」那一步用它们把旧名翻成新名（{@code IdMappingEvent}）。
     * 我们没有那一步，所以别名现在只是被记下来（{@code toString} 里能看到几条）——<b>它不影响 {@code getValue}</b>，
     * 与上游一致：上游的普通查询也不查别名。
     */
    public void addAlias(class_2960 from, class_2960 to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (!from.equals(to)) {
            synchronized (this.aliases) {
                this.aliases.put(from, to);
            }
        }
    }

    /**
     * 上游:230 附近——按标识符取<b>原始值</b>（不经接口转换），并沿别名链找到现行名。
     *
     * <p>上游字节：先查 {@code names}，再顺着 {@code aliases} 一直走到没有下一条；取值仍是这张表里的那个
     * 对象。我们照做——别名链走 {@link #resolveAlias}（带跳数上限防自环），取值走 {@link #getValue}
     * 这一次运行的原版注册表。表里没有这一条时给 {@code null}：那是上游同一取值（{@code names.get}
     * 给 null），不是我们编出来的缺席。
     */
    public Object getRaw(class_2960 key) {
        Objects.requireNonNull(key, "key");
        return getValue(resolveAlias(key));
    }

    /** 别名链：上游沿 {@code aliases} 一路 get 到没有下一条为止；上限只用来兜住自环。 */
    private class_2960 resolveAlias(class_2960 key) {
        class_2960 current = key;
        for (int hop = 0; hop < MAX_ALIAS_HOPS; hop++) {
            class_2960 next;
            synchronized (this.aliases) {
                next = this.aliases.getOrDefault(current, current);
            }
            if (next.equals(current)) {
                break;
            }
            current = next;
        }
        return current;
    }

    /** 别名链的跳数上限：正常数据里链很短（旧名 → 现行名一两跳），上限只用来兜住自环。 */
    private static final int MAX_ALIAS_HOPS = 16;

    /**
     * 上游:218 附近——解冻这张表（{@link #freeze()} 的另一半）。
     *
     * <p>上游把自己标回未冻结并解锁包装器。我们同样没有那个阶段（见 {@link #freeze()} 的理由），
     * 所以这里也带码抛：如果只让 freeze 抛、unfreeze 静默，调用方会以为「解冻成功了」。
     */
    public void unfreeze() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 垫片未实现 net.minecraftforge.registries.ForgeRegistry#unfreeze()："
                        + "上游解冻的是「装填期结束」这个阶段，本宿主没有装填期锁定阶段（与 freeze() 同一条理由）；"
                        + "这是加载器的能力缺口（我方债），不是模组写错。看到本异常说明有代码直接调了它");
    }

    /**
     * 上游:2xx 附近——给这张表拍一张 id 映射快照（服务端同步给客户端的就是它）。
     *
     * <p>上游把 {@code ids} 全表灌进去、把 {@code aliases}/{@code blocked}/{@code overrides} 抄进去。
     * 我们照做前三条的对应部分：{@code ids} 来自本次运行的代用 id 表（见类文档，只保证同一次运行内稳定），
     * {@code aliases} 抄别名字典，{@code blocked} 空（我们不做「封禁 id」）、{@code overrides} 空
     * （没有 {@code getOverrideOwners()} 那份台账）。**空就是空**：上游在没有被改过的表上也给空。
     * 序列化（{@code getPacketData}/{@code write}/{@code read}）带码抛，见 {@link Snapshot}。
     */
    public Snapshot makeSnapshot() {
        Snapshot snapshot = new Snapshot();
        synchronized (this.numericIds) {
            for (Map.Entry<Object, Integer> entry : this.numericIds.entrySet()) {
                snapshot.ids.put((class_2960) entry.getKey(), entry.getValue().intValue());
            }
        }
        synchronized (this.aliases) {
            snapshot.aliases.putAll(this.aliases);
        }
        return snapshot;
    }

    /**
     * 上游 {@code ForgeRegistry$Snapshot}：一张表的 id 映射快照。
     *
     * <p>成员面按上游字节逐条声明（四个字段 + 构造器 + 四个方法），少一条模组就在链接期
     * {@code NoSuchFieldError}/{@code NoSuchMethodError}。序列化那三个带码抛：我们不做 id 映射同步，
     * 编一个空包会让对端以为「这张表是空的」，比抛更坏。
     */
    public static class Snapshot {

        /** 旧名 → 现行名（上游同名字段，public final）。 */
        public final Map<class_2960, class_2960> aliases = new LinkedHashMap<>();

        /** 被封禁的 id（上游同名字段；我们不做封禁，故恒空）。 */
        public final it.unimi.dsi.fastutil.ints.IntSet blocked =
                new it.unimi.dsi.fastutil.ints.IntOpenHashSet();

        /** 标识符 → 数字 id（上游同名字段）。 */
        public final Object2IntMap<class_2960> ids =
                new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<>();

        /** 被谁改过这条 id（上游同名字段；我们没有那份台账，故恒空）。 */
        public final Map<class_2960, String> overrides = new LinkedHashMap<>();

        public Snapshot() {
        }

        /** 上游：把快照写成网络包（{@code FriendlyByteBuf}）。未实现——见类注释。 */
        public synchronized class_2540 getPacketData() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 net.minecraftforge.registries.ForgeRegistry$Snapshot#getPacketData()："
                            + "上游把 id 映射快照写进 FriendlyByteBuf 再同步给客户端，而本宿主没有 id 映射同步链路；"
                            + "这是加载器的能力缺口（我方债），不是模组写错。看到本异常说明有代码直接调了它");
        }

        /** 上游：从 NBT 读回一张快照。未实现——见类注释。 */
        public static Snapshot read(class_2487 tag) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 net.minecraftforge.registries.ForgeRegistry$Snapshot#read(CompoundTag)："
                            + "上游从存档 NBT 读回 id 映射快照，而本宿主不做 id 映射持久化；"
                            + "这是加载器的能力缺口（我方债），不是模组写错");
        }

        /** 上游：从网络包读回一张快照。未实现——见类注释。 */
        public static Snapshot read(class_2540 buffer) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 net.minecraftforge.registries.ForgeRegistry$Snapshot#read(FriendlyByteBuf)："
                            + "上游从网络包读回 id 映射快照，而本宿主没有 id 映射同步链路；"
                            + "这是加载器的能力缺口（我方债），不是模组写错");
        }

        /** 上游：把快照写成 NBT。未实现——见类注释。 */
        public class_2487 write() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 net.minecraftforge.registries.ForgeRegistry$Snapshot#write()："
                            + "上游把 id 映射快照写成 CompoundTag 存进存档，而本宿主不做 id 映射持久化；"
                            + "这是加载器的能力缺口（我方债），不是模组写错");
        }
    }

    /**
     * 上游:28x 附近——按世界存档里的 id 映射表重排这张表（装填期读档那一步）。
     *
     * <p>上游要先比对旧表的 {@code getIDRaw}、把不一致的记成 {@code IdMappingEvent$IdRemapping}、
     * 再按 overrides 走「谁改了这条 id」的台账。这三样我们都没有：{@code IdMappingEvent$IdRemapping}
     * 整个缺席，id 是本次运行内按问答顺序发的代用值（见类文档），没有「世界里那个 id」可比。
     * 所以带码抛——空转会让读档后的 id 与存档对不上，而模组会把错位当成自己的数据坏了。
     */
    public void loadIds(Object2IntMap<class_2960> ids, Map<class_2960, ?> slots, Object2IntMap<class_2960> overrides,
            Map<class_2960, ?> modified, ForgeRegistry<T> old, class_2960 name) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 垫片未实现 net.minecraftforge.registries.ForgeRegistry#loadIds"
                        + "(Object2IntMap, Map, Object2IntMap, Map, ForgeRegistry, ResourceLocation)："
                        + "上游要按世界存档的 id 映射表重排本表并把不一致记成 IdMappingEvent$IdRemapping，"
                        + "而那个类型与那份读档台账本宿主都没有；这是加载器的能力缺口（我方债），不是模组写错。"
                        + "registry=" + name);
    }

    /**
     * 上游:26x 附近——把「世界里读到的 id 但本地表里没有」的那一批包成事件，让模组认领。
     *
     * <p>上游逐条：{@code pool = RegistryManager.ACTIVE.getRegistry(name)}，再为每个
     * {@code (键, id)} 建一条 {@code MissingMappingsEvent$Mapping(this, pool, 键, id)}，最后用
     * {@code ResourceKey.createRegistryKey(name)} 当事件键。这里逐句照做；池表缺席时上游同样把 {@code null}
     * 当 pool 传下去（{@code Mapping} 只在模组真调 {@code remap} 时才用它），我们不给它编一张假表。
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public MissingMappingsEvent getMissingEvent(class_2960 name, Object2IntMap<class_2960> missing) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(missing, "missing");
        ForgeRegistry<?> pool = RegistryManager.ACTIVE.getRegistry(name);
        List<MissingMappingsEvent.Mapping<?>> mappings = new ArrayList<>();
        for (Object2IntMap.Entry<class_2960> entry : missing.object2IntEntrySet()) {
            mappings.add(new MissingMappingsEvent.Mapping(pool, pool, entry.getKey(), entry.getIntValue()));
        }
        class_5321 key = class_5321.method_29180(name);
        return new MissingMappingsEvent(key, this, mappings);
    }

    /**
     * 上游:210 附近——冻结这张表（装填期结束）。
     *
     * <p>上游做两件事：把自己标成 frozen，再锁住原版注册表的包装器。本宿主<b>没有装填期锁定阶段</b>
     * （见 {@link #isLocked()}：这张表从建出来那一刻就是可查可改的，我们也不假装它有锁），
     * 所以这里带码抛而不是只置一个状态位：置位会让 {@link #isLocked()} 答 {@code true}，而
     * {@code register(...)} 照样写得进去——同一个事实两处口径相反，比缺成员更难查。
     */
    public void freeze() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 垫片未实现 net.minecraftforge.registries.ForgeRegistry#freeze()："
                        + "上游冻结的是「装填期结束」这个阶段，本宿主没有装填期锁定阶段，也没有原版注册表包装器可锁；"
                        + "这是加载器的能力缺口（我方债），不是模组写错。看到本异常说明有代码直接调了它");
    }

    /**
     * 上游:200 附近——装填期把这张表「烘焙」好。
     *
     * <p>上游字节只有一句：{@code if (bakeCallback != null) bakeCallback.onBake(this, stage)}。
     * 本宿主不安装 {@code IForgeRegistry.BakeCallback}（表的内容就是这一次运行的原版注册表，
     * 没有需要终态化的从属表），所以上游在同样配置下也是空操作。**留空而不是抛**：抛会把
     * 「装填期走完了」这一步炸在一个上游也不会做的事上，而调用方看起来会像我们坏了。
     * 将来真接了 BakeCallback，这里就补那一句转调。
     */
    public void bake() {
    }

    // ---- 数字 id（见类文档：本次运行内稳定、非上游数值） ----

    /** 上游:247——这个值在本表的数字 id；不在表里给 {@code -1}（上游同样如此）。 */
    public int getID(T value) {
        class_2960 key = getKey(value);
        return key == null ? -1 : idOf(key);
    }

    /** 上游:254——这个标识符在本表的数字 id；不在表里给 {@code -1}。 */
    public int getID(class_2960 key) {
        Objects.requireNonNull(key, "key");
        return containsKey(key) ? idOf(key) : -1;
    }

    /** 上游 {@code IForgeRegistryInternal#setSlaveMap}：往这张表的从属槽里放一个对象。 */
    @Override
    public void setSlaveMap(class_2960 name, Object obj) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(obj, "obj");
        synchronized (this.slaves) {
            this.slaves.put(name, obj);
        }
    }

    /**
     * 上游 {@code IForgeRegistryInternal#register(int, ResourceLocation, V)}：带显式数字 id 登记。
     *
     * <p>先把「这个键的数字 id」定成传入的那个值（上游装填期的语义），再走普通登记路径落地。
     * 已有分配不动：我们的 id 只保证「同一次运行内同一个键同一个 id」，见类文档。
     */
    @Override
    public void register(int id, class_2960 key, T value) {
        Objects.requireNonNull(key, "key");
        synchronized (this.numericIds) {
            this.numericIds.putIfAbsent(key, id);
        }
        register(key, value);
    }

    /** 上游:268——按数字 id 反查值；没有这一格给 {@code null}。 */
    @Override
    public T getValue(int id) {
        for (Map.Entry<Object, Integer> entry : this.numericIds.entrySet()) {
            if (entry.getValue() == id) {
                @SuppressWarnings("unchecked")
                T value = (T) RegistryBridge.valueOf(this.registryName,
                        ((class_2960) entry.getKey()).method_12836(),
                        ((class_2960) entry.getKey()).method_12832()).orElse(null);
                return value;
            }
        }
        return null;
    }

    /** 上游:274——按数字 id 反查键；没有这一格给 {@code null}。 */
    public class_5321<T> getKey(int id) {
        for (Map.Entry<Object, Integer> entry : this.numericIds.entrySet()) {
            if (entry.getValue() == id) {
                @SuppressWarnings("unchecked")
                class_5321<T> key = (class_5321<T>) RegistryBridge
                        .resourceKeyOf(this.registryName, entry.getKey());
                return key;
            }
        }
        return null;
    }

    /**
     * 分配（或取回）一个标识符的代用 id：按首次问答顺序递增，同一次运行内不再变化。
     *
     * <p>用 {@link Map#computeIfAbsent} 而不是「先 contains 再 put」：后者在并发注册下会给出两个 id，
     * 而它们都自称是对的。顺序本身不重要（模组只做恒等比较与查表），稳定性才是。
     */
    private int idOf(Object key) {
        synchronized (this.numericIds) {
            return this.numericIds.computeIfAbsent(key, ignored -> this.numericIds.size());
        }
    }

    @Override
    public String toString() {
        return "ForgeRegistry[" + this.registryName + " aliases=" + aliasCount() + "]";
    }

    /** 记下的别名条数（诊断用：{@code toString} 读它，模组面不暴露）。 */
    private int aliasCount() {
        synchronized (this.aliases) {
            return this.aliases.size();
        }
    }

    // ---- IForgeRegistryModifiable（上游:64-66 那一族） ----

    /**
     * 上游:64——清空整张表。
     *
     * <p>落法是「把当前看得见的每一条都记进 {@link #removed}」：原版注册表没有删除操作（见那个字段的注释），
     * 而「清空」对模组的全部含义就是「之后查不到任何一条」，我们就在读路径上兑现它。
     * 合法状态下不会被调用（上游要 {@code isLocked()} 为假才允许），此时表本来就可查可改。
     */
    @Override
    public void clear() {
        for (class_2960 key : getKeys()) {
            T value = getValue(key);
            if (value != null) {
                removed.put(key, value);
            }
        }
    }

    /**
     * 上游:65——拿掉一条，返回被拿掉的值；本来就没有则 {@code null}（上游同一取值）。
     *
     * <p>「拿掉」落在 {@link #removed} 里，读路径随后不再返回它——对模组来说这就是删除。
     * 真实原因见 {@link #removed} 的注释：原版注册表在 1.20.1 里只写不删，我们不做假的"已删除"。
     */
    @Override
    public T remove(class_2960 key) {
        Objects.requireNonNull(key, "key");
        T value = getValue(key);
        if (value != null) {
            removed.put(key, value);
        }
        return value;
    }

    /**
     * 上游:66——表是否已锁定。
     *
     * <p>恒 {@code false}：本宿主<b>没有锁定阶段</b>（{@code addAlias} 的注释里已经写过同一件事，
     * 那里因此没有假造锁定状态位）。这里给 {@code false} 是一条真事实——这张表确实可以被改；
     * 给 {@code true} 才是编的，而且会让模组跳过它确实做得到的修改，症状是"删除没生效"却没有任何报错。
     */
    @Override
    public boolean isLocked() {
        return false;
    }

    private String namespace() {
        return namespaceOf(this.registryName);
    }

    private String path() {
        return pathOf(this.registryName);
    }

    private static String namespaceOf(String key) {
        int colon = key.indexOf(':');
        if (colon <= 0) {
            throw new IllegalArgumentException("注册表名必须是 namespace:path，收到: " + key);
        }
        return key.substring(0, colon);
    }

    private static String pathOf(String key) {
        int colon = key.indexOf(':');
        if (colon <= 0 || colon == key.length() - 1) {
            throw new IllegalArgumentException("注册表名必须是 namespace:path，收到: " + key);
        }
        return key.substring(colon + 1);
    }

    /** 上游包内 record {@code ForgeRegistry.DumpRow}：{@code /forge dump} 输出的一行（id / key / value）。纯数据。 */
    record DumpRow(String id, String key, String value) {

    }

    /** 上游包内 record {@code ForgeRegistry.OverrideOwner}：被别的模组改写归属的注册项（owner + key）。纯数据。 */
    record OverrideOwner<V>(String owner, net.minecraft.class_5321<V> key) {

    }
    // region forge1211gen2 net/minecraftforge/registries/ForgeRegistry
    public java.lang.Object getSlaveMap(net.minecraftforge.registries.IForgeRegistry.SlaveKey key) {
        synchronized (this.slaves) {
            return this.slaves.get(key.name());
        }
    }

    public void setSlaveMap(net.minecraftforge.registries.IForgeRegistry.SlaveKey key, java.lang.Object value) {
        synchronized (this.slaves) {
            this.slaves.put(key.name(), value);
        }
    }
    // endregion forge1211gen2
}
