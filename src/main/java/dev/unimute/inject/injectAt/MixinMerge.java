package dev.unimute.inject.injectAt;

import dev.unimute.inject.InjectionPlan;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Mixin 类合入宿主：把处理器（以及它顺手要用到的成员）搬进宿主类，让注入能以 {@code this.handler()}
 * 或 {@code INVOKESTATIC host.handler()} 的形态落地。
 *
 * <p>为什么必须合入而不是"直接调 Mixin 类的成员"：Mixin 语义里处理器就是目标类的成员，
 * {@code this} 是宿主实例、{@code @Shadow} 成员就是宿主成员。跨类调用要求 Mixin 类自己可加载、要求把宿主实例
 * 硬塞成参数，一旦处理器的字段引用指着 Mixin 类而不是宿主类，跑起来读到的是另一份状态。
 *
 * <p>合入的范围沿<b>继承链闭合</b>：真实模组会把混入状态拆到父 Mixin 类里（例如 Sodium 的
 * {@code MinecraftClientMixin} 用的 {@code @Shadow} 字段声明在它的父类上），所以这里从计划指向的 Mixin 类出发，
 * 沿着父类与接口把它们一并纳入成员索引，再从处理器出发把用到的成员一起搬走。{@code @Shadow} 成员不搬——
 * 它们本来就属于宿主，只核对宿主里真有。
 *
 * <p>撞名不拒而改名：要合入的成员与宿主已有成员同名同描述符时，按上游那套「一律加前缀」改名——前缀由
 * Mixin 类名推出（{@code unimute$<简单名>$<哈希>$<原名>}），只改我们合进去的成员，每次改名留一行
 * {@code merged member renamed …} 记录表。所以「同名同描述符」在这里不是失败形态，没有对应的拒绝码。
 *
 * <p>不猜的地方：{@code @Shadow} 成员宿主里没有、或引用到的成员在整条 Mixin 继承链上都没有声明时拒绝；
 * 方法体里出现把 Mixin 类自己当类型用（NEW/checkcast/类常量）时拒绝。
 *
 * <p>混入类的静态初始化跟着搬：上游 Mixin 合并连 {@code <clinit>} 一起合，我们只搬成员时，
 * 那份 {@code private static final} 的赋值永远跑不到，字段恒为 {@code null}——真实制品（fabric-api 的
 * {@code SimpleRegistryMixin.VANILLA_NAMESPACES}）就是这样在 {@code Registries.<clinit>} 里炸成
 * {@code ExceptionInInitializerError} 的。做法是把这段体**内联进宿主 {@code <clinit>} 的 {@code RETURN}
 * 之前**（宿主没有就新建一个）。
 *
 * <p>为什么是接在**末尾**而不是最前面：上游 {@code MixinApplicatorStandard.appendInsns} 就是把混入类
 * {@code <clinit>} 的指令插在目标 {@code RETURN} 之前，即目标自己的静态初始化先跑完、混入类那段后跑。
 * 顺序反过来会在真制品上炸：Create 的 {@code BuiltInRegistriesMixin} 静态块调
 * {@code CreateBuiltInRegistries.init()}，后者经 {@code BuiltInRegistriesAccessor#create$getWRITABLE_REGISTRY()}
 * 读 {@code BuiltInRegistries.WRITABLE_REGISTRY}；宿主的 {@code <clinit>} 还没给它赋值时读出来是 {@code null}，
 * 于是 {@code BuiltInRegistries.<clinit>} 一上来就是 {@code NullPointerException}。
 *
 * <p>为什么不能搬成一个静态方法再在 {@code <clinit>} 里调它：{@code putstatic} 写 {@code static final} 字段时，
 * JVMS §6.5 要求指令出现在本类的 {@code <clinit>} 里，否则运行期 {@code IllegalAccessError}。而静态赋值
 * 也绝不许挪进实例方法——那改的是初始化时机。
 */
public final class MixinMerge {

    private static final String MIXIN_ANNOTATION_PREFIX = "Lorg/spongepowered/asm/mixin/";
    private static final String SHADOW = MIXIN_ANNOTATION_PREFIX + "Shadow;";
    private static final String UNIQUE = MIXIN_ANNOTATION_PREFIX + "Unique;";
    private static final String IMPLEMENTS = MIXIN_ANNOTATION_PREFIX + "Implements;";
    private static final String MUTABLE = MIXIN_ANNOTATION_PREFIX + "Mutable;";
    private static final String COERCE = MIXIN_ANNOTATION_PREFIX + "injection/Coerce;";
    private static final String MERGED_PREFIX = "unimute$";

    /** 记录表里那一行的前缀：把「合入字节引用了模组侧包私有类型、已复制到宿主包」这件事说出来，不许静默。 */
    private static final String CONFORMED_NOTE = "merged type conformed";
    private static final String CLINIT = "<clinit>";
    private static final String CLINIT_DESCRIPTOR = "()V";
    private static final String CLINIT_KEY = CLINIT + CLINIT_DESCRIPTOR;

    /** 合入结果：宿主字节码 + 处理器成员到宿主成员的对应表（键是 {@code mixinClass#member}）。 */
    public sealed interface Result permits Applied, Refused {}

    /** 合入成功。{@code handlers} 的键是 {@code Mixin 点分类名#成员}。 */
    public record Applied(byte[] hostBytes, Map<String, HandlerMethod> handlers) implements Result {

        public Applied {
            if (hostBytes == null) {
                throw new IllegalArgumentException("applied.hostBytes 不得为空");
            }
            handlers = Map.copyOf(handlers);
        }

        @Override
        public byte[] hostBytes() {
            return hostBytes.clone();
        }
    }

    /** 合入失败：这批计划的处理器一条也落不下去，理由带码。 */
    public record Refused(TransformRejectionCode code, String reason) implements Result {

        public Refused {
            if (code == null) {
                throw new IllegalArgumentException("refused.code 不得为空");
            }
            reason = reason == null ? "" : reason;
        }
    }

    private MixinMerge() {}

    /**
     * 把 {@code mixinBytes} 声明的处理器合入 {@code hostBytes}。
     *
     * @param hostBytes    宿主类字节码（可能是已被前面的注入改过的版本）
     * @param hostInternal 宿主类内部名
     * @param mixinBytes   Mixin 类字节码
     * @param plans        指向这个 Mixin 类的注入计划
     * @param relatives    同批输入的其它类字节码（内部名 → 字节），用来沿着 Mixin 自己的继承链解析成员
     */
    public static Result merge(
            byte[] hostBytes,
            String hostInternal,
            byte[] mixinBytes,
            List<InjectionPlan> plans,
            Map<String, byte[]> relatives) {
        return mergeHandlers(hostBytes, hostInternal, mixinBytes, handlerNames(plans), relatives, Set.of(), Map.of(),
                java.util.function.UnaryOperator.identity(), unused -> { });
    }

    public static Result merge(
            byte[] hostBytes,
            String hostInternal,
            byte[] mixinBytes,
            List<InjectionPlan> plans,
            Map<String, byte[]> relatives,
            Set<String> keptOut) {
        return mergeHandlers(hostBytes, hostInternal, mixinBytes, handlerNames(plans), relatives, keptOut, Map.of(),
                java.util.function.UnaryOperator.identity(), unused -> { });
    }

    /**
     * 合入时<b>不</b>写出某些处理器，但仍然合入它们引用的成员。
     *
     * <p>{@code @Overwrite} 要的就是这个：它的处理器体与方法体同名同描述符，写进宿主会和目标方法撞车
     * （那不是冲突，是它本来的语义），可是处理器体引用的 {@code @Shadow} 字段、私有助手方法必须先存在于宿主，
     * 否则换完体以后这些引用指向空气。所以"处理器自己不合入"与"它依赖的成员要合入"必须分开说。
     *
     * @param keptOut 处理器键（{@code name+descriptor}）：只合依赖，不写自己
     * @param classTable 宿主类表（内部名 → 字节）：{@code @Shadow} 声明的成员可能声明在父类上，
     *                   只看宿主自己声明的成员会把真实存在的继承成员判成"不存在"
     */
    public static Result merge(
            byte[] hostBytes,
            String hostInternal,
            byte[] mixinBytes,
            List<InjectionPlan> plans,
            Map<String, byte[]> relatives,
            Set<String> keptOut,
            Map<String, byte[]> classTable) {
        return mergeHandlers(hostBytes, hostInternal, mixinBytes, handlerNames(plans), relatives, keptOut, classTable,
                java.util.function.UnaryOperator.identity(), unused -> { });
    }

    /**
     * 同上，并把每一处改名交给 {@code renameSink}。
     *
     * <p>改名的理由是上游语义：两个不同 Mixin 往同一个宿主类各合一个同名处理器不是冲突，是两个私有
     * 实现恰好同名，Mixin 自己也是靠给合并成员加前缀来消除歧义。但**改名是我们做的选择**，按项目口径
     * 必须落在记录表上，所以每一处都报出来，不许静默。
     */
    public static Result merge(
            byte[] hostBytes,
            String hostInternal,
            byte[] mixinBytes,
            List<InjectionPlan> plans,
            Map<String, byte[]> relatives,
            Set<String> keptOut,
            Map<String, byte[]> classTable,
            java.util.function.Consumer<String> renameSink) {
        return mergeHandlers(hostBytes, hostInternal, mixinBytes, handlerNames(plans), relatives, keptOut, classTable,
                java.util.function.UnaryOperator.identity(), renameSink);
    }

    /**
     * 同上，并先把成员键换到宿主命名空间再比对与改名。
     *
     * <p>为什么必须有这一维：Forge 制品的 {@code @Shadow} 写的是 SRG 名（{@code f_118468_}），而宿主索引用的是
     * 另一套名字（{@code byPath}）。不做投影时，这里会报「@Shadow 声明的 f_118468_ 在宿主里不存在」——
     * 那是把我们的命名空间问题记成模组的声明错误（假缺口）。投影同时用在<b>存在性核对</b>与
     * <b>引用改名</b>上：只做前一半会放过核对，却把处理器字节里对 {@code f_118468_} 的引用留给一个不存在的字段，
     * 那是「核过了、写出来是坏的」，比直接拒更贵。
     *
     * @param memberProjection 成员键 → 宿主命名空间的键；翻不了时原样返回，{@code null} 退回原键
     */
    /**
     * 计划 → 处理器成员名。合入只关心「哪些成员要搬」，与注解种类无关：实参族（{@code @ModifyArg} 一族）
     * 的实例处理器要落地，同样得先把它搬进宿主，否则调用点压进去的 {@code this} 是个不存在的接收者。
     */
    public static java.util.List<String> handlerNames(List<InjectionPlan> plans) {
        return plans.stream().map(InjectionPlan::handler).toList();
    }

    public static Result mergeHandlers(
            byte[] hostBytes,
            String hostInternal,
            byte[] mixinBytes,
            java.util.Collection<String> handlerMembers,
            Map<String, byte[]> relatives,
            Set<String> keptOut,
            Map<String, byte[]> classTable,
            java.util.function.UnaryOperator<String> memberProjection,
            java.util.function.Consumer<String> renameSink) {
        return mergeHandlers(hostBytes, hostInternal, mixinBytes, handlerMembers, relatives, keptOut, classTable,
                Map.of(), classTable, new TreeMap<>(), memberProjection, renameSink);
    }

    /**
     * 同上，另带「合入字节引用了模组加载器里的包私有类型」这一档的处置输入。
     *
     * <p>为什么要这三样：合入之后的成员跑在宿主类的加载器里，而它引用到的模组类型仍在模组加载器里且包私有。
     * JVM 的可访问性是「目标 public，或双方同一个运行期包（同加载器 + 同包名）」，两条都不成立即
     * {@code IllegalAccessError: failed to access class …}（真机 {@code e1d30ef27} 的
     * {@code ItemGroupsMixin$1ItemGroupPosition}）。处置按上游 Mixin 的 InnerClassGenerator：把那类复制一份到
     * 宿主包与命名空间（见 {@link InnerClassConforming}），引用改到副本上。
     *
     * @param modClasses    模组侧类表（判「这个类型归模组」「它的成员是不是 public」）
     * @param hostClasses   宿主侧类表（同一个名字在宿主里也有就不复制）
     * @param conformedSink 副本回收口：副本内部名 → 字节，由调用方交给宿主加载器定义
     */
    public static Result mergeHandlers(
            byte[] hostBytes,
            String hostInternal,
            byte[] mixinBytes,
            java.util.Collection<String> handlerMembers,
            Map<String, byte[]> relatives,
            Set<String> keptOut,
            Map<String, byte[]> classTable,
            Map<String, byte[]> modClasses,
            Map<String, byte[]> hostClasses,
            Map<String, byte[]> conformedSink,
            java.util.function.UnaryOperator<String> memberProjection,
            java.util.function.Consumer<String> renameSink) {
        return mergeInternal(hostBytes, hostInternal, mixinBytes, handlerMembers, relatives, keptOut, classTable,
                modClasses, hostClasses, conformedSink, memberProjection, renameSink, false);
    }

    /**
     * 零注入计划的类混入类：把它声明的<b>全部具体成员</b>（连同自己 implements 的接口、静态/实例初始化）
     * 合进宿主，而不只是计划里点到的那几个处理器。
     *
     * <p>为什么必须有这一条：上游 Mixin 合一只 {@code @Mixin} 类时，混入类的每个方法/字段都归目标类——
     * 与它有没有 {@code @Inject} 无关。我们的引擎按**处理器**建计划，一个只 {@code implements} 一个接口
     * 来给宿主补实现的类混入类（真机 flywheel 的 {@code EntityTypeMixin}：{@code @Mixin(class_1299)}
     * {@code abstract class EntityTypeMixin implements EntityTypeExtension}，方法
     * {@code flywheel$getVisualizer}/{@code flywheel$setVisualizer} 是接口的实现）一条计划都不产生，
     * {@code transformClass} 不会被调到 {@code class_1299} 上。{@code InterfaceMixinAdoption} 随后只把
     * {@code EntityTypeExtension} 挂到类头上、方法没有搬过去，运行期就是
     * {@code AbstractMethodError: FabricEntityType.flywheel$setVisualizer(...)V is abstract}。
     *
     * <p>合入的成员范围与上游同源：非 {@code @Shadow}、非抽象、非 {@code <init>}/{@code <clinit>} 的方法
     * 全部作为起点，引用闭合与字段携带沿用既有 {@code closure}（私有字段、私有助手、合成 lambda 一并搬）。
     * {@code <clinit>} 与实例初始化段也沿用既有两条拼接路径，所以这条通道同时覆盖原先只搬静态块那一档。
     */
    public static Result mergeAllMembers(
            byte[] hostBytes,
            String hostInternal,
            byte[] mixinBytes,
            Map<String, byte[]> relatives,
            Set<String> keptOut,
            Map<String, byte[]> classTable,
            Map<String, byte[]> modClasses,
            Map<String, byte[]> hostClasses,
            Map<String, byte[]> conformedSink,
            java.util.function.UnaryOperator<String> memberProjection,
            java.util.function.Consumer<String> renameSink) {
        return mergeInternal(hostBytes, hostInternal, mixinBytes, List.of(), relatives, keptOut, classTable,
                modClasses, hostClasses, conformedSink, memberProjection, renameSink, true);
    }

    private static Result mergeInternal(
            byte[] hostBytes,
            String hostInternal,
            byte[] mixinBytes,
            java.util.Collection<String> handlerMembers,
            Map<String, byte[]> relatives,
            Set<String> keptOut,
            Map<String, byte[]> classTable,
            Map<String, byte[]> modClasses,
            Map<String, byte[]> hostClasses,
            Map<String, byte[]> conformedSink,
            java.util.function.UnaryOperator<String> memberProjection,
            java.util.function.Consumer<String> renameSink,
            boolean includeAllMembers) {
        MemberScan host;
        MemberScan mixin;
        try {
            host = scan(hostBytes);
        } catch (RuntimeException malformed) {
            return refuseHostUnreadable(malformed);
        }
        try {
            mixin = scan(mixinBytes);
        } catch (RuntimeException malformed) {
            return refuseMixinUnreadable(malformed);
        }
        if (!host.name().equals(hostInternal)) {
            return new Refused(TransformRejectionCode.TARGET_CLASS_MISMATCH,
                    "要合入的宿主是 " + hostInternal + "，字节码里却是 " + host.name());
        }

        Tree tree;
        try {
            Map<String, byte[]> resolution = new TreeMap<>(hostClasses);
            resolution.putAll(modClasses);
            resolution.putAll(relatives);
            tree = Tree.of(mixin, mixinBytes, relatives, resolution);
        } catch (RuntimeException malformed) {
            return refuseMixinUnreadable(malformed);
        }

        // 混入类自己 implements 的接口必须跟着落到宿主：上游 Mixin 把它当成目标类的接口，
        // 而模组就是拿 `block instanceof XxxHooks` 判的（fabric 的 FlammableBlockRegistryImpl 就是），
        // 少了这一步，注入落点再对也会在守卫那里炸成「Not a hookable fire block」。
        InterfaceMerge implementations = interfaceMerge(tree, host);
        Set<String> needed = new LinkedHashSet<>(handlerMembers);
        needed.addAll(implementations.members());
        if (includeAllMembers) {
            for (MemberScan source : tree.scans()) {
                for (Map.Entry<String, Member> entry : source.members().entrySet()) {
                    Member member = entry.getValue();
                    if (member.kind() != Member.Kind.METHOD || member.shadow()) {
                        continue;
                    }
                    if (member.name().equals("<init>") || member.name().equals(CLINIT)) {
                        continue;
                    }
                    if ((member.access() & Opcodes.ACC_ABSTRACT) != 0) {
                        continue;
                    }
                    needed.add(entry.getKey());
                }
            }
        }
        // 实例初始化段要接进宿主构造器，它引用到的成员（自己的字段、自己的方法、以及 invokedynamic 指向的
        // 合成 lambda）必须**一起进闭包**——否则段接过去了、引用留在模组侧：真机形态是
        // NoSuchMethodError: class_2370.lambda$new$1(...)（构造器里的 invokedynamic 指向混入类的合成方法）。
        CtorReferences ctorReferences = constructorReferences(tree);
        needed.addAll(ctorReferences.methods());
        List<StaticInit> inits = staticInitialisers(tree, host);
        for (StaticInit init : inits) {
            if (!init.unsafeReason().isEmpty()) {
                return new Refused(TransformRejectionCode.MERGE_STATIC_INIT_UNIMPLEMENTED,
                        "混入类 " + init.declarer() + " 的静态初始化没法安全合入宿主 " + hostInternal + "："
                                + init.unsafeReason() + "；整段不搬，不写一份「可能对」的字节");
            }
        }
        Closure closure = closure(tree, needed, inits, ctorReferences.fields());
        if (closure.problem().isPresent()) {
            return new Refused(closure.problemCode().orElse(TransformRejectionCode.MERGE_MEMBER_ABSENT),
                    closure.problem().get());
        }
        // 没有处理器但有静态初始化的合入（handlerMembers 为空）必须放行：上游 Mixin 把混入类的 static {}
        // 合进目标 <clinit> 与它有没有 @Inject 无关——真机形态（step-height-entity-attribute 的
        // EntityAttributesMixin，@Mixin(class_5134) 只有 @Shadow + 静态块）一条处理器计划都不产生，
        // 拒掉它等于让它赋值的静态字段恒为 null，宿主第一次构造属性就是
        // NullPointerException: Cannot invoke "class_1320.method_6169()" because "$$0" is null。
        if (closure.methods().isEmpty() && !handlerMembers.isEmpty()) {
            // 处理器是计划里声明的（handlerMembers 非空）而成员链上找不到时，仍按原样拒绝：那是声明的错。
            return new Refused(TransformRejectionCode.HANDLER_ABSENT,
                    "Mixin 类 " + mixin.name() + " 及其父类型里没有计划用到的处理器 " + needed);
        }
        if (closure.methods().isEmpty() && inits.isEmpty() && handlerMembers.isEmpty()) {
            // 零处理器、零静态初始化（或静态初始化已被上一次合入搬走——宿主里的 unimute$clinit$ 标记字段在）：
            // 无事可做，原样返回不算失败。 refusal 会把幂等的重复合入误报成缺口。
            return new Applied(hostBytes, Map.of());
        }

        Set<String> emittedMethods = new TreeSet<>(closure.methods());
        emittedMethods.removeAll(keptOut);
        if (emittedMethods.isEmpty() && closure.fields().isEmpty() && inits.isEmpty()
                && implementations.interfaces().isEmpty()) {
            return new Applied(hostBytes, Map.of());
        }
        Map<String, String> methodNames = new TreeMap<>();
        Map<String, String> fieldNames = new TreeMap<>();
        // 成员键换到宿主命名空间：翻不了（或翻回自己）就用原键，绝不把 null 传下去。
        java.util.function.UnaryOperator<String> projectKey = key -> {
            String projected = memberProjection.apply(key);
            return projected == null || projected.isBlank() ? key : projected;
        };
        for (String key : emittedMethods) {
            if (implementations.members().contains(key)) {
                // 接口实现的方法名一个字母都不能动：改名就等于没实现那个接口（宿主自己已有同名同描述符的成员时
                // 早已在 interfaceMerge 里让位给宿主那一份，不会走到这里）。
                methodNames.put(key, tree.member(key).name());
                continue;
            }
            String emitted = mergedName(host, tree, key, projectKey.apply(key));
            if (!emitted.equals(tree.member(key).name())) {
                renameSink.accept("merged member renamed " + key + " -> " + emitted + " (declaredBy="
                        + tree.declarerOf(key) + ")");
            }
            methodNames.put(key, emitted);
        }
        for (String key : closure.fields()) {
            String emitted = mergedName(host, tree, key, projectKey.apply(key));
            if (!emitted.equals(tree.member(key).name())) {
                renameSink.accept("merged member renamed " + key + " -> " + emitted + " (declaredBy="
                        + tree.declarerOf(key) + ")");
            }
            fieldNames.put(key, emitted);
        }
        // @Shadow 字段访问的宿主侧改写：Forge 制品的 @Shadow 键写在**制品命名空间**里
        // （SRG 字段名 + 紧跟的类型描述符，无分隔符：f_120559_Lnet/minecraft/client/Minecraft;），
        // 而宿主字节里的那个成员叫 field_5645Lnet/minecraft/class_310;。@Shadow 成员不搬、
        // 不进 fieldNames，于是处理器体里这条访问原样带走制品侧的名字与描述符——
        // 合入后的字节一校验就是「owner 及其全部祖先都没有 f_120559_…」的假缺口
        // （BadOptimizations 的 MixinTutorial/MixinEntity：owner 已翻成 class_1156/class_1297、
        // 名字与描述符留在制品命名空间）。
        //
        // 这里按同一条投影把影子字段键翻到宿主命名空间：投影翻动了才改写（翻回原键 =
        // 字节本来就在宿主命名空间，行为不变），拆不出名字与描述符的投影结果不动。
        Map<String, String[]> shadowFieldTargets = new TreeMap<>();
        for (String key : closure.shadows()) {
            if (key.indexOf('(') >= 0) {
                continue;
            }
            String projected = projectKey.apply(key);
            if (projected.equals(key)) {
                continue;
            }
            java.util.Optional<dev.unimute.inject.SrgMemberProjection.GluedField> split =
                    dev.unimute.inject.SrgMemberProjection.splitFieldGlue(projected);
            split.ifPresent(glued -> shadowFieldTargets
                    .put(key, new String[] {glued.name(), glued.descriptor()}));
        }
        // 处理器写宿主的 static final 字段：JVMS §6.5 只允许在**该字段声明类自己的 `<clinit>`** 里写，
        // 而我们的处理器是普通方法，合入后一执行就是
        // IllegalAccessError: Update to static final field … attempted from a different method。
        //
        // 两种结局，按**上游注解**分，不按我们的方便分：
        //   · 混入类把它标了 `@Shadow @Mutable` ⇒ 上游语义就是「允许写」，做法是把宿主那条字段的 ACC_FINAL 摘掉。
        //     真实例子：TheEndBiomeSourceMixin 的 `@Shadow @Mutable static Codec field_24730`
        //     （javap 原文：flags (0x0008) ACC_STATIC + RuntimeVisibleAnnotations Shadow、Mutable），
        //     fabric 在 `<clinit>` 的 TAIL 上用它重写 vanilla 的 CODEC。**不认 @Mutable 才是破坏上游语义**。
        //   · 没标 `@Mutable` ⇒ 上游也不许写，带码拒绝（我们无权替它决定改原版字段的修饰符）。
        Set<String> clearFinal = new TreeSet<>();
        // 被写的字段里有 @Shadow（不搬、名字不改），所以名字取自「声明名」，再由真正搬过去的改名覆盖。
        Map<String, String> writtenFields = new TreeMap<>();
        for (String writtenKey : closure.written()) {
            writtenFields.put(writtenKey, tree.member(writtenKey).name());
        }
        fieldNames.forEach(writtenFields::replace);
        for (Map.Entry<String, String> writtenField : writtenFields.entrySet()) {
            String field = writtenField.getKey();
            Member declared = tree.member(field);
            String emitted = writtenField.getValue();
            String descriptor = declared.descriptor();
            Member onHost = host.members().get(emitted + descriptor);
            // JVMS §6.5 的两条分叉其实是同一条规则的两个实例：写 final 字段只允许在该字段的**声明类**的
            // 初始化方法里跑——static final 只认 <clinit>，**实例 final 只认 <init>**。所以实例 final 也要走
            // 这一档：真机 `ResourcePackManagerMixin@construct`（@Inject 到 class_3283 的 <init>）要写
            // `@Shadow @Final @Mutable field_14227`，只摘 static 那一侧就等于让合入后的处理器去写实例 final，
            // 一执行就是 IllegalAccessError: Update to non-static final field … from a different method。
            boolean hostFieldIsFinal = onHost != null && onHost.kind() == Member.Kind.FIELD
                    && (onHost.access() & Opcodes.ACC_FINAL) != 0;
            if (!hostFieldIsFinal) {
                continue;
            }
            String kind = (onHost.access() & Opcodes.ACC_STATIC) != 0 ? "static final" : "非 static final";
            if (declared.mutable()) {
                clearFinal.add(emitted + descriptor);
                // 「我们做了选择就必须出现在记录表里」：摘 final 是可见的，带码、带类、字段、请求者与依据。
                renameSink.accept(dev.unimute.failure.LedgerCodes.HOST_FIELD_FINAL_DROPPED
                        + " class=" + hostInternal + " field=" + emitted + descriptor
                        + " mixin=" + tree.declarerOf(field) + " basis=@Shadow @Mutable kind=" + kind);
                continue;
            }
            String writer = writingMember(tree, field);
            return new Refused(TransformRejectionCode.MERGE_FINAL_FIELD_WRITE,
                    "处理器 " + (writer.isEmpty() ? "（写入者解析不到）" : writer) + " 要写宿主 " + hostInternal
                            + " 的 " + kind + " 字段 " + field + "（声明于 " + tree.declarerOf(field)
                            + "），而混入类没有把它标 @Mutable：JVMS §6.5 只允许在该字段的**声明类自己的初始化方法**里"
                            + "写它——" + ((onHost.access() & Opcodes.ACC_STATIC) != 0
                                    ? "static final 只认 <clinit>"
                                    : "非 static final 只认 <init>")
                            + "，而写入者是合入后的普通方法，一执行就是 IllegalAccessError。"
                            + "这一档带码拒绝，不替模组决定摘掉原版字段的 final");
        }
        // 静态初始化里若引用了**另一个混入类**声明的成员，合入后这条引用会改指宿主、而那个成员未必搬得过来：
        // 只在「它确实被搬」或「它是 @Shadow（本来就属于宿主）」时成立，其余一律拒绝，不半搬。
        for (StaticInit init : inits) {
            for (FamilyReference reference
                    : familyReferencesOutside(init, tree)) {
                Member target = tree.member(reference.key());
                boolean carried = reference.method()
                        ? methodNames.containsKey(reference.key())
                        : fieldNames.containsKey(reference.key());
                boolean shadow = target != null && target.shadow();
                if (carried || shadow) {
                    continue;
                }
                return new Refused(TransformRejectionCode.MERGE_MEMBER_ABSENT,
                        "静态初始化 " + init.declarer() + "#" + CLINIT_KEY + " 引用了同族混入类 "
                                + reference.owner() + " 声明的 " + reference.key()
                                + "，而那条成员没有随这次合入搬进宿主 " + hostInternal
                                + "；搬了这一半，静态赋值会写到一个不存在的成员上");
            }
        }
        // 核对的是**该 Mixin 声明的每一条 @Shadow**，不只是处理器链路里引用到的那几条。
        // 上游在预处理阶段就逐条核对声明，缺了就抛 InvalidMixinException；我们此前只查被引用到的，
        // 于是「声明了但没人用」的 @Shadow 被静默接受，然后模组在别处炸成 NoSuchFieldError——
        // 那时候归因会指向我们。宽在这一处不是宽容，是制造后置崩溃。
        Set<String> declaredShadows = new TreeSet<>(closure.shadows());
        for (MemberScan source : tree.scans()) {
            for (Map.Entry<String, Member> declared : source.members().entrySet()) {
                if (declared.getValue().shadow()) {
                    declaredShadows.add(declared.getKey());
                }
            }
        }
        for (String declared : declaredShadows) {
            String key = projectKey.apply(declared);
            if (host.members().containsKey(key)) {
                continue;
            }
            ChainLookup lookup = inheritanceDeclarer(hostInternal, key, classTable);
            if (lookup instanceof ChainLookup.Found) {
                // 继承来的成员对宿主直接用（字段/方法解析都会沿父类链走），不需要复制一份。
                continue;
            }
            if (lookup instanceof ChainLookup.Unreadable unreadable) {
                return new Refused(TransformRejectionCode.MERGE_CLASS_TABLE_UNREADABLE,
                        "@Shadow 声明的 " + key + " 要沿宿主 " + hostInternal + " 的父链核对，但查不下去："
                                + unreadable.reason() + "；不当作「祖先没有这个成员」");
            }
            if (key.indexOf('(') < 0 && isInterface(hostBytes)) {
                return new Refused(TransformRejectionCode.MERGE_SHADOW_MEMBER_ABSENT,
                        "归位无处落脚（加载器侧）：注入点按成员声明者归位到接口 " + hostInternal
                                + "（PUBLIC|INTERFACE|ABSTRACT），接口只有 static final 常量字段，"
                                + "@Shadow 的实例字段 " + key + "（声明于 " + tree.declarerOf(key) + "，"
                                + "合入方 " + mixin.name() + "）没有位置。"
                                + "这不是模组把 @Shadow 挂错了地方——@Shadow 属于 @Mixin 指定的类，"
                                + "是加载器把注入连同成员一起挪到了只声明了方法的接口上。"
                                + "要修的是把「成员的家」与「方法改写落点」分开：前者永远是 @Mixin 指定的类，"
                                + "后者才是声明该方法的类型。分开之前这类注入不落地");
            }
            return new Refused(TransformRejectionCode.MERGE_SHADOW_MEMBER_ABSENT,
                    "@Shadow 声明的 " + key + "（" + tree.declarerOf(key) + "）在宿主 " + hostInternal
                            + " 及其继承链里都不存在；合入后这条引用会指向空气");
        }

        InnerClassConforming.Result conformed = InnerClassConforming.conform(
                hostInternal, scannedSources(tree), scannedMembers(tree, emittedMethods, closure, inits),
                modClasses, hostClasses, tree.owners());
        Map<String, String> conformedNames = Map.of();
        if (conformed instanceof InnerClassConforming.Refused refused) {
            return new Refused(TransformRejectionCode.valueOf(refused.code()), refused.reason());
        }
        if (conformed instanceof InnerClassConforming.Applied applied) {
            conformedNames = applied.names();
            for (InnerClassConforming.Copied copy : applied.classes()) {
                conformedSink.putIfAbsent(copy.conformed(), copy.bytes());
                renameSink.accept(CONFORMED_NOTE
                        + " host=" + hostInternal + " source=" + copy.source()
                        + " conformed=" + copy.conformed()
                        + " basis=模组加载器里的包私有类型合入宿主类后访问不到，复制一份到宿主包（上游 InnerClassGenerator 同一手法）");
            }
        }
        InitScan initScan;
        try {
            initScan = instanceInits(tree, fieldNames);
        } catch (RuntimeException malformed) {
            return refuseMixinUnreadable(malformed);
        }
        if (initScan instanceof InitUnusable unusable) {
            return new Refused(TransformRejectionCode.MERGE_MEMBER_ABSENT,
                    "混入类 " + unusable.declarer() + " 的实例初始化段没法安全合入宿主 " + hostInternal + "："
                            + unusable.problem() + "；这一段不接、整条合入不落（宿主的字段会恒为 null，"
                            + "不许把「初始化没跑」写成「已合入」）");
        }
        List<InstanceInit> instanceInits = initScan instanceof InitUsable usable ? usable.inits() : List.of();
        ClassWriter writer = new ClassWriter(0);
        Remap remap = new Remap(hostInternal, hostIsInterface(hostBytes), methodNames, fieldNames,
                shadowFieldTargets, closure.shadows(), tree.owners(), conformedNames);
        try {
            new ClassReader(hostBytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
                /** 被 {@code @Shadow @Mutable} 允许写的那几条字段：摘掉 ACC_FINAL（其余一字不动）。 */
                @Override
                public FieldVisitor visitField(int access, String name, String descriptor, String signature,
                        Object value) {
                    int effective = clearFinal.contains(name + descriptor) ? access & ~Opcodes.ACC_FINAL : access;
                    return super.visitField(effective, name, descriptor, signature, value);
                }

                /** 宿主类头：把混入类自己 {@code implements} 的接口接上去（其余一字不改）。 */
                @Override
                public void visit(int version, int access, String name, String signature, String superName,
                        String[] interfaces) {
                    if (implementations.interfaces().isEmpty()) {
                        super.visit(version, access, name, signature, superName, interfaces);
                        return;
                    }
                    List<String> merged = new ArrayList<>();
                    if (interfaces != null) {
                        merged.addAll(List.of(interfaces));
                    }
                    merged.addAll(implementations.interfaces());
                    super.visit(version, access, name, signature, superName, merged.toArray(new String[0]));
                }

                /**
                 * 宿主已有 {@code <clinit>}：把混入类的静态初始化体接在它的 {@code RETURN} 之前。
                 *
                 * <p>为什么是末尾（上游 {@code appendInsns} 的语义）：混入类的静态块常读宿主 {@code <clinit>}
                 * 已经赋好值的静态字段（Create 的 {@code BuiltInRegistriesMixin} 读 {@code WRITABLE_REGISTRY}）。
                 * 插到最前面时读到的是默认值 {@code null}，宿主类直接 {@code ExceptionInInitializerError}。
                 *
                 * <p>为什么栈深要兜一下：宿主自己那段的 {@code max_stack} 只够它自己用，接进来的体可能更深，
                 * 而 {@code ClassWriter(0)} 不会再算一遍。少写这一位就是 {@code VerifyError}，而错误落在宿主类上。
                 */
                @Override
                public MethodVisitor visitMethod(
                        int access, String name, String descriptor, String signature, String[] exceptions) {
                    MethodVisitor plain = super.visitMethod(access, name, descriptor, signature, exceptions);
                    if ("<init>".equals(name) && !instanceInits.isEmpty()) {
                        return new MethodVisitor(Opcodes.ASM9, plain) {
                            private boolean spliced;

                            @Override
                            public void visitMaxs(int maxStack, int maxLocals) {
                                // 与 <clinit> 同一个入口：宿主自己的栈深与各段的较大者。
                                super.visitMaxs(splicedMaxStack(maxStack,
                                        instanceInits.stream().mapToInt(InstanceInit::maxStack)), maxLocals);
                            }

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String invoked,
                                    String invokedDescriptor, boolean isInterface) {
                                super.visitMethodInsn(opcode, owner, invoked, invokedDescriptor, isInterface);
                                if (spliced || opcode != Opcodes.INVOKESPECIAL || !invoked.equals("<init>")) {
                                    return;
                                }
                                spliced = true;
                                for (InstanceInit init : instanceInits) {
                                    spliceInstanceInit(init, remap, this);
                                    renameSink.accept("ctor=" + hostInternal + "#" + descriptor
                                            + " appended=" + String.join(",", init.fields())
                                            + " mixin=" + init.declarer()
                                            + " basis=混入类的实例初始化段接在构造器 super/this 调用之后"
                                            + "（早于 @Inject at TAIL 的调用点）");
                                }
                            }
                        };
                    }
                    if (inits.isEmpty() || !CLINIT.equals(name) || !CLINIT_DESCRIPTOR.equals(descriptor)) {
                        return plain;
                    }
                    return new MethodVisitor(Opcodes.ASM9, plain) {
                        private boolean spliced;

                        @Override
                        public void visitInsn(int opcode) {
                            if (!spliced && opcode == Opcodes.RETURN) {
                                spliced = true;
                                spliceStaticInitialisers(inits, remap, this);
                            }
                            super.visitInsn(opcode);
                        }

                        @Override
                        public void visitMaxs(int maxStack, int maxLocals) {
                            super.visitMaxs(splicedMaxStack(maxStack,
                                    inits.stream().mapToInt(StaticInit::maxStack)), maxLocals);
                        }
                    };
                }

                @Override
                public void visitEnd() {
                    for (MemberScan source : tree.scans()) {
                        Set<String> localMethods = subset(emittedMethods, source.members());
                        Set<String> localFields = subset(closure.fields(), source.members());
                        if (localMethods.isEmpty() && localFields.isEmpty()) {
                            continue;
                        }
                        new ClassReader(source.bytes())
                                .accept(new Copier(writer, remap, localMethods, localFields), 0);
                    }
                    for (StaticInit init : inits) {
                        // 搬过的记号：常量值由类文件直接给，不产生任何 <clinit> 代码，运行期也不占状态。
                        super.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL
                                        | Opcodes.ACC_SYNTHETIC, markerName(init.declarer()), "Z", null,
                                Boolean.TRUE)
                                .visitEnd();
                    }
                    if (!inits.isEmpty() && !host.members().containsKey(CLINIT_KEY)) {
                        // 宿主原本没有静态初始化：新建一个，体就是接进来的那几段，再接一条 RETURN。
                        MethodVisitor fresh = super.visitMethod(Opcodes.ACC_STATIC, CLINIT, CLINIT_DESCRIPTOR,
                                null, null);
                        fresh.visitCode();
                        spliceStaticInitialisers(inits, remap, fresh);
                        fresh.visitInsn(Opcodes.RETURN);
                        fresh.visitMaxs(splicedMaxStack(0, inits.stream().mapToInt(StaticInit::maxStack)), 0);
                        fresh.visitEnd();
                    }
                    super.visitEnd();
                }
            }, 0);
        } catch (RuntimeException malformed) {
            return refuseMergeWriteFailure(malformed);
        }

        Map<String, HandlerMethod> handlers = new TreeMap<>();
        for (String key : handlerMembers) {
            if (keptOut.contains(key)) {
                continue;
            }
            Member member = tree.member(key);
            if (member == null) {
                return refuseMissingHandler(key, tree.root());
            }
            // 描述符必须跟 Copier 写出去的那份一致：合入后成员签名里凡是「混响类自身」的类型都会被换成宿主类，
            // 而发调用处压进第一个形参位的是宿主的 this。登记原样描述符会让两句话对不上——宿主类地址被塞进
            // 一个仍写着混响类的形参，校验器判 Argument 1: expected Lmixin; but found Lhost;。
            // {@code ownerIsInterface} 必须照实报：宿主是接口（fabric 的 {@code OxidizableMixin} 就是往接口
            // {@code class_5955} 里合一个 private static 处理器）时，调用点的符号引用必须是
            // {@code InterfaceMethodref}——这里写死 false，JVM 在第一次调用就抛
            // {@code IncompatibleClassChangeError: Method … must be InterfaceMethodref constant}。
            handlers.put(mixin.name().replace('/', '.') + "#" + key, new HandlerMethod(
                    hostInternal, methodNames.get(key), remap.descriptor(member.descriptor()),
                    member.access(), isInterface(hostBytes), member.coerced(), member.returnCoerced()));
        }
        return new Applied(writer.toByteArray(), handlers);
    }

    /**
     * 成员是不是声明在宿主的某位祖先上：是的话返回那个祖先的内部名。
     *
     * <p>为什么不能"宿主自己没有就判不存在"：{@code @Shadow} 常用来引用父类声明的字段（例如
     * {@code ServerPlayerEntity} 上的 {@code field_3699} 被声明在更上层的 {@code Player} 里），
     * 而字段/方法解析本来就会沿父类链走，宿主直接用是合法的。
     *
     * <p>为什么只认<b>同签名</b>的祖先成员：同名不同类型的成员在 JVM 里是两个不同的成员，
     * "找到了同名的就认"会让引用静默指向另一格——那比拒绝难查得多。链上有环或类表缺条目时一律返回空。
     */
    private static ChainLookup inheritanceDeclarer(
            String hostInternal, String key, Map<String, byte[]> classTable) {
        Set<String> seen = new LinkedHashSet<>();
        String current = hostInternal;
        while (current != null && !"java/lang/Object".equals(current) && seen.add(current)) {
            ChainLookup step = chainStep(current, key, classTable);
            if (step instanceof ChainLookup.Found found) {
                return new ChainLookup.Found(found.declarer());
            }
            if (step instanceof ChainLookup.Unreadable unreadable) {
                return unreadable;
            }
            current = ((ChainLookup.Next) step).next();
        }
        return new ChainLookup.Absent();
    }

    /** 沿链走一步：这个类自己声明了就是 Found，否则给下一环，读不出来就是 Unreadable。 */
    private static ChainLookup chainStep(String internalName, String key, Map<String, byte[]> classTable) {
        byte[] bytes = classTable.get(internalName);
        if (bytes == null) {
            return refuseChainEntry("类表里没有 " + internalName + "，父链查不下去");
        }
        MemberScan scan;
        try {
            scan = MemberScan.of(bytes);
        } catch (RuntimeException malformed) {
            return refuseChainEntry("类表里的 " + internalName + " 读不出结构: " + Failures.messageOf(malformed));
        }
        if (scan.members().containsKey(key)) {
            return new ChainLookup.Found(internalName);
        }
        return new ChainLookup.Next(scan.superName());
    }

    /** 拒绝汇总口：查不下去要带原因回去，不能当作"祖先没有这个成员"。 */
    private static ChainLookup refuseChainEntry(String reason) {
        return new ChainLookup.Unreadable(reason);
    }

    /** 继承链查询的三种结局：找到了声明者 / 链上都没有 / 查不下去。三种不能并成两种。 */
    private sealed interface ChainLookup {
        record Found(String declarer) implements ChainLookup {}

        record Next(String next) implements ChainLookup {}

        record Absent() implements ChainLookup {}

        record Unreadable(String reason) implements ChainLookup {}
    }

    private static Set<String> subset(Set<String> keys, Map<String, Member> declared) {
        Set<String> local = new TreeSet<>();
        for (String key : keys) {
            if (declared.containsKey(key)) {
                local.add(key);
            }
        }
        return local;
    }

    /**
     * 合入宿主时这个成员叫什么。
     *
     * <p>宿主没有同名成员：原样搬。宿主已经有同名同描述符成员：<b>加前缀</b>，不再判冲突——
     * 那通常是另一个 Mixin 刚合进来的同名私有助手（sodium 的 {@code onReload} 就是两个 Mixin 各有一份），
     * 上游 Mixin 用给合并成员加前缀的方式消除这种歧义，我们跟着上游走。真正该拒的是同一份制品里
     * 同一个 Mixin 自己声明两遍同名成员，那条在收集阶段就拦下了，与这里不是同一条路。
     *
     * <p>前缀完全由 Mixin 类名推出（简单名 + 全名哈希前 8 位），没有任何随机量或递增序号：
     * 同一份输入两次必须得到同一套字节码，否则「同树可比」这件事就没了。
     *
     * <p><b>名字位只许放名字，不许放键</b>：{@code key} 是 {@code name+descriptor}
     * （{@code onLoadBlockEntity(Lnet/minecraft/class_2586;…)V}）。把它写进 method 的 name 位，JVM 在
     * {@code defineClass} 直接判 {@code ClassFormatError: Illegal method name}。两个混入类声明同签名处理器时
     * 必然走到这条分支（{@code class_2818} 那一发就是 client 与 server 两个 {@code WorldChunkMixin}
     * 各有一个 {@code onLoadBlockEntity}），历史上这里正好把键当成了名字。
     */
    private static String mergedName(MemberScan host, Tree tree, String key, String projectedKey) {
        if (!host.members().containsKey(key) && !host.members().containsKey(projectedKey)) {
            return tree.member(key).name();
        }
        String declarer = tree.declarerOf(key);
        return MERGED_PREFIX + simpleName(declarer) + "$" + nameHash(declarer) + "$" + tree.member(key).name();
    }

    /** Mixin 类全名的稳定短哈希：只用来区分「不同包里同简单名」的 Mixin。 */
    private static String nameHash(String internalName) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(internalName.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder text = new StringBuilder();
            for (int index = 0; index < 4; index++) {
                text.append(String.format("%02x", digest[index]));
            }
            return text.toString();
        } catch (java.security.NoSuchAlgorithmException missing) {
            throw new IllegalStateException("JVM 必须提供 SHA-256；没有它就无法给合入成员算稳定前缀", missing);
        }
    }

    private static String simpleName(String internalName) {
        int slash = internalName.lastIndexOf('/');
        return slash < 0 ? internalName : internalName.substring(slash + 1);
    }

    /**
     * 要搬的成员：方法、字段、被引用但留在宿主的 {@code @Shadow} 成员，以及**被处理器写入**的字段
     * （后者要单独核一遍：写宿主的 {@code static final} 只许发生在该类的 {@code <clinit>} 里）。
     */
    private record Closure(Set<String> methods, Set<String> fields, Set<String> shadows, Set<String> written,
            Optional<TransformRejectionCode> problemCode, Optional<String> problem) {

        private Closure {
            methods = Set.copyOf(methods);
            fields = Set.copyOf(fields);
            shadows = Set.copyOf(shadows);
            written = Set.copyOf(written);
        }
    }

    private static Closure refuseClosure(TransformRejectionCode code, String reason) {
        return new Closure(Set.of(), Set.of(), Set.of(), Set.of(), Optional.of(code), Optional.of(reason));
    }

    /**
     * 一段要合入宿主 {@code <clinit>} 的静态初始化。
     *
     * @param declarer 声明它的混入类
     * @param bytes    那个类的字节（只取它的 {@code <clinit>}）
     * @param maxStack 它的体的栈深：搬进宿主之后宿主的 {@code <clinit>} 至少要这么大
     * @param unsafeReason 空串 = 可以搬；非空 = 为什么不能搬（带码拒绝用）
     */
    private record StaticInit(String declarer, byte[] bytes, int maxStack, String unsafeReason) {}

    /**
     * 哪些混入类的静态初始化要合进去。
     *
     * <p><b>为什么是内联进 {@code <clinit>} 而不是搬成一个静态方法再调</b>：{@code putstatic} 写
     * {@code static final} 字段时，JVMS §6.5 要求「字段声明在本类，且指令出现在本类的 {@code <clinit>} 里」，
     * 否则运行期抛 {@code IllegalAccessError: Update to static final field … attempted from a different method}。
     * 真实制品恰好是这个形态（{@code SimpleRegistryMixin.VANILLA_NAMESPACES} 是
     * {@code ACC_PRIVATE|ACC_STATIC|ACC_FINAL}），搬成独立方法等于把 NPE 换成另一个必崩。
     * 上游 Mixin 也是把这段体并进目标类的 {@code <clinit>}。
     *
     * <p><b>为什么拒绝「体里用了局部变量槽」的静态初始化</b>：内联进宿主 {@code <clinit>} 意味着两段体共用同一个
     * 局部变量数组。宿主那一段的槽已经按它自己的编号写死，我们的体再用同一批槽就是互相踩。壳里没有第二套编号，
     * 所以这种形态不搬（带码拒绝），不写一份「可能对」的字节。<b>栈帧不用动</b>：不占局部变量槽的体里，
     * 帧的「locals 与上一帧相同」这一类压缩编码在搬前搬后逐字相同——入口状态与源方法一致，宿主原有的帧也照旧
     * 相对同一个空 locals 算，所以两段体的帧可以原样接起来。
     *
     * <p><b>搬过的记号</b>：宿主里已有 {@code unimute$clinit$<hash>} 这个常量字段就说明这份初始化已经在里面了
     * （两条合入路径撞在同一个宿主上）。不搬第二次：静态初始化跑两遍是副作用跑两遍，不是幂等。
     */
    private static List<StaticInit> staticInitialisers(Tree tree, MemberScan host) {
        List<StaticInit> planned = new ArrayList<>();
        List<MemberScan> scans = tree.scans();
        for (int index = scans.size() - 1; index >= 0; index--) {
            MemberScan source = scans.get(index);
            if (!source.members().containsKey(CLINIT_KEY)) {
                continue;
            }
            if (host.members().containsKey(markerName(source.name()) + "Z")) {
                continue;
            }
            int[] body = initShape(source.bytes());
            String unsafe = body[1] > 0
                    ? "它的体用了 " + body[1] + " 个局部变量槽；内联进宿主 <clinit> 会与宿主自己那段的槽号互相踩"
                    : "";
            planned.add(new StaticInit(source.name(), source.bytes(), body[0], unsafe));
        }
        return planned;
    }

    /**
     * 混入类构造器里的**实例初始化段**：字段值由它自己算出来（{@code fabric_addObjectEvent = EventFactory…}），
     * 而构造器从来不是合入目标——只搬字段不搬这段，宿主的字段就恒为 {@code null}（真机首帧
     * {@code NullPointerException: this.fabric_addObjectEvent is null}）。
     *
     * <p>上游 Mixin 的 {@code attachFields} 做的就是这件事：把混入类的实例初始化段接进目标构造器。
     * 位置取「构造器自己那次 {@code invokespecial <init>}（super/this 调用）之后」——与上游一致，
     * 也因此**早于** {@code @Inject(at = TAIL)} 写在 {@code RETURN} 前的调用点：处理器看到的是已初始化的字段。
     *
     * @param declarer 声明它的混入类
     * @param bytes    那个类的字节（只取它的 {@code <init>}）
     * @param fields   这段赋值覆盖的字段键（{@code name+descriptor}，已按合入规则改过名）
     */
    private record InstanceInit(String declarer, byte[] bytes, List<String> fields, int maxStack) {}

    /**
     * 谁在写这一格：沿族的成员引用表找一条「对该字段的写」的所属方法，返回 {@code name+descriptor}。
     *
     * <p>只为拒绝理由服务——读者要能一眼看出「是哪个处理器在写、而它为什么不在 {@code <init>} 里」。
     * 解析不到就返回空串，理由里会写明「写入者解析不到」，不猜。
     */
    private static String writingMember(Tree tree, String fieldKey) {
        for (MemberScan scan : tree.scans()) {
            for (Map.Entry<String, List<Reference>> entry : scan.references().entrySet()) {
                for (Reference reference : entry.getValue()) {
                    if (reference.kind() == Reference.Kind.FIELD && reference.writes()
                            && reference.member().equals(fieldKey)) {
                        return entry.getKey();
                    }
                }
            }
        }
        return "";
    }

    /**
     * 混入类构造器里引用到的**本族成员**：自己字段的读写、自己方法的调用、{@code invokedynamic} 引导句柄指向的合成方法。
     *
     * <p>这些引用和「处理器用到的成员」是同一件事的两半：段要接进宿主构造器，引用就必须跟着搬并改名，
     * 否则接过去的那段在运行期找不到目标（{@code NoSuchMethodError: …lambda$new$1}）。
     * 加进闭包种子之后，解析不到会在闭合期以「成员没有落点」带码拒绝，而不是留到运行期。
     */
    private record CtorReferences(Set<String> methods, Set<String> fields) {}

    private static CtorReferences constructorReferences(Tree tree) {
        Set<String> methods = new TreeSet<>();
        Set<String> fields = new TreeSet<>();
        for (MemberScan scan : tree.scans()) {
            org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
            new ClassReader(scan.bytes()).accept(node, 0);
            for (MethodNode ctor : node.methods) {
                if (!"<init>".equals(ctor.name)) {
                    continue;
                }
                for (AbstractInsnNode insn : ctor.instructions) {
                    if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field
                            && field.owner.equals(node.name)) {
                        fields.add(field.name + field.desc);
                    }
                    if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call
                            && call.owner.equals(node.name) && !call.name.equals("<init>")) {
                        methods.add(call.name + call.desc);
                    }
                    if (insn instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
                        for (Object argument : indy.bsmArgs) {
                            if (argument instanceof org.objectweb.asm.Handle handle
                                    && handle.getOwner().equals(node.name)) {
                                methods.add(handle.getName() + handle.getDesc());
                            }
                        }
                    }
                }
            }
        }
        return new CtorReferences(methods, fields);
    }

    /** 实例初始化段这一档的两种结局：能搬的几段，或者「哪一段搬不了、为什么」。 */
    private sealed interface InitScan permits InitUsable, InitUnusable {}

    private record InitUsable(List<InstanceInit> inits) implements InitScan {}

    private record InitUnusable(String declarer, String problem) implements InitScan {}

    /**
     * 挑出可搬的实例初始化段；搬不了就带码拒绝，**不许跳过这一段继续**。
     *
     * <p>可搬的判据（缺一条就拒）：
     * <ul>
     *   <li>构造器只有一条 {@code RETURN}、没有 {@code ATHROW}、没有异常表——多出口的段接进去会改变控制流；</li>
     *   <li>段里**不写局部变量**（{@code xSTORE}/{@code IINC} 一条都不许）：宿主构造器的帧按自己的槽号写下，
     *       接进来的段占槽就是互相踩；</li>
     *   <li>每个 {@code putfield} 写的字段都在本次合入的字段集里（{@code fieldNames}）；</li>
     *   <li>不读**没合入**的自己字段——那种读到的必然是 null，接进去等于把 null 传播得更远。</li>
     * </ul>
     */
    private static InitScan instanceInits(Tree tree, Map<String, String> fieldNames) {
        List<InstanceInit> inits = new ArrayList<>();
        for (MemberScan scan : tree.scans()) {
            org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
            new ClassReader(scan.bytes()).accept(node, 0);
            for (MethodNode ctor : node.methods) {
                if (!"<init>".equals(ctor.name)) {
                    continue;
                }
                String problem = initialiserProblem(node, ctor, fieldNames);
                if (!problem.isEmpty()) {
                    return new InitUnusable(scan.name(), problem);
                }
                List<String> written = writtenFields(node, ctor, fieldNames);
                if (!written.isEmpty()) {
                    inits.add(new InstanceInit(scan.name(), scan.bytes(), written, ctor.maxStack));
                }
            }
        }
        return new InitUsable(List.copyOf(inits));
    }

    /** 段能不能搬：空串可以，否则是理由。 */
    private static String initialiserProblem(
            org.objectweb.asm.tree.ClassNode node, MethodNode ctor, Map<String, String> fieldNames) {
        if (ctor.tryCatchBlocks != null && !ctor.tryCatchBlocks.isEmpty()) {
            return "构造器带异常表：接进宿主构造器会改变异常路径";
        }
        int returns = 0;
        AbstractInsnNode[] instructions = ctor.instructions.toArray();
        for (int index = 0; index < instructions.length; index++) {
            AbstractInsnNode insn = instructions[index];
            int opcode = insn.getOpcode();
            if (opcode == Opcodes.RETURN) {
                returns++;
            }
            if (opcode == Opcodes.ATHROW && !assertionScaffold(ctor.instructions.toArray(), index)) {
                return "构造器里有 athrow：多出口的段不接（javac 给「构造器不该被调用」的混入类生成的 "
                        + "`throw new AssertionError()` 尾部不算，那一截不搬）";
            }
            if (opcode == Opcodes.IINC || (opcode >= Opcodes.ISTORE && opcode <= Opcodes.ASTORE)) {
                return "初始化段写局部变量槽：接进宿主构造器会与它的槽号互相踩";
            }
            if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field
                    && field.owner.equals(node.name) && field.getOpcode() == Opcodes.GETFIELD
                    && !fieldNames.containsKey(field.name + field.desc)) {
                return "初始化段读了没有合入的字段 " + field.name + field.desc + "：接进去读到的必然是 null";
            }
            if (insn instanceof org.objectweb.asm.tree.FieldInsnNode written
                    && written.owner.equals(node.name) && written.getOpcode() == Opcodes.PUTFIELD
                    && !fieldNames.containsKey(written.name + written.desc)) {
                return "初始化段写了一个本次没合入的字段 " + written.name + written.desc
                        + "：接进去会写到宿主没有的那一格";
            }
        }
        // 两条合法形态：一条 RETURN（正常构造器）；或零条 RETURN + javac 的 AssertionError 脚手架收尾
        // （「构造器不该被调用」的混入类就是这样，段在脚手架之前结束）。
        boolean scaffolded = segmentEnd(instructions) < instructions.length;
        if (returns > 1 || (returns == 0 && !scaffolded)) {
            return "构造器有 " + returns + " 条 RETURN：多出口的段不接";
        }
        return "";
    }

    /**
     * javac 会给「构造器不该被调用」的混入类生成 {@code throw new AssertionError()} 的尾部
     * （形态：{@code NEW java/lang/AssertionError; DUP; INVOKESPECIAL <init>; ATHROW}）。
     *
     * <p>那一截是**脚手架**，不是初始化：段在它之前就结束（真正的初始化就是它前面那几句赋值）。
     * 判据只认这四条连续指令，别的 {@code athrow} 一律按「多出口」拒。
     */
    private static boolean assertionScaffold(AbstractInsnNode[] instructions, int athrowIndex) {
        return athrowIndex >= 3
                && instructions[athrowIndex - 1] instanceof org.objectweb.asm.tree.MethodInsnNode init
                && init.getOpcode() == Opcodes.INVOKESPECIAL && init.owner.equals("java/lang/AssertionError")
                && instructions[athrowIndex - 2].getOpcode() == Opcodes.DUP
                && instructions[athrowIndex - 3] instanceof org.objectweb.asm.tree.TypeInsnNode created
                && created.getOpcode() == Opcodes.NEW && created.desc.equals("java/lang/AssertionError");
    }

    /** 段在哪儿结束：有 AssertionError 脚手架就在它之前，否则在 {@code RETURN} 之前。 */
    private static int segmentEnd(AbstractInsnNode[] instructions) {
        for (int index = instructions.length - 1; index >= 0; index--) {
            if (instructions[index].getOpcode() == Opcodes.ATHROW
                    && assertionScaffold(instructions, index)) {
                return index - 3;
            }
        }
        return instructions.length;
    }

    /** 这段赋值覆盖哪些字段（已换成合入后的名字）。 */
    private static List<String> writtenFields(
            org.objectweb.asm.tree.ClassNode node, MethodNode ctor, Map<String, String> fieldNames) {
        Set<String> written = new TreeSet<>();
        for (AbstractInsnNode insn : ctor.instructions) {
            if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field
                    && field.owner.equals(node.name) && field.getOpcode() == Opcodes.PUTFIELD) {
                // initialiserProblem 已经核过「写的字段都在本次合入的字段集里」，这里取不到就是判据脱节。
                String emitted = java.util.Objects.requireNonNull(fieldNames.get(field.name + field.desc),
                        () -> "初始化段写的字段没有合入名：" + field.name + field.desc);
                written.add(emitted + field.desc);
            }
        }
        return List.copyOf(written);
    }

    /** 把一段实例初始化接进宿主构造器：super/this 调用之后、原语句之前。 */
    private static void spliceInstanceInit(InstanceInit init, Remap remap, MethodVisitor sink) {
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new ClassReader(init.bytes()).accept(node, 0);
        MethodVisitor writer = new RemappingMethodVisitor(sink, remap);
        for (MethodNode method : node.methods) {
            if (!"<init>".equals(method.name)) {
                continue;
            }
            boolean afterSuper = false;
            AbstractInsnNode[] instructions = method.instructions.toArray();
            int end = segmentEnd(instructions);
            for (int index = 0; index < instructions.length; index++) {
                AbstractInsnNode insn = instructions[index];
                if (insn instanceof org.objectweb.asm.tree.LabelNode
                        || insn instanceof org.objectweb.asm.tree.LineNumberNode
                        || insn instanceof org.objectweb.asm.tree.FrameNode) {
                    continue;
                }
                if (!afterSuper) {
                    afterSuper = insn instanceof org.objectweb.asm.tree.MethodInsnNode call
                            && call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>");
                    continue;
                }
                if (index >= end || insn.getOpcode() == Opcodes.RETURN) {
                    break;
                }
                insn.accept(writer);
            }
        }
    }

    /** 搬过的记号：一个带 ConstantValue 的 {@code boolean} 常量，不产生任何 <clinit> 代码。 */
    private static String markerName(String declarer) {
        return MERGED_PREFIX + "clinit$" + nameHash(declarer);
    }

    /**
     * 静态初始化体的两项读数：需要的栈深，以及它用掉的局部变量槽数。
     *
     * <p>槽数取 {@code max_locals} 与「真的写了某个槽」两者的大者：{@code max_locals} 只由 javac 写在 Code 属性里，
     * 而我们自己的合成夹具可能两者不一致，判「会不会踩槽」要按实际指令来。
     */
    private static int[] initShape(byte[] bytes) {
        int[] shape = {0, 0};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!CLINIT.equals(name) || !CLINIT_DESCRIPTOR.equals(descriptor)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMaxs(int maxStack, int maxLocals) {
                        shape[0] = Math.max(shape[0], maxStack);
                        shape[1] = Math.max(shape[1], maxLocals);
                    }

                    @Override
                    public void visitVarInsn(int opcode, int varIndex) {
                        shape[1] = Math.max(shape[1], varIndex + 1);
                    }

                    @Override
                    public void visitIincInsn(int varIndex, int increment) {
                        shape[1] = Math.max(shape[1], varIndex + 1);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return shape;
    }

    /**
     * 把一个混入类的 {@code <clinit>} 体接进宿主的 {@code <clinit>}：成员引用走同一套 {@link Remap}。
     *
     * <p><b>体末尾那条 {@code RETURN} 一律摘掉</b>：接在宿主 {@code <clinit>} 的 {@code RETURN} 之前时，它后面
     * 若还留着一条 {@code RETURN}，宿主原本的 {@code RETURN} 就成了<b>不可达指令</b>，而 52 版以上的不可达段
     * 同样要求栈帧，宿主的体又没有——JVM 判 {@code VerifyError: Expecting a stack map frame}，报在宿主类上。
     * 摘掉之后控制顺着落进宿主自身那条 {@code RETURN}；宿主原本没有 {@code <clinit>} 时由调用方补一条。
     */
    private static void spliceStaticInitialisers(List<StaticInit> inits, Remap remap, MethodVisitor into) {
        for (StaticInit init : inits) {
            ClassNode node = new ClassNode();
            new ClassReader(init.bytes()).accept(node, 0);
            for (MethodNode method : node.methods) {
                if (!CLINIT.equals(method.name) || !CLINIT_DESCRIPTOR.equals(method.desc)) {
                    continue;
                }
                dropTerminalReturn(method);
                method.accept(new RemappingMethodVisitor(new BodyOnly(into), remap));
            }
        }
    }

    /** 摘掉体末尾那条 {@code RETURN}（沿最后一条<b>指令</b>找，跳过它后面的标签与行号）。 */
    private static void dropTerminalReturn(MethodNode method) {
        AbstractInsnNode last = method.instructions.getLast();
        while (last != null && last.getOpcode() < 0) {
            last = last.getPrevious();
        }
        if (last != null && last.getOpcode() == Opcodes.RETURN) {
            method.instructions.remove(last);
        }
    }

    /**
     * 接进宿主方法体之后需要的栈深：宿主自己那段与各段的**较大者**。
     *
     * <p><b>唯一入口</b>：静态初始化（`<clinit>`）与实例初始化（`<init>`）两处都走这一个函数。
     * 两处各写一份的后果是「改一处漏另一处」，而症状是同一种：宿主方法的 `max_stack` 只够它自己用，
     * 接进来的段更深，JVM 在 `defineClass` 就判 `VerifyError: Operand stack overflow`
     * （实例那一路实测撞到过：`Operand stack overflow @ new`）。
     *
     * @param hostMaxStack 宿主方法自己声明的栈深（新建体时传 0）
     * @param segments     各段自己声明的栈深
     */
    private static int splicedMaxStack(int hostMaxStack, java.util.stream.IntStream segments) {
        return Math.max(hostMaxStack, segments.max().orElse(0));
    }

    /**
     * 一段被搬走的方法体：只要指令与标签，不要它自己的方法头与注解。
     *
     * <p>{@code visitCode}/{@code visitMaxs}/{@code visitEnd} 是「方法从这里开始/结束」的边界，接在宿主的
     * {@code <clinit>} 后面会把宿主的方法就此截断；注解属于混入类自己，也不该跟着搬过去。
     */
    private static final class BodyOnly extends MethodVisitor {

        private BodyOnly(MethodVisitor delegate) {
            super(Opcodes.ASM9, delegate);
        }

        @Override
        public void visitCode() {}

        @Override
        public void visitMaxs(int maxStack, int maxLocals) {}

        @Override
        public void visitEnd() {}

        @Override
        public void visitParameter(String name, int access) {}

        @Override
        public org.objectweb.asm.AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            return null;
        }

        @Override
        public org.objectweb.asm.AnnotationVisitor visitAnnotationDefault() {
            return null;
        }

        @Override
        public org.objectweb.asm.AnnotationVisitor visitTypeAnnotation(
                int typeRef, org.objectweb.asm.TypePath typePath, String descriptor, boolean visible) {
            return null;
        }

        @Override
        public org.objectweb.asm.AnnotationVisitor visitParameterAnnotation(
                int parameter, String descriptor, boolean visible) {
            return null;
        }
    }

    /** 混入链要并进宿主类头的接口，加上实现它们的成员键。 */
    private record InterfaceMerge(List<String> interfaces, Set<String> members) {

        private InterfaceMerge {
            interfaces = List.copyOf(interfaces);
            members = Set.copyOf(members);
        }
    }

    /**
     * 混入类自己 {@code implements} 的接口要不要并进宿主，以及实现它们的成员是哪几个。
     *
     * <p><b>为什么必须并</b>：上游 Mixin 把混入类的接口当成<b>目标类</b>的接口，模组就按那个接口判类型
     * （fabric 的 {@code FlammableBlockRegistryImpl.getInstance} 第一句是
     * {@code if (!(block instanceof FireBlockHooks)) throw new RuntimeException("Not a hookable fire block: " + block);}）。
     * 接口不并进宿主时，注入落点、回调时机全都对，模组照样在构造器里炸——而且看起来像「回调对象错了」，
     * 那是最容易把人引到改注入时机上的假线索。
     *
     * <p><b>实现怎么定</b>：{@code javac} 保证具体混入类一定实现了自己声明的接口，所以把混入链上
     * {@code public}、非 {@code static}、非 {@code abstract}、非 {@code <init>}/{@code <clinit>}、非 {@code @Shadow}
     * 的方法一并搬走就够了，不需要读接口自己的字节（那字节常常不在本次输入里）。
     *
     * <p><b>这些方法不许改名</b>：名字一改就不实现那个接口了。宿主自己已经声明了同名同描述符的成员时，
     * 让位给宿主那一份——接口已经由它满足。
     */
    private static InterfaceMerge interfaceMerge(Tree tree, MemberScan host) {
        Set<String> present = new LinkedHashSet<>(host.interfaces());
        List<String> adopted = new ArrayList<>();
        for (MemberScan scan : tree.scans()) {
            for (String implemented : scan.interfaces()) {
                if (present.add(implemented)) {
                    adopted.add(implemented);
                }
            }
        }
        if (adopted.isEmpty()) {
            return new InterfaceMerge(List.of(), Set.of());
        }
        Set<String> members = new TreeSet<>();
        for (MemberScan scan : tree.scans()) {
            for (Map.Entry<String, Member> entry : scan.members().entrySet()) {
                Member member = entry.getValue();
                if (member.kind() != Member.Kind.METHOD || member.shadow()) {
                    continue;
                }
                if (member.name().equals(CLINIT) || member.name().equals("<init>")) {
                    continue;
                }
                if ((member.access() & Opcodes.ACC_PUBLIC) == 0
                        || (member.access() & Opcodes.ACC_STATIC) != 0
                        || (member.access() & Opcodes.ACC_ABSTRACT) != 0) {
                    continue;
                }
                if (host.members().containsKey(entry.getKey())) {
                    continue;
                }
                members.add(entry.getKey());
            }
        }
        return new InterfaceMerge(adopted, members);
    }

    /** 静态初始化体里指向同族另一个类的成员引用：那种引用改指宿主之后未必有对应物，要单独核。 */
    private record FamilyReference(boolean method, String key, String owner) {}

    /**
     * 一条 {@code <clinit>} 体里指向<b>别的</b>混入类的成员引用。
     *
     * <p>为什么单独扫一遍：成员引用记录（{@link MemberScan#references()}）只收集 {@code owner} 等于本类的那些，
     * 换到合入这一步就看不见「父混入类的成员被声明在父混入类名下」的引用——它进不了闭合，于是不会被搬，
     * 而 {@link Remap} 会把它的 owner 改成宿主。结果是核过了、写出来指向一个不存在的成员，比直接拒更贵。
     */
    private static List<FamilyReference> familyReferencesOutside(StaticInit init, Tree tree) {
        List<FamilyReference> found = new ArrayList<>();
        Set<String> owners = tree.owners();
        new ClassReader(init.bytes()).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!CLINIT.equals(name) || !CLINIT_DESCRIPTOR.equals(descriptor)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDescriptor) {
                        if (owners.contains(owner) && !owner.equals(init.declarer())) {
                            found.add(new FamilyReference(false, fieldName + fieldDescriptor, owner));
                        }
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String invoked, String invokedDescriptor,
                            boolean isInterface) {
                        if (owners.contains(owner) && !owner.equals(init.declarer())) {
                            found.add(new FamilyReference(true, invoked + invokedDescriptor, owner));
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found;
    }

    /**
     * 从处理器出发做闭合：处理器调用的本族方法继续展开，本族字段登记（{@code @Shadow} 的单独记）。
     *
     * <p>静态初始化的引用也进同一条闭合：只被 {@code <clinit>} 引用的字段（fabric-api 的
     * {@code VANILLA_NAMESPACES} 就是这种）必须跟着搬，否则 {@code putstatic} 写到一个没搬过来的字段上。
     */
    private static Closure closure(Tree tree, Set<String> needed, List<StaticInit> inits,
            Set<String> seededFields) {
        Set<String> methods = new TreeSet<>();
        // 构造器里读写的字段也要一起搬：它们进不了「处理器可达」那条链，但段接过去之后要能写到宿主那一格。
        Set<String> fields = new TreeSet<>(seededFields);
        Set<String> shadows = new TreeSet<>();
        Set<String> written = new TreeSet<>();
        Deque<String> work = new ArrayDeque<>();
        for (String member : needed) {
            if (tree.member(member) == null) {
                return refuseClosure(TransformRejectionCode.MERGE_MEMBER_ABSENT,
                        "计划声明的处理器 " + member + " 不在 " + tree.root() + " 的成员表里");
            }
            work.add(member);
        }
        for (StaticInit init : inits) {
            for (Reference reference : tree.clinitReferences(init.declarer())) {
                Optional<Closure> problem =
                        follow(tree, reference, CLINIT_KEY, "静态初始化", work, fields, shadows, written);
                if (problem.isPresent()) {
                    return problem.get();
                }
            }
        }
        while (!work.isEmpty()) {
            String member = work.removeFirst();
            if (methods.contains(member)) {
                continue;
            }
            Member declared = tree.member(member);
            if (declared == null) {
                return refuseClosure(TransformRejectionCode.MERGE_MEMBER_ABSENT,
                        "处理器链上的 " + member + " 在 " + tree.root() + " 及其父类型里都没有声明"
                                + probed(tree));
            }
            if (declared.kind() != Member.Kind.METHOD) {
                return refuseClosure(TransformRejectionCode.MERGE_MEMBER_ABSENT,
                        "处理器链上的 " + member + " 被当成方法用，但它是一条字段");
            }
            methods.add(member);
            for (Reference reference : tree.references(member)) {
                Optional<Closure> problem = follow(tree, reference, member, "处理器", work, fields, shadows, written);
                if (problem.isPresent()) {
                    return problem.get();
                }
            }
        }
        return new Closure(methods, fields, shadows, written, Optional.empty(), Optional.empty());
    }

    /**
     * 一处成员引用怎么进闭合：本族方法继续展开、字段登记、{@code @Shadow} 记在影子表里、把 Mixin 类自己当类型用就拒。
     *
     * @param from {@code <clinit>()V} 或处理器成员键，只用于拒绝理由
     * @param noun 拒绝理由里的主语：处理器说「处理器」，静态初始化说「静态初始化」
     */
    private static Optional<Closure> follow(Tree tree, Reference reference, String from, String noun,
            Deque<String> work, Set<String> fields, Set<String> shadows, Set<String> written) {
        if (reference.kind() == Reference.Kind.SELF_TYPE) {
            // 类字面量（`ldc ThisMixin`）是静态用法：运行期那个类由模组加载器提供，宿主加载器的模组兜底答得上，
            // 合入后只需要「那个类存在」，不需要「宿主实例是那个类型」。真机 fabric-registry-sync-v0 的
            // SimpleRegistryMixin.<clinit> 就是这一种（desiredAssertionStatus 与 LoggerFactory.getLogger）。
            if (reference.staticUsage()) {
                return Optional.empty();
            }
            return Optional.of(refuseClosure(TransformRejectionCode.MERGE_SELF_TYPE_REFERENCE,
                    noun + " " + from + " 把 Mixin 类当类型用（" + reference.detail()
                            + "）；这一种不是类字面量——合入后 this 是宿主实例、不是混入类的实例，"
                            + "这条引用没有对应物"));
        }
        Member target = tree.member(reference.member());
        if (target == null) {
            if (tree.externalDeclares(reference.member())) {
                // 外部声明（模组侧接口/父类）：成员本来就跑在模组加载器里，宿主类拿到的是那条继承链上的实现。
                // 不搬、不改 owner；调用点原样保留（宿主类实现该接口后按正常虚调用解析）。
                return Optional.empty();
            }
            if (tree.platformDeclares(reference.member())) {
                // 平台声明（JDK 接口/父类，例如从 java.lang.Iterable 继承来的 iterator()）：运行期由 java.base 提供，
                // 我们既不搬也不需要搬。判据是问 JVM 要的那一格，不是「我们没它的字节」。
                return Optional.empty();
            }
            return Optional.of(refuseClosure(TransformRejectionCode.MERGE_MEMBER_ABSENT,
                    "成员 " + from + " 引用了 " + reference.member() + "，而 " + tree.root()
                            + " 及其父类都没有声明它" + probed(tree)));
        }
        if (target.shadow()) {
            shadows.add(reference.member());
            if (reference.writes()) {
                written.add(reference.member());
            }
            return Optional.empty();
        }
        if (reference.kind() == Reference.Kind.METHOD) {
            work.add(reference.member());
        } else {
            fields.add(reference.member());
            if (reference.writes()) {
                written.add(reference.member());
            }
        }
        return Optional.empty();
    }

    /** 声明将被搬成员的类各自的字节：给 {@link InnerClassConforming} 的 {@code sources} 参数用。 */
    private static Map<String, byte[]> scannedSources(Tree tree) {
        Map<String, byte[]> sources = new TreeMap<>();
        for (MemberScan scan : tree.scans()) {
            sources.put(scan.name(), scan.bytes());
        }
        return sources;
    }

    /**
     * 每个声明者里**真的要搬**的成员键：只有搬过去的那几段字节才决定「会不会引用到模组侧包私有类型」。
     *
     * <p>不按整类扫的理由：模组类里没被搬的成员照旧跑在模组加载器里，它们引用什么都是合法的。按整类扫会把
     * 「我们没搬的代码」算成要修的面，凭空多出一堆副本。
     */
    private static Map<String, Set<String>> scannedMembers(
            Tree tree, Set<String> emittedMethods, Closure closure, List<StaticInit> inits) {
        Map<String, Set<String>> members = new TreeMap<>();
        for (String key : emittedMethods) {
            members.computeIfAbsent(tree.declarerOf(key), unused -> new TreeSet<>()).add(key);
        }
        for (String key : closure.fields()) {
            members.computeIfAbsent(tree.declarerOf(key), unused -> new TreeSet<>()).add(key);
        }
        for (StaticInit init : inits) {
            members.computeIfAbsent(init.declarer(), unused -> new TreeSet<>()).add(CLINIT_KEY);
        }
        return members;
    }

    /** 一个 Mixin 类的成员索引：本族（自己 + 父类型）的成员，最近的声明优先。
     *
     * <p>父类型只沿本批输入里给出的字节走；链条断了就只认走得到的部分，不足的成员在闭合期报缺，
     * 不做"按名字猜一个"。
     */
    private static final class Tree {

        private final MemberScan root;
        /** **本族**：会被搬进宿主的类（混入类自己 + 它的父类型）。只有这一族进 owners、进静态初始化、进复制。 */
        private final List<MemberScan> scans;
        /**
         * **外部声明**：只用来回答「这一格是谁声明的」，一个成员都不搬。
         *
         * <p>为什么必须有它：处理器会调用**从模组侧普通接口/父类继承来的方法**（真机 {@code SimpleRegistryMixin}
         * 调 {@code fabric_writeAttachmentsToNbt}，声明在 {@code net/fabricmc/fabric/impl/attachment/AttachmentTargetImpl}
         * 这个接口上）。此前解析面只有「混入类自己的字节」，于是这类调用一律被判成「没有声明」并整条拒绝——
         * 24 条 {@code MERGE_MEMBER_ABSENT} 全是这一个原因。扩的是「能查到谁」，匹配仍是
         * {@code (owner, name, descriptor)} 精确匹配。
         */
        private final List<MemberScan> external;
        private final Set<String> missing = new TreeSet<>();
        /**
         * 走到**平台类**（JDK）就停下的那几格。
         *
         * <p>JDK 的字节不在我们任何一张类表里（它在 java.base 模块），所以「查不到」不等于「不存在」——
         * 真机 {@code SimpleRegistryMixin#remap} 调的 {@code iterator()} 就是继承自 {@code java.lang.Iterable}
         * 的那一格：链上每个类我们都有字节，但最后一跳进了 JDK。这一族要**问 JVM 自己**，不能按「没有声明」拒。
         */
        private final Set<String> platformStopped = new TreeSet<>();
        private final Map<String, MemberScan> declarers = new TreeMap<>();
        private final Map<String, MemberScan> externalDeclarers = new TreeMap<>();
        private final Map<String, List<Reference>> references = new TreeMap<>();

        private Tree(MemberScan root, List<MemberScan> scans, List<MemberScan> external, Set<String> missing,
                Set<String> platformStopped) {
            this.root = root;
            this.scans = List.copyOf(scans);
            this.external = List.copyOf(external);
            this.missing.addAll(missing);
            this.platformStopped.addAll(platformStopped);
            for (MemberScan scan : scans) {
                for (Map.Entry<String, Member> entry : scan.members().entrySet()) {
                    declarers.putIfAbsent(entry.getKey(), scan);
                }
                references.putAll(scan.references());
            }
            for (MemberScan scan : external) {
                for (Map.Entry<String, Member> entry : scan.members().entrySet()) {
                    externalDeclarers.putIfAbsent(entry.getKey(), scan);
                }
            }
        }

        /**
         * 沿继承链展开。
         *
         * @param relatives 本批的**混入类**字节：这些类属于本族，成员会被搬
         * @param resolution 解析面（模组类表 ∪ 宿主类表）：只用来找到「谁声明了那一格」，成员一个都不搬
         */
        private static Tree of(MemberScan root, byte[] rootBytes, Map<String, byte[]> relatives,
                Map<String, byte[]> resolution) {
            List<MemberScan> scans = new ArrayList<>();
            List<MemberScan> external = new ArrayList<>();
            Set<String> absent = new TreeSet<>();
            Set<String> platform = new TreeSet<>();
            Deque<String> queue = new ArrayDeque<>();
            Set<String> seen = new TreeSet<>();
            root.withBytes(rootBytes);
            scans.add(root);
            seen.add(root.name());
            if (root.superName() != null) {
                queue.add(root.superName());
            }
            queue.addAll(root.interfaces());
            while (!queue.isEmpty()) {
                String current = queue.poll();
                if (!seen.add(current)) {
                    continue;
                }
                byte[] familyBytes = relatives.get(current);
                byte[] resolved = familyBytes == null ? resolution.get(current) : familyBytes;
                if (resolved == null) {
                    // 平台类（JDK）本来就不在我们的任何一张表里：「没有它的字节」不构成缺证据，但也不能当成
                    // 「没人声明」——那一格要去问 JVM（见 platformDeclares）。
                    if (platformClass(current)) {
                        platform.add(current);
                    } else {
                        absent.add(current);
                    }
                    continue;
                }
                MemberScan scan = MemberScan.of(resolved).withBytes(resolved);
                if (familyBytes == null) {
                    external.add(scan);
                } else {
                    scans.add(scan);
                }
                if (scan.superName() != null) {
                    queue.add(scan.superName());
                }
                queue.addAll(scan.interfaces());
            }
            return new Tree(root, scans, external, absent, platform);
        }

        private String root() {
            return root.name();
        }

        private static boolean platformClass(String internalName) {
            return internalName.startsWith("java/") || internalName.startsWith("javax/")
                    || internalName.startsWith("jdk/") || internalName.startsWith("sun/");
        }

        /** 继承链上本批没有给出字节的类：拒绝理由里要点名，读者才知道我们探到哪儿为止。 */
        private Set<String> missing() {
            return Set.copyOf(missing);
        }

        private List<MemberScan> scans() {
            return scans;
        }

        /** 整条链（本族 + 外部声明）的类名，只用于理由文本。 */
        private Set<String> chainNames() {
            Set<String> names = new TreeSet<>();
            for (MemberScan scan : scans) {
                names.add(scan.name());
            }
            for (MemberScan scan : external) {
                names.add(scan.name());
            }
            return names;
        }

        /**
         * 引用里「要改指宿主」的那批 owner：本族里的**类**，加上混入类自己（它可能是接口 Mixin）。
         *
         * <p>接口不算：{@code invokeinterface} 的 owner 必须还是那个接口。把接口 owner 改指宿主会写出一句
         * 「语法合法、语义必炸」的字节，而 {@code WrittenBytecodeVerification} 抓不到它（owner 类型对、
         * 方法名对，只是那句调用在运行期解析不到）。
         */
        private Set<String> owners() {
            Set<String> owners = new TreeSet<>();
            for (MemberScan scan : scans) {
                if (scan.name().equals(root.name()) || (scan.classAccess & Opcodes.ACC_INTERFACE) == 0) {
                    owners.add(scan.name());
                }
            }
            return owners;
        }

        /** 这一格是不是**外部**声明的（模组侧接口/父类）：是的话调用点原样保留，一个成员都不搬。 */
        private boolean externalDeclares(String member) {
            return externalDeclarers.containsKey(member);
        }

        /**
         * 这一格是不是**平台类型**（JDK）声明的：链走到平台类就停了，那就问 JVM 自己。
         *
         * <p>为什么必须问而不是拒：{@code iterator()} 这种成员声明在 {@code java.lang.Iterable} 上，它的字节在
         * java.base 模块里、永远不在我们的类表里。按「查不到就是没有声明」拒，等于把「JDK 提供的成员」当缺证据——
         * 真机 {@code SimpleRegistryMixin} 的 7 条 {@code MERGE_MEMBER_ABSENT} 全是这一格。
         *
         * <p>判据是 {@code (名字, 描述符)} 精确匹配 {@code getMethods()/getFields()}；平台类加载不起来是**不该发生**
         * 的事（JDK 类永远在），所以抛而不是当成「没有」。
         */
        private boolean platformDeclares(String member) {
            int paren = member.indexOf('(');
            String name = paren < 0 ? member : member.substring(0, paren);
            String descriptor = paren < 0 ? "" : member.substring(paren);
            for (String platform : platformStopped) {
                String dotted = platform.replace('/', '.');
                // 只问**boot 模块拥有这个包**的类：这条口子一旦对着我们自己造的类开，就等于
                // 「模组侧我们没查到」也放行，那是放宽。「不是平台类型」是判据的否定结果，不是错误。
                if (!bootModuleOwns(dotted)) {
                    continue;
                }
                if (declares(requireBootClass(dotted), name, descriptor, paren < 0)) {
                    return true;
                }
            }
            return false;
        }

        /** 这个点分名所在的包是不是由 boot 层的某个模块拥有（{@code java.base} 这类）。不加载类，纯判据。 */
        private static boolean bootModuleOwns(String dottedName) {
            int dot = dottedName.lastIndexOf('.');
            String packageName = dot < 0 ? "" : dottedName.substring(0, dot);
            return ModuleLayer.boot().modules().stream()
                    .anyMatch(module -> module.getPackages().contains(packageName));
        }

        /**
         * 取那个 boot 类。只有在 {@link #bootModuleOwns} 已经说「这个包归 boot」之后才会走到这里，
         * 所以取不到就是我们判错了——抛出去，不折成「没有」。
         */
        private static Class<?> requireBootClass(String dottedName) {
            try {
                return Class.forName(dottedName, false, null);
            } catch (ClassNotFoundException absent) {
                throw new IllegalStateException("boot 模块拥有 " + dottedName + " 所在的包，却取不到这个类："
                        + "「是不是平台类型」这条判据把自己骗了", absent);
            }
        }

        /** 一个已加载的类型上有没有这一格（方法或字段，按名字 + 描述符精确匹配）。 */
        private static boolean declares(Class<?> type, String name, String descriptor, boolean field) {
            if (field) {
                return java.util.Arrays.stream(type.getFields())
                        .anyMatch(candidate -> candidate.getName().equals(name)
                                && org.objectweb.asm.Type.getDescriptor(candidate.getType()).equals(descriptor));
            }
            return java.util.Arrays.stream(type.getMethods())
                    .anyMatch(candidate -> candidate.getName().equals(name)
                            && org.objectweb.asm.Type.getMethodDescriptor(candidate).equals(descriptor));
        }

        /** 外部声明者的名字，只用于理由文本。 */
        private String externalDeclarerOf(String member) {
            MemberScan declarer = externalDeclarers.get(member);
            return declarer == null ? "" : declarer.name();
        }

        private Member member(String key) {
            MemberScan declarer = declarers.get(key);
            return declarer == null ? null : declarer.members().get(key);
        }

        private String declarerOf(String key) {
            MemberScan declarer = declarers.get(key);
            return declarer == null ? "<unknown>" : declarer.name();
        }

        private List<Reference> references(String member) {
            return references.getOrDefault(member, List.of());
        }

        /** 某个类自己的 {@code <clinit>} 引用了什么：同一键在不同混入类里各有一份体，不能按扁平表取。 */
        private List<Reference> clinitReferences(String declarer) {
            MemberScan scan = scanOf(declarer);
            return scan == null ? List.of() : scan.references().getOrDefault(CLINIT_KEY, List.of());
        }

        private MemberScan scanOf(String name) {
            for (MemberScan scan : scans) {
                if (scan.name().equals(name)) {
                    return scan;
                }
            }
            return null;
        }
    }

    /** 一个类的成员与成员引用。 */
    private static final class MemberScan extends ClassVisitor {

        private String name = "";
        private String superName;
        /** 类自己的访问位：方法级 {@code access} 参数在 {@code visitMethod} 的闭包里会遮蔽同名字段，所以另起一名。 */
        private int classAccess;
        private final List<String> interfaces = new ArrayList<>();
        private final Map<String, Member> members = new TreeMap<>();
        private final Map<String, List<Reference>> references = new TreeMap<>();
        private byte[] bytes = new byte[0];

        private MemberScan() {
            super(Opcodes.ASM9);
        }

        private MemberScan withBytes(byte[] source) {
            this.bytes = source;
            return this;
        }

        private byte[] bytes() {
            return bytes;
        }

        private String name() {
            return name;
        }

        private String superName() {
            return superName;
        }

        private List<String> interfaces() {
            return interfaces;
        }

        private Map<String, Member> members() {
            return members;
        }

        private Map<String, List<Reference>> references() {
            return references;
        }

        @Override
        public void visit(int version, int classAccess, String className, String signature, String parent,
                String[] implemented) {
            name = className;
            this.classAccess = classAccess;
            superName = parent;
            if (implemented != null) {
                interfaces.addAll(List.of(implemented));
            }
        }

        /**
         * {@code @Implements(@Interface(iface = …))} 点名的接口与类头的 {@code implements} 是同一件事
         * （上游 {@code MixinInfo.readImplementations} 把它们一起加进 {@code interfaces}）：目标类要实现的
         * 接口里包含它们，实现方法也跟着进宿主。不读它，纯软实现（类头没写 implements）的混入类会
         * 只挂接口不搬方法，运行期 {@code AbstractMethodError}。
         */
        @Override
        public org.objectweb.asm.AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            if (!IMPLEMENTS.equals(descriptor)) {
                return null;
            }
            return new org.objectweb.asm.AnnotationVisitor(Opcodes.ASM9) {
                @Override
                public org.objectweb.asm.AnnotationVisitor visitArray(String arrayName) {
                    if (!"value".equals(arrayName)) {
                        return null;
                    }
                    return new org.objectweb.asm.AnnotationVisitor(Opcodes.ASM9) {
                        @Override
                        public org.objectweb.asm.AnnotationVisitor visitAnnotation(String element, String annotationDescriptor) {
                            return new org.objectweb.asm.AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                public void visit(String elementName, Object value) {
                                    if ("iface".equals(elementName) && value instanceof org.objectweb.asm.Type type) {
                                        interfaces.add(type.getInternalName());
                                    }
                                }
                            };
                        }
                    };
                }
            };
        }

        @Override
        public FieldVisitor visitField(
                int access, String fieldName, String descriptor, String signature, Object value) {
            Set<String> annotations = new LinkedHashSet<>();
            return new FieldVisitor(Opcodes.ASM9) {
                @Override
                public org.objectweb.asm.AnnotationVisitor visitAnnotation(String annotationDescriptor,
                        boolean visible) {
                    annotations.add(annotationDescriptor);
                    return null;
                }

                @Override
                public void visitEnd() {
                    members.put(fieldName + descriptor, Member.field(access, fieldName, descriptor, signature,
                            annotations.contains(SHADOW), annotations.contains(UNIQUE),
                            annotations.contains(MUTABLE)));
                }
            };
        }

        @Override
        public MethodVisitor visitMethod(
                int access, String methodName, String descriptor, String signature, String[] exceptions) {
            String key = methodName + descriptor;
            List<Reference> found = new ArrayList<>();
            references.put(key, found);
            Set<String> annotations = new LinkedHashSet<>();
            Set<Integer> coerced = new LinkedHashSet<>();
            return new MethodVisitor(Opcodes.ASM9) {
                @Override
                public org.objectweb.asm.AnnotationVisitor visitAnnotation(String annotationDescriptor,
                        boolean visible) {
                    annotations.add(annotationDescriptor);
                    return null;
                }

                @Override
                public org.objectweb.asm.AnnotationVisitor visitParameterAnnotation(
                        int parameter, String annotationDescriptor, boolean visible) {
                    if (COERCE.equals(annotationDescriptor)) {
                        coerced.add(parameter);
                    }
                    return null;
                }

                @Override
                public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDescriptor) {
                    if (owner.equals(name)) {
                        found.add(Reference.field(fieldName + fieldDescriptor,
                                opcode == Opcodes.PUTSTATIC || opcode == Opcodes.PUTFIELD));
                    }
                }

                @Override
                public void visitMethodInsn(int opcode, String owner, String invoked, String invokedDescriptor,
                        boolean isInterface) {
                    if (owner.equals(name)) {
                        found.add(Reference.method(invoked + invokedDescriptor));
                    }
                }

                @Override
                public void visitInvokeDynamicInsn(
                        String dynName, String descriptor, org.objectweb.asm.Handle bsm, Object... bsmArgs) {
                    for (Object argument : bsmArgs) {
                        if (argument instanceof org.objectweb.asm.Handle handle && handle.getOwner().equals(name)) {
                            found.add(Reference.method(handle.getName() + handle.getDesc()));
                        }
                    }
                }

                @Override
                public void visitTypeInsn(int opcode, String type) {
                    if (type.equals(name)) {
                        found.add(Reference.selfType("type instruction opcode " + opcode, false));
                    }
                }

                @Override
                public void visitLdcInsn(Object value) {
                    if (value instanceof Type constant && name.equals(constant.getInternalName())) {
                        // 类字面量是**静态用法**：那个类在运行期由模组加载器提供，宿主加载器的模组兜底答得上它。
                        // 只有 public 的混入类才放行（包私有的类从宿主类里根本访问不到，放行等于把失败推后）。
                        found.add(Reference.selfType("class constant",
                                (classAccess & Opcodes.ACC_PUBLIC) != 0));
                    }
                }

                @Override
                public void visitEnd() {
                    members.put(key, Member.method(access, methodName, descriptor, signature,
                            annotations.contains(SHADOW), annotations.contains(UNIQUE), coerced,
                            annotations.contains(COERCE)));
                }
            };
        }

        private static MemberScan of(byte[] bytes) {
            MemberScan scan = new MemberScan();
            new ClassReader(bytes).accept(scan, 0);
            return scan;
        }
    }

    /** 这个类的字节里带不带 ACC_INTERFACE。接口的 super_class 一律是 {@code java/lang/Object}、字段数为 0，只看那两项会把接口读成残废类。 */
    private static boolean isInterface(byte[] bytes) {
        boolean[] flag = {false};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String parent,
                    String[] implemented) {
                flag[0] = (access & Opcodes.ACC_INTERFACE) != 0;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return flag[0];
    }

    private static MemberScan scan(byte[] bytes) {
        return MemberScan.of(bytes).withBytes(bytes);
    }

    /** 一条成员声明。{@code coerced} 是标了 {@code @Coerce} 的形参下标，只有方法用得上。 */
    private record Member(Kind kind, int access, String name, String descriptor, String signature,
            boolean shadow, boolean unique, boolean mutable, Set<Integer> coerced, boolean returnCoerced) {

        private enum Kind { METHOD, FIELD }

        private static Member method(int access, String name, String descriptor, String signature,
                boolean shadow, boolean unique, Set<Integer> coerced, boolean returnCoerced) {
            return new Member(Kind.METHOD, access, name, descriptor, signature, shadow, unique, false, coerced,
                    returnCoerced);
        }

        private static Member field(int access, String name, String descriptor, String signature,
                boolean shadow, boolean unique, boolean mutable) {
            return new Member(Kind.FIELD, access, name, descriptor, signature, shadow, unique, mutable, Set.of(),
                    false);
        }
    }

    /** 成员体里指向本族类的一处引用。 */
    /**
     * 一条成员引用。
     *
     * @param writes 仅对字段有意义：这条引用是不是 {@code PUTFIELD}/{@code PUTSTATIC}。
     *               写 {@code static final} 只许在声明类自己的 {@code <clinit>} 里发生（JVMS §6.5），
     *               所以「处理器要写宿主的 final 静态字段」必须在合入前就判出来，而不是等 JVM 抛
     *               {@code IllegalAccessError}。
     */
    private record Reference(Kind kind, String member, String detail, boolean writes, boolean staticUsage) {

        private enum Kind { METHOD, FIELD, SELF_TYPE }

        private static Reference method(String member) {
            return new Reference(Kind.METHOD, member, "", false, false);
        }

        private static Reference field(String member, boolean writes) {
            return new Reference(Kind.FIELD, member, "", writes, false);
        }

        private Reference asWrite() {
            return new Reference(kind, member, detail, true, staticUsage);
        }

        /**
         * 一条「把混入类自己当类型用」的引用。
         *
         * @param staticUsage 只有 {@code ldc ThisMixin}（类字面量）这一种静态用法为 {@code true}：它不碰
         *                    {@code this}、也不要求宿主实例是这个类型，运行期只是把那个类对象取出来；类型指令
         *                    （{@code NEW}/{@code CHECKCAST}/{@code INSTANCEOF}/{@code ANEWARRAY}）一律为
         *                    {@code false}——合入之后 {@code this} 是宿主实例，不是混入类的实例。
         */
        private static Reference selfType(String detail, boolean staticUsage) {
            return new Reference(Kind.SELF_TYPE, "", detail, false, staticUsage);
        }
    }

    /** 宿主类是不是接口：决定指向宿主自己成员的引用要写成 InterfaceMethodref 还是 Methodref。 */
    private static boolean hostIsInterface(byte[] hostBytes) {
        int[] access = {0};
        new ClassReader(hostBytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int flags, String name, String signature, String superName,
                    String[] interfaces) {
                access[0] = flags;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return (access[0] & Opcodes.ACC_INTERFACE) != 0;
    }

    /** 把 Mixin 族的成员引用改写成宿主类的成员引用。 */
    private record Remap(String hostInternal, boolean hostIsInterface, Map<String, String> methodNames,
            Map<String, String> fieldNames, Map<String, String[]> shadowFieldTargets, Set<String> shadows,
            Set<String> owners, Map<String, String> conformed) {

        /**
         * {@code @Shadow} 字段键的宿主侧写法：{@code 名字 + 描述符} 两段分开（合入后指令的 name 与 desc 各用一段）。
         * 没有投影结果（或投影翻回原键）时给 {@code null}，调用方按原样写——与「字节本来就在宿主命名空间」的
         * 制品行为完全一致。
         */
        private String[] shadowField(String key) {
            return shadowFieldTargets.get(key);
        }

        /**
         * 类型名总入口：先看「外来包私有类型的副本」，再把本族自己的类型换成宿主。
         *
         * <p>副本这一维是 {@link InnerClassConforming} 给的：合入字节里指向模组加载器包私有类型的引用，
         * 全部改到宿主包里的那一份副本上，否则运行期就是跨加载器
         * {@code IllegalAccessError: failed to access class …}（真机 {@code e1d30ef27}）。
         */
        private String owner(String owner) {
            return owner == null
                    ? null
                    : conformed.getOrDefault(owner, owners.contains(owner) ? hostInternal : owner);
        }

        private String methodName(String key, String fallback) {
            return methodNames.getOrDefault(key, fallback);
        }

        private String fieldName(String key, String fallback) {
            return fieldNames.getOrDefault(key, fallback);
        }

        private String signature(String value) {
            return value == null ? null : descriptor(value);
        }

        private String descriptor(String descriptor) {
            String rewritten = descriptor;
            for (String owner : owners) {
                rewritten = rewritten.replace("L" + owner + ";", "L" + hostInternal + ";");
            }
            for (Map.Entry<String, String> entry : conformed.entrySet()) {
                rewritten = rewritten.replace("L" + entry.getKey() + ";", "L" + entry.getValue() + ";");
            }
            return rewritten;
        }

        /**
         * 引导方法句柄：owner 是本族的换成宿主，被指向的成员名字按合并后的名字走。
         *
         * <p>lambda 的实现方法在本族里是 {@code private static} 合成方法，合入宿主时可能被改名（撞名加前缀），
         * 所以句柄里的名字必须查同一张 {@code methodNames}，否则运行期会去找一个宿主上不存在的成员。
         */
        private org.objectweb.asm.Handle handle(org.objectweb.asm.Handle handle) {
            String key = handle.getName() + handle.getDesc();
            boolean own = owners.contains(handle.getOwner());
            return new org.objectweb.asm.Handle(handle.getTag(),
                    owner(handle.getOwner()),
                    own && methodNames.containsKey(key) ? methodNames.get(key) : handle.getName(),
                    descriptor(handle.getDesc()),
                    handle.isInterface());
        }

        /** 引导实参里的类型也要跟着改：捕获位类型、{@code instantiatedMethodType} 都可能写着 Mixin 自己。 */
        private Object bootstrapArgument(Object argument) {
            if (argument instanceof org.objectweb.asm.Handle handle) {
                return handle(handle);
            }
            if (argument instanceof Type type) {
                String text = descriptor(type.getDescriptor());
                return type.getSort() == Type.METHOD ? Type.getMethodType(text) : Type.getType(text);
            }
            return argument;
        }

        /**
         * 栈帧里的类型条目：数组形态（{@code [Lfoo;}）也要改，否则帧与描述符会指向两个不同的类型。
         */
        private Object frameEntry(Object entry) {
            if (!(entry instanceof String name)) {
                return entry;
            }
            String mapped = conformed.get(name);
            if (mapped != null) {
                return mapped;
            }
            if (owners.contains(name)) {
                return hostInternal;
            }
            String rewritten = name;
            for (Map.Entry<String, String> conformedEntry : conformed.entrySet()) {
                rewritten = rewritten.replace("L" + conformedEntry.getKey() + ";",
                        "L" + conformedEntry.getValue() + ";");
            }
            return rewritten;
        }
    }

    /** 只搬指定的字段与方法，其余（类头、源码、内部类、属性）一律不搬。 */
    private static final class Copier extends ClassVisitor {

        private final Remap remap;
        private final Set<String> methods;
        private final Set<String> fields;

        private Copier(ClassVisitor out, Remap remap, Set<String> methods, Set<String> fields) {
            super(Opcodes.ASM9, out);
            this.remap = remap;
            this.methods = methods;
            this.fields = fields;
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName,
                String[] interfaces) {}

        @Override
        public void visitSource(String source, String debug) {}

        @Override
        public void visitOuterClass(String owner, String name, String descriptor) {}

        @Override
        public void visitInnerClass(String name, String outerName, String innerName, int access) {}

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            if (!fields.contains(name + descriptor)) {
                return null;
            }
            return new DroppingFieldVisitor(cv.visitField(access, remap.fieldName(name + descriptor, name),
                    remap.descriptor(descriptor), remap.signature(signature), value));
        }

        @Override
        public MethodVisitor visitMethod(
                int access, String name, String descriptor, String signature, String[] exceptions) {
            if (!methods.contains(name + descriptor)) {
                return null;
            }
            MethodVisitor plain = cv.visitMethod(access, remap.methodName(name + descriptor, name),
                    remap.descriptor(descriptor), remap.signature(signature), exceptions);
            return new RemappingMethodVisitor(plain, remap);
        }
    }

    /** 丢掉 Mixin 自带注解：合入的是成员本身，{@code @Inject} 之类不该跟着搬进宿主。 */
    private static final class DroppingFieldVisitor extends FieldVisitor {

        private DroppingFieldVisitor(FieldVisitor delegate) {
            super(Opcodes.ASM9, delegate);
        }

        @Override
        public org.objectweb.asm.AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            if (descriptor.startsWith(MIXIN_ANNOTATION_PREFIX)) {
                return null;
            }
            return super.visitAnnotation(descriptor, visible);
        }
    }

    /** 按 {@link Remap} 改 owner / 成员名 / 描述符 / 栈帧类型。 */
    private static final class RemappingMethodVisitor extends MethodVisitor {

        private final Remap remap;

        private RemappingMethodVisitor(MethodVisitor delegate, Remap remap) {
            super(Opcodes.ASM9, delegate);
            this.remap = remap;
        }

        @Override
        public org.objectweb.asm.AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            if (descriptor.startsWith(MIXIN_ANNOTATION_PREFIX)) {
                return null;
            }
            return super.visitAnnotation(descriptor, visible);
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
            String key = name + descriptor;
            boolean own = remap.owners().contains(owner);
            // @Shadow 字段键在制品命名空间里时按投影改写名字与描述符（两段一起换，否则合成一半
            // 仍是「同描述符、名字不同」的假缺口）；没有投影结果保持原样。
            String[] shadowTarget = own ? remap.shadowField(key) : null;
            if (shadowTarget != null) {
                super.visitFieldInsn(opcode, remap.owner(owner), shadowTarget[0], shadowTarget[1]);
                return;
            }
            super.visitFieldInsn(opcode, remap.owner(owner), own ? remap.fieldName(key, name) : name,
                    remap.descriptor(descriptor));
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
            String key = name + descriptor;
            boolean own = remap.owners().contains(owner);
            if (own && remap.methodNames().containsKey(key)) {
                // 宿主是接口时，指向它自己成员的引用必须是 InterfaceMethodref（{@code itf=true}）——即使
                // 指令是 {@code invokespecial}（Java 9 起接口可以有 private 方法，默认/静态方法里用
                // {@code invokespecial} 调它正是正确写法）。写死 {@code false} 的后果与
                // {@code OxidizableMixin} 那次同族：字节里是 Methodref 指向接口成员，JVM 第一次执行就抛
                // {@code IncompatibleClassChangeError}；我们自己的写回校验也会先按
                // WRITTEN_BYTECODE_INVALID 拒掉（判据见 WrittenBytecodeVerification#selfCallFamilyMismatch）。
                super.visitMethodInsn(opcode, remap.hostInternal(), remap.methodName(key, name),
                        remap.descriptor(descriptor), remap.hostIsInterface());
                return;
            }
            if (own && remap.shadows().contains(key)) {
                super.visitMethodInsn(opcode, remap.hostInternal(), name, remap.descriptor(descriptor), isInterface);
                return;
            }
            super.visitMethodInsn(opcode, remap.owner(owner), name, remap.descriptor(descriptor), isInterface);
        }

        /**
         * {@code INVOKEDYNAMIC}：调用点描述符里携带着捕获位类型，引导句柄指向同一族里的合成 lambda，
         * 引导实参里还有 {@code instantiatedMethodType}。这三处任意一处漏改，合入后的方法就会拿宿主 {@code this}
         * 去满足「形参要求 Mixin 自己」的签名——校验器直接判不通过，而记录表上那条还写着 APPLIED。
         */
        @Override
        public void visitInvokeDynamicInsn(
                String name, String descriptor, org.objectweb.asm.Handle bsm, Object... bsmArgs) {
            Object[] rewritten = new Object[bsmArgs.length];
            for (int i = 0; i < bsmArgs.length; i++) {
                rewritten[i] = remap.bootstrapArgument(bsmArgs[i]);
            }
            super.visitInvokeDynamicInsn(name, remap.descriptor(descriptor), remap.handle(bsm), rewritten);
        }

        @Override
        public void visitTypeInsn(int opcode, String type) {
            super.visitTypeInsn(opcode, remap.owner(type));
        }

        @Override
        public void visitLdcInsn(Object value) {
            if (value instanceof Type constant) {
                String mapped = remap.owner(constant.getInternalName());
                if (mapped != null && !mapped.equals(constant.getInternalName())) {
                    super.visitLdcInsn(Type.getObjectType(mapped));
                    return;
                }
            }
            super.visitLdcInsn(value);
        }

        @Override
        public void visitMultiANewArrayInsn(String descriptor, int numDimensions) {
            super.visitMultiANewArrayInsn(remap.descriptor(descriptor), numDimensions);
        }

        @Override
        public void visitTryCatchBlock(Label start, Label end, Label handler, String type) {
            super.visitTryCatchBlock(start, end, handler, remap.owner(type));
        }

        @Override
        public void visitFrame(int type, int numLocal, Object[] local, int numStack, Object[] stack) {
            if (local == null) {
                super.visitFrame(type, numLocal, null, numStack, stack);
                return;
            }
            Object[] mappedLocal = new Object[numLocal];
            for (int index = 0; index < numLocal; index++) {
                mappedLocal[index] = remap.frameEntry(local[index]);
            }
            super.visitFrame(type, numLocal, mappedLocal, numStack, stack);
        }
    }

    /**
     * 「查不到」的两种形态，理由必须分开写。
     *
     * <p>合并成一句的后果是「我们没取到字节」被读成「模组没有声明」，今天已经栽过一次——所以：
     * <ul>
     *   <li>链上有类**本批没有字节**（哪张表里都没有）：把探到哪儿为止列出来；</li>
     *   <li>链上每个类**都有字节**、但没有一处声明这一格：这是真的「不存在」，不列「探到为止」。</li>
     * </ul>
     */
    private static String probed(Tree tree) {
        Set<String> missing = tree.missing();
        if (!missing.isEmpty()) {
            return "（链上这些类本批没有字节，探到为止：" + missing + "）";
        }
        return "（链上每个类都有字节：" + tree.chainNames() + "，但没有一处声明这一格）";
    }

    private static Refused refuseMissingHandler(String key, String root) {
        return new Refused(TransformRejectionCode.MERGE_MEMBER_ABSENT,
                "计划声明的处理器 " + key + " 不在 " + root + " 的成员表里");
    }

    private static Refused refuseHostUnreadable(RuntimeException malformed) {
        return new Refused(TransformRejectionCode.HOST_UNREADABLE,
                "宿主类字节码无法解析: " + Failures.messageOf(malformed));
    }

    private static Refused refuseMixinUnreadable(RuntimeException malformed) {
        return new Refused(TransformRejectionCode.MERGE_MIXIN_UNREADABLE,
                "Mixin 类字节码无法解析: " + Failures.messageOf(malformed));
    }

    private static Refused refuseMergeWriteFailure(RuntimeException malformed) {
        StackTraceElement[] trace = malformed.getStackTrace();
        StringBuilder where = new StringBuilder();
        for (StackTraceElement frame : trace) {
            String text = frame.toString();
            if (text.contains("unimute") || text.contains("objectweb")) {
                where.append(" @ ").append(text);
            }
        }
        return new Refused(TransformRejectionCode.MERGE_MIXIN_UNREADABLE,
                "合入期读写字节码失败: " + malformed + where);
    }
}
