package dev.unimute.convert.adapter;

import dev.unimute.convert.LoaderClaims;
import dev.unimute.convert.SourceJar;
import dev.unimute.convert.TargetProjection;
import dev.unimute.failure.Attribution;
import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.host.EntrypointArgumentProvider;
import dev.unimute.preflight.host.MappingProfile;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * 来源格式适配器的**唯一注册点**。
 *
 * <p>三种格式在这里登记一次，公共路径（{@code host/LoaderPipeline}、{@code convert/NestedModules}）
 * 只通过本类认格式：既不 import 任何一种格式的实现类，也不认识它们的结果类型。加一种格式是往
 * {@link #DECLARED} 加一行；删一种格式是删掉那一行与那个单元的源码目录——装配层一个字都不用改。
 *
 * <h2>为什么按类名而不是直接 new</h2>
 *
 * <p>直接 {@code new ForgeAdapter(...)} 会让公共路径在编译期依赖那个类，于是「把 Forge 单元整体摘掉」
 * 从一条 {@code rm -rf} 变成一次跨包改代码，而改代码这件事**恰好会被改的人用来让它编译通过**
 * （在装配层留一个 if、在别处补一个空实现）。按类名登记 + 反射构造，把「单元不在」变成一种
 * **声明过的运行形态**：{@link Presence.Absent}。摘除后的行为因此是可测的，而不是一次编译错误。
 *
 * <h2>缺席不是静默降级</h2>
 *
 * <p>类不存在时这里**立刻**产出一条 {@link Refusals#FORMAT_ADAPTER_ABSENT} 拒绝记录（经
 * {@link Refusals#refuse}），并把它记进 {@link #absenceNotes()}。之后每一件该格式的制品都会拿到
 * 同一条码、同一句人话的拒绝——玩家看到的是「这一版加载器不带这种格式」，不是「模组坏了」，
 * 也不会出现「日志里一个字都没有」那种形态。
 *
 * <p>反过来说：类存在但构造不出来（缺构造器、抛了、不是实现类型）**一律抛**，不退化成缺席。
 * 那是「适配器写好了却装不上」，是缺陷，必须在下一次装配时立刻炸掉。
 */
public final class AdapterRegistry {

    /**
     * 登记表：**全仓唯一一处**把格式绑定到实现类的地方。
     *
     * <p>右侧的类名是字符串，不是 import——这正是「单元可摘除」的实现方式（见类注释）。
     */
    public static final List<Declaration> DECLARED = List.of(
            new Declaration(LoaderClaims.Format.FABRIC, "dev.unimute.convert.fabric.FabricAdapter"),
            new Declaration(LoaderClaims.Format.FORGE, "dev.unimute.convert.forge.ForgeAdapter"),
            new Declaration(LoaderClaims.Format.NEOFORGE, "dev.unimute.convert.neoforge.NeoForgeAdapter"));

    private static final String CLAUSE = "CLS-006";

    /** 一条登记：哪个格式由哪个类实现。 */
    public record Declaration(LoaderClaims.Format format, String className) {

        public Declaration {
            if (format == null) {
                throw new IllegalArgumentException("登记项必须点名格式");
            }
            if (className == null || className.isBlank()) {
                throw new IllegalArgumentException("登记项必须点名适配器类：" + format);
            }
        }
    }

    /** 一个格式在**本次构建里**的状态。 */
    public sealed interface Presence {

        /** 适配器在，且已构造好。 */
        record Active(ModFormatAdapter adapter) implements Presence {}

        /**
         * 适配器不在本次构建里（源码被摘除，或产物没打进去）。
         *
         * @param className 登记表里点名的类
         * @param reason    为什么判成缺席（写清是「类不存在」，不是「类坏了」）
         * @param refusal   这一次缺席的拒绝记录（subject 是**缺的那个类**，不是任何制品）
         */
        record Absent(LoaderClaims.Format format, String className, String reason, LoadRefusal refusal)
                implements Presence {}
    }

    private final Map<LoaderClaims.Format, Presence> presences;

    private AdapterRegistry(Map<LoaderClaims.Format, Presence> presences) {
        this.presences = Map.copyOf(presences);
    }

    /** 产品路径：用登记的三种格式建一份。 */
    public static AdapterRegistry defaults(MappingProfile profile, TargetProjection projection) {
        return of(DECLARED, profile, projection);
    }

    /**
     * 按给定登记建一份：产品用 {@link #DECLARED}，用例用更小的表。
     *
     * <p>同一条代码路径：用例走的就是产品走的那一条，只是登记表不同——而不是在产品路径之外
     * 另建一条「测试专用」的镜像（那会让「验过」与「跑过」变成两件事）。
     */
    public static AdapterRegistry of(
            List<Declaration> declarations, MappingProfile profile, TargetProjection projection) {
        Map<LoaderClaims.Format, Presence> built = new LinkedHashMap<>();
        for (Declaration declaration : declarations) {
            Presence existing = built.get(declaration.format());
            if (existing != null) {
                throw new IllegalStateException(
                        "同一种格式登记了两次：" + declaration.format() + "（第二处是 " + declaration.className() + "）");
            }
            built.put(declaration.format(), instantiate(declaration, profile, projection));
        }
        return new AdapterRegistry(built);
    }

    /**
     * 反射构造一个登记项。
     *
     * <p>两条分支的差别是**这次构建的配置**与**代码缺陷**：
     * {@link ClassNotFoundException} 是前者（单元被摘除），其余反射失败一律抛。
     */
    private static Presence instantiate(
            Declaration declaration, MappingProfile profile, TargetProjection projection) {
        Class<?> loaded;
        try {
            loaded = Class.forName(declaration.className(), true, ModFormatAdapter.class.getClassLoader());
        } catch (ClassNotFoundException absentUnit) {
            // 声明的形态，不是兜底：这个类不在这次构建里。缺的理由写进记录，并立刻出一条带码的拒绝——
            // 之后的每一件该格式制品都拿同一个码，玩家读得到「这一版不带这种格式」。
            String reason = "适配器类不在类路径上：" + absentUnit.getMessage();
            LoadRefusal refusal = Refusals.refuse(new FailureClassifier.Draft(
                    Refusals.FORMAT_ADAPTER_ABSENT,
                    declaration.className(),
                    CLAUSE,
                    "本次构建里没有 " + declaration.format().label() + " 格式的适配器（类 "
                            + declaration.className() + " 不存在）：这种格式的制品会被显式拒绝，"
                            + "不会被当成损坏的模组，也不会被静默跳过",
                    new Attribution.LoaderInternal(
                            "format-adapter-registry",
                            "登记表里每种格式都必须有可构造的适配器；本次登记了"
                                    + declaration.format().label() + "却没有对应的类",
                            // true：这件事与任何具体模组无关——同一个构建对任何输入都缺这一档。
                            // 写 false 会被分类器降级成 ATTRIBUTION_UNPROVEN，码就消失了（实测过一次）。
                            true)));
            return new Presence.Absent(declaration.format(), declaration.className(), reason, refusal);
        }
        if (!ModFormatAdapter.class.isAssignableFrom(loaded)) {
            throw new IllegalStateException(
                    "登记为适配器的类没有实现 " + ModFormatAdapter.class.getSimpleName() + "：" + declaration.className());
        }
        Constructor<?> constructor;
        try {
            constructor = loaded.getConstructor(MappingProfile.class, TargetProjection.class);
        } catch (NoSuchMethodException missing) {
            throw new IllegalStateException(
                    "适配器缺少 public 构造器 (MappingProfile, TargetProjection)：" + declaration.className(), missing);
        }
        Object instance;
        try {
            instance = constructor.newInstance(profile, projection);
        } catch (InstantiationException | IllegalAccessException broken) {
            throw new IllegalStateException("适配器构造不出来：" + declaration.className(), broken);
        } catch (InvocationTargetException thrown) {
            throw new IllegalStateException(
                    "适配器构造器抛了：" + declaration.className(), thrown.getCause() == null ? thrown : thrown.getCause());
        }
        ModFormatAdapter adapter = (ModFormatAdapter) instance;
        if (adapter.format() != declaration.format()) {
            throw new IllegalStateException("适配器自报的格式与登记不符：登记 " + declaration.format().label()
                    + "，适配器自报 " + adapter.format().label() + "（" + declaration.className() + "）");
        }
        return new Presence.Active(adapter);
    }

    /** 这个格式在本次构建里的状态。 */
    public Presence presence(LoaderClaims.Format format) {
        Presence presence = presences.get(format);
        if (presence == null) {
            throw new IllegalStateException("格式没有登记适配器，也没有缺席记录：" + format);
        }
        return presence;
    }

    /** 这个格式在本次构建里可不可用。 */
    public boolean available(LoaderClaims.Format format) {
        return presence(format) instanceof Presence.Active;
    }

    /** 已登记格式的元数据条目名（判定「这份制品像哪种格式」时按它枚举，不再各处写死）。 */
    public List<String> descriptorEntries() {
        List<String> entries = new ArrayList<>();
        for (Presence presence : presences.values()) {
            if (presence instanceof Presence.Active active) {
                entries.add(active.adapter().descriptorEntry());
            }
        }
        return List.copyOf(entries);
    }

    /**
     * 转换一个制品；该格式的适配器不在时给**一条**带码拒绝。
     *
     * <p>为什么不返回空表：空表在下游读起来是「这件制品没有模组」，而真相是「这一次构建没有这种
     * 格式的能力」——两者对玩家、对报表的含义完全相反。
     */
    public List<AdapterOutcome> convert(LoaderClaims.Format format, SourceJar jar) throws IOException {
        return switch (presence(format)) {
            case Presence.Active active -> active.adapter().convert(jar);
            case Presence.Absent absent -> List.of(new AdapterOutcome.Refused(absentRefusal(format, absent, jar)));
        };
    }

    /**
     * 转换整件制品（含内嵌模组）：装配层对「玩家放进 mods 目录的那一件」用它。
     *
     * <p>与 {@link #convert} 的差别只有一个：内嵌载荷算不算在这一层里。缺席的分支两者相同——
     * 缺的是格式能力，与这一件有没有内嵌无关。
     */
    public List<AdapterOutcome> convertWithNested(LoaderClaims.Format format, SourceJar jar) throws IOException {
        return switch (presence(format)) {
            case Presence.Active active -> active.adapter().convertWithNested(jar);
            case Presence.Absent absent -> List.of(new AdapterOutcome.Refused(absentRefusal(format, absent, jar)));
        };
    }

    /** 一件制品碰上缺席适配器时的拒绝记录：同一条码、同一句理由，subject 换成这件制品。 */
    private static LoadRefusal absentRefusal(LoaderClaims.Format format, Presence.Absent absent, SourceJar jar) {
        return Refusals.refuse(new FailureClassifier.Draft(
                Refusals.FORMAT_ADAPTER_ABSENT,
                jar.fileName(),
                CLAUSE,
                "制品 " + jar.fileName() + " 按 " + format.label() + " 格式装载，但这一版加载器不带该格式的适配器（"
                        + absent.className() + " 不在本次构建里）：制品本身没有被判定为损坏，"
                        + "只是本次构建没有这种格式的转换能力",
                new Attribution.LoaderInternal(
                        "format-adapter-registry",
                        "按 " + format.label() + " 装载的制品必须有该格式的适配器",
                        // 同上：缺的是构建里的一个单元，不是这件制品的语义。
                        true)));
    }

    /**
     * 入口点实参的能力声明：制品自报的 {@code sourceLoader} → 那一线自己的声明。
     *
     * <p>标签到格式的映射只在这里做一次；装配层不再写「neoforge 用哪张、其余用哪张」。
     * 标签不认识时抛——那是装载单元标签与登记表分叉，不是可放过的输入。
     */
    public Function<String, EntrypointArgumentProvider> entrypointArguments() {
        return sourceLoader -> {
            LoaderClaims.Format format = formatOfLabel(sourceLoader);
            return switch (presence(format)) {
                case Presence.Active active -> active.adapter().entrypointArguments();
                case Presence.Absent absent -> throw new IllegalStateException(
                        "制品自报 sourceLoader=" + sourceLoader + "，但那一线的适配器不在本次构建里（"
                                + absent.className() + "）：转换阶段就该被拒绝，不该走到入口点判据");
            };
        };
    }

    /** {@code sourceLoader} 标签 → 格式。标签集合由登记表规定。 */
    private LoaderClaims.Format formatOfLabel(String sourceLoader) {
        if (sourceLoader == null || sourceLoader.isBlank()) {
            throw new IllegalArgumentException("制品没有自报 sourceLoader，无法选入口点能力声明");
        }
        String normalized = sourceLoader.strip().toUpperCase(Locale.ROOT);
        for (LoaderClaims.Format format : presences.keySet()) {
            if (format.name().equals(normalized)) {
                return format;
            }
        }
        throw new IllegalArgumentException("sourceLoader=" + sourceLoader + " 不在本次登记的格式里："
                + presences.keySet());
    }

    /** 这一件制品的格式特定证据行（默认空表）。 */
    public List<String> evidenceNotes(
            LoaderClaims.Format format, SourceJar jar, LoaderClaims.Chosen chosen, String origin)
            throws IOException {
        return switch (presence(format)) {
            case Presence.Active active -> active.adapter().evidenceNotes(jar, chosen, origin);
            case Presence.Absent absent -> List.of();
        };
    }

    /** 本次构建里缺席的格式，逐条一行（进启动摘要：玩家有权知道这一版不带哪种格式）。 */
    public List<String> absenceNotes() {
        List<String> lines = new ArrayList<>();
        for (Presence presence : presences.values()) {
            if (presence instanceof Presence.Absent absent) {
                lines.add(absent.refusal().code() + " format=" + absent.format().label()
                        + " class=" + absent.className() + " reason=" + absent.reason()
                        + " —— 这种格式的制品会被显式拒绝（不是被当成损坏的模组）");
            }
        }
        return List.copyOf(lines);
    }

    /** 本次登记的格式数（含缺席的）：与 {@link #absenceNotes()} 一起印，才分得清「三种都在」与「没接上」。 */
    public int formatCount() {
        return presences.size();
    }

    /** 某个格式已登记的适配器（可用时），供需要直连适配器自身能力的调用方使用。 */
    public Optional<ModFormatAdapter> adapter(LoaderClaims.Format format) {
        return presence(format) instanceof Presence.Active active
                ? Optional.of(active.adapter())
                : Optional.empty();
    }
}
