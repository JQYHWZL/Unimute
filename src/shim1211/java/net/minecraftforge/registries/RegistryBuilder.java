package net.minecraftforge.registries;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.class_2960;

/**
 * 建表参数（对标 Forge 1.20.1-47.4.28 的 {@code net.minecraftforge.registries.RegistryBuilder}，
 * 公开面逐条按 {@code javap -p -s} 对齐；默认值按上游 {@code <init>} 的字节码逐条抄）。
 *
 * <p>模组的固定写法是
 * {@code new RegistryBuilder<X>().setName(new ResourceLocation(MODID, "x")).setDefaultKey(...).disableSaving()}，
 * 然后交给 {@code NewRegistryEvent#create(...)}。所以这批 setter 必须<b>真的把值存下来</b>——存不下来的话，
 * {@code getSaveToDisc()} 这类 getter 会答一个与设置相反的值，而调用方按它决定要不要落盘。
 *
 * <p><b>回调槽（2026-12-23 补齐）</b>：{@code onAdd/onClear/onCreate/onValidate/onBake/missing} 与五个
 * {@code add(...)} 重载、{@code set(MissingFactory)}、{@code addCallback(Object)}、六个 getter 都已声明。
 * 形参/返回值是 {@code IForgeRegistry} 的六个嵌套接口（本仓已声明），六个槽都带**空实现初值**——
 * 上游的 getter 紧接着被 {@code .onBake(...)} 这样直接调用，返回 null 会把「没人装回调」变成模组侧 NPE。
 * 缺省 {@code MissingFactory} 的 {@code createMissing} 返回 null，那正是「没有占位对象」的语义。
 *
 * <p><b>仍没声明的成员</b>：{@code intrusiveHolderCallback}（要 {@code IForgeRegistry$IntrusiveHolderCallback}
 * 与 intrusive holder 台账，我们都没有）与 {@code create()}（包内方法，上游靠它造真表；
 * 我们造表的入口在 {@link NewRegistryEvent}）。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class RegistryBuilder<T> {

    /**
     * 上游 {@code MAX_ID = Integer.MAX_VALUE - 1}（字节码 {@code 2147483646}）。
     *
     * <p>为什么不是 {@code MAX_VALUE}：上游把 -1 与 {@code MAX_VALUE} 留作哨兵（{@code IdMappingEvent} 两侧
     * 的边界），注册项可用区间是 {@code [0, MAX_ID]}。
     */
    private static final int MAX_ID = Integer.MAX_VALUE - 1;

    private class_2960 registryName;

    private class_2960 optionalDefaultKey;

    private int minId = 0;

    private int maxId = MAX_ID;

    private final Set<class_2960> legacyNames = new LinkedHashSet<>();

    private boolean saveToDisc = true;

    private boolean sync = true;

    /** 上游默认是 {@code true}：允许注册项覆盖同 id 的旧项，除非显式 {@code disableOverrides()}。 */
    private boolean allowOverrides = true;

    private boolean allowModifications = false;

    private boolean hasWrapper = false;

    public RegistryBuilder() {}

    /** 上游 {@code of()}：不设名字的构造器（随后由 {@code setName} 补）。 */
    public static <T> RegistryBuilder<T> of() {
        return new RegistryBuilder<>();
    }

    /** 上游 {@code of(String)}：把整串当 {@code namespace:path} 解析。 */
    public static <T> RegistryBuilder<T> of(String registryName) {
        Objects.requireNonNull(registryName, "registryName");
        return new RegistryBuilder<T>().setName(class_2960.method_60654(registryName));
    }

    /** 上游 {@code of(ResourceLocation)}。 */
    public static <T> RegistryBuilder<T> of(class_2960 registryName) {
        return new RegistryBuilder<T>().setName(registryName);
    }

    /** 表名；上游同名 setter。 */
    public RegistryBuilder<T> setName(class_2960 name) {
        this.registryName = Objects.requireNonNull(name, "name");
        return this;
    }

    /** 可用 id 区间；上游在这里做 {@code max(min,0)} 与 {@code min(max, MAX_ID)} 的收口。 */
    public RegistryBuilder<T> setIDRange(int min, int max) {
        this.minId = Math.max(min, 0);
        this.maxId = Math.min(max, MAX_ID);
        return this;
    }

    /** 上游实现就是 {@code setIDRange(0, max)}。 */
    public RegistryBuilder<T> setMaxID(int max) {
        return setIDRange(0, max);
    }

    /** 默认项（上游只在特定表上用；我们的句柄按 {@code getDefaultKey()} 回答）。 */
    public RegistryBuilder<T> setDefaultKey(class_2960 key) {
        this.optionalDefaultKey = key;
        return this;
    }

    public RegistryBuilder<T> disableSaving() {
        this.saveToDisc = false;
        return this;
    }

    public RegistryBuilder<T> disableSync() {
        this.sync = false;
        return this;
    }

    public RegistryBuilder<T> disableOverrides() {
        this.allowOverrides = false;
        return this;
    }

    public RegistryBuilder<T> allowModification() {
        this.allowModifications = true;
        return this;
    }

    /** 上游：登记一个历史名（旧版本用过的表名）。 */
    public RegistryBuilder<T> legacyName(String name) {
        Objects.requireNonNull(name, "name");
        return legacyName(class_2960.method_60654(name));
    }

    /** 同 {@link #legacyName(String)}，标识符由调用方给。 */
    public RegistryBuilder<T> legacyName(class_2960 name) {
        this.legacyNames.add(Objects.requireNonNull(name, "name"));
        return this;
    }

    /** 上游：标记「这张表要带包装注册表」（同时置位 {@code hasWrapper}）。 */
    public RegistryBuilder<T> hasTags() {
        return hasWrapper();
    }

    /** 上游包内方法：置位 {@code hasWrapper}。 */
    RegistryBuilder<T> hasWrapper() {
        this.hasWrapper = true;
        return this;
    }

    // ---- 装填期回调（上游 IForgeRegistry 的六个嵌套接口；本仓已声明这六个类型） ----
    //
    // 六个字段都带**空实现初值**：上游的 getter 从不返回 null（调用方直接
    // getAdd().onAdd(...)），返回 null 会把「没人装回调」变成模组侧的 NPE。
    // MissingFactory 的默认实现返回 null —— 那正是「没有占位对象」这条真实语义。

    private IForgeRegistry.AddCallback<T> addCallback = (owner, stage, id, key, obj, oldObj) -> {
    };

    private IForgeRegistry.ClearCallback<T> clearCallback = (owner, stage) -> {
    };

    private IForgeRegistry.CreateCallback<T> createCallback = (owner, stage) -> {
    };

    private IForgeRegistry.ValidateCallback<T> validateCallback = (owner, stage, id, key, obj) -> {
    };

    private IForgeRegistry.BakeCallback<T> bakeCallback = (owner, stage) -> {
    };

    private IForgeRegistry.MissingFactory<T> missingFactory = (key, isNetwork) -> null;

    /** 上游：装「登记时」回调，链式返回自己。 */
    public RegistryBuilder<T> onAdd(IForgeRegistry.AddCallback<T> callback) {
        this.addCallback = Objects.requireNonNull(callback, "callback");
        return this;
    }

    /** 上游：装「清空时」回调。 */
    public RegistryBuilder<T> onClear(IForgeRegistry.ClearCallback<T> callback) {
        this.clearCallback = Objects.requireNonNull(callback, "callback");
        return this;
    }

    /** 上游：装「创建时」回调。 */
    public RegistryBuilder<T> onCreate(IForgeRegistry.CreateCallback<T> callback) {
        this.createCallback = Objects.requireNonNull(callback, "callback");
        return this;
    }

    /** 上游：装「校验时」回调。 */
    public RegistryBuilder<T> onValidate(IForgeRegistry.ValidateCallback<T> callback) {
        this.validateCallback = Objects.requireNonNull(callback, "callback");
        return this;
    }

    /** 上游：装「烘焙时」回调。 */
    public RegistryBuilder<T> onBake(IForgeRegistry.BakeCallback<T> callback) {
        this.bakeCallback = Objects.requireNonNull(callback, "callback");
        return this;
    }

    /** 上游：装「缺号造占位」的工厂。 */
    public RegistryBuilder<T> missing(IForgeRegistry.MissingFactory<T> factory) {
        this.missingFactory = Objects.requireNonNull(factory, "factory");
        return this;
    }

    /** 上游 {@code add(AddCallback)}：与 {@link #onAdd} 同一个槽（上游就是转调）。 */
    public RegistryBuilder<T> add(IForgeRegistry.AddCallback<T> callback) {
        return onAdd(callback);
    }

    /** 上游 {@code add(ClearCallback)}。 */
    public RegistryBuilder<T> add(IForgeRegistry.ClearCallback<T> callback) {
        return onClear(callback);
    }

    /** 上游 {@code add(CreateCallback)}。 */
    public RegistryBuilder<T> add(IForgeRegistry.CreateCallback<T> callback) {
        return onCreate(callback);
    }

    /** 上游 {@code add(ValidateCallback)}。 */
    public RegistryBuilder<T> add(IForgeRegistry.ValidateCallback<T> callback) {
        return onValidate(callback);
    }

    /** 上游 {@code add(BakeCallback)}。 */
    public RegistryBuilder<T> add(IForgeRegistry.BakeCallback<T> callback) {
        return onBake(callback);
    }

    /** 上游 {@code set(MissingFactory)}：与 {@link #missing} 同一个槽（上游就是转调）。 */
    public RegistryBuilder<T> set(IForgeRegistry.MissingFactory<T> factory) {
        return missing(factory);
    }

    /**
     * 上游 {@code addCallback(Object)}：按 {@code instanceof} 把回调派到对应的槽。
     *
     * <p>六个类型一个都不匹配时**抛** {@link IllegalArgumentException}（上游那句
     * {@code Cannot register … as a callback} 的实际作用）：静默忽略等于告诉调用方「装上了」，
     * 而它的回调永远不会被调用。
     */
    @SuppressWarnings("unchecked")
    public RegistryBuilder<T> addCallback(Object callback) {
        Objects.requireNonNull(callback, "callback");
        if (callback instanceof IForgeRegistry.AddCallback) {
            return onAdd((IForgeRegistry.AddCallback<T>) callback);
        }
        if (callback instanceof IForgeRegistry.ClearCallback) {
            return onClear((IForgeRegistry.ClearCallback<T>) callback);
        }
        if (callback instanceof IForgeRegistry.CreateCallback) {
            return onCreate((IForgeRegistry.CreateCallback<T>) callback);
        }
        if (callback instanceof IForgeRegistry.ValidateCallback) {
            return onValidate((IForgeRegistry.ValidateCallback<T>) callback);
        }
        if (callback instanceof IForgeRegistry.BakeCallback) {
            return onBake((IForgeRegistry.BakeCallback<T>) callback);
        }
        if (callback instanceof IForgeRegistry.MissingFactory) {
            return missing((IForgeRegistry.MissingFactory<T>) callback);
        }
        throw new IllegalArgumentException("Cannot register " + callback
                + " as a callback：本方法的六个槽只认 IForgeRegistry 的 AddCallback/ClearCallback/CreateCallback/"
                + "ValidateCallback/BakeCallback/MissingFactory，收到 " + callback.getClass().getName());
    }

    /** 上游 {@code getAdd()}：没装过时给空实现（不返回 null）。 */
    public IForgeRegistry.AddCallback<T> getAdd() {
        return this.addCallback;
    }

    /** 上游 {@code getClear()}。 */
    public IForgeRegistry.ClearCallback<T> getClear() {
        return this.clearCallback;
    }

    /** 上游 {@code getCreate()}。 */
    public IForgeRegistry.CreateCallback<T> getCreate() {
        return this.createCallback;
    }

    /** 上游 {@code getValidate()}。 */
    public IForgeRegistry.ValidateCallback<T> getValidate() {
        return this.validateCallback;
    }

    /** 上游 {@code getBake()}。 */
    public IForgeRegistry.BakeCallback<T> getBake() {
        return this.bakeCallback;
    }

    /** 上游 {@code getMissingFactory()}：没装过时给「没有占位对象」的工厂（{@code createMissing} 返回 null）。 */
    public IForgeRegistry.MissingFactory<T> getMissingFactory() {
        return this.missingFactory;
    }

    /** 默认项的标识符；没设过时是 {@code null}（上游同样如此）。 */
    public class_2960 getDefault() {
        return this.optionalDefaultKey;
    }

    public int getMinId() {
        return this.minId;
    }

    public int getMaxId() {
        return this.maxId;
    }

    public boolean getAllowOverrides() {
        return this.allowOverrides;
    }

    public boolean getAllowModifications() {
        return this.allowModifications;
    }

    public boolean getSaveToDisc() {
        return this.saveToDisc;
    }

    public boolean getSync() {
        return this.sync;
    }

    /** 历史名（上游返回可读集合；这里给不可变副本，模组改它不会改到本对象）。 */
    public Set<class_2960> getLegacyNames() {
        return Set.copyOf(this.legacyNames);
    }

    /** 这张表要带包装注册表（上游包内 getter）。 */
    boolean getHasWrapper() {
        return this.hasWrapper;
    }

    /**
     * 表名（上游没有这个 getter：它是包内字段，装填期由 {@code NewRegistryEvent} 直接读）。
     *
     * <p>我们把它做成包内方法，让 {@link NewRegistryEvent} 不必复制字段；对外仍不可见。
     */
    class_2960 name() {
        return this.registryName;
    }

    @Override
    public String toString() {
        return "RegistryBuilder[" + this.registryName + " min=" + this.minId + " max=" + this.maxId
                + " save=" + this.saveToDisc + " sync=" + this.sync + " overrides=" + this.allowOverrides
                + " modifications=" + this.allowModifications + " legacy=" + this.legacyNames + "]";
    }
}
