package dev.unimute.inject.extras;

import dev.unimute.inject.AtElements;
import dev.unimute.inject.AtKind;
import dev.unimute.inject.AtShift;
import dev.unimute.inject.ConstantArgs;
import dev.unimute.inject.InjectionPoint;
import dev.unimute.inject.LedgerCodes;
import dev.unimute.inject.TargetNameTranslation;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * 把 MixinExtras 的七族注入注解翻成 {@link ExtrasPlan}，翻不了的部分成为带码的 {@link ExtrasRefusal}。
 *
 * <p>口径与 {@code inject/InjectionPlanParser} 一致，逐条：
 *
 * <ol>
 *   <li><b>注解的缺省值读不到</b>。字节码里只存作者写下的元素，{@code expect() default 1} 这类缺省值
 *       不在类文件里。所以「没写 {@code require}/{@code expect}」在计划里就是空，由计数判决按配置下界处理——
 *       把上游的 {@code default} 当读到的值，会凭空给每个作者加一条他没写过的断言。</li>
 *   <li><b>不认识就拒绝</b>。注解上的元素、{@code at} 的种类、选择器的形状，只要加载器解释不了就落拒绝码，
 *       不猜、不降级。</li>
 *   <li><b>「我们的债」与「模组写错」分开</b>。前者码里带 {@code UNSUPPORTED}／{@code UNIMPLEMENTED} 意味
 *       并写明缺什么，后者是选择器/描述符形态不成立。</li>
 *   <li><b>不抛未捕获异常</b>。字节码读不动、注解值类型不对，都是结果对象的一部分。</li>
 * </ol>
 */
final class ExtrasParser {

    /** 七族共同承载的元素。 */
    private static final Set<String> COMMON_ELEMENTS =
            Set.of("method", "remap", "require", "expect", "allow", "order");

    /** 只有带注入点的六族才有的元素。 */
    private static final Set<String> POINT_ELEMENTS = Set.of("at", "slice");

    /**
     * 只有 {@code @WrapOperation} 声明的元素：{@code @Constant} 判别式。
     *
     * <p>依据是上游注解的字节（{@code wrapoperation/WrapOperation.class} 里 {@code constant()}
     * 返回 {@code [Lorg/spongepowered/asm/mixin/injection/Constant;}，其余六族没有这个方法），
     * 语义是「不写 {@code at}、按常量落点包」——上游 {@code WrapOperationInjectionInfo#determineAtKey}
     * 在这一档把注入点定成 CONSTANT。
     */
    private static final Set<String> CONSTANT_ELEMENT = Set.of("constant");

    /**
     * {@code @At} 上加载器承载的元素。
     *
     * <p>{@code remap} 只承载不解释：本层按字面量比较目标名（重映射表对计划没有意义），与
     * {@code AtReader} 对同一元素的处置一致。把它当「不认识的元素」拒绝会把一条正常声明判死——
     * 语料里 {@code @At(remap = false)} 是常见写法（11 条）。
     */
    private static final Set<String> AT_ELEMENTS = union(AtElements.COMMON, Set.of("by", "opcode"));

    /**
     * 共同词表取 {@link AtElements#COMMON}（与注入点族、实参族同一份），本层再加它解释的两项。
     *
     * <p>为什么不再自抄一份：{@code AtElements} 的类注释写的就是这条教训——两族各抄一份白名单，
     * 加新元素时改一处忘另一处，症状是同一个 {@code @At} 在两条解析路径下判得不一样。extras 此前正是
     * 第三份抄写，少 {@code remap} 与 {@code args} 两项，于是语料里 11 + 9 条正常声明被判「不认识」。
     */
    private static Set<String> union(Set<String> left, Set<String> right) {
        Set<String> both = new java.util.LinkedHashSet<>(left);
        both.addAll(right);
        return java.util.Collections.unmodifiableSet(both);
    }

    /**
     * {@code @At.opcode} 能收窄的注入点种类：只有「同族里按操作码区分」的两类才解释得通。
     *
     * <p>写成一份而不是各判一次：解析期放行的种类必须与落点层真的会筛的种类是同一份，否则会出现
     * 「解析说承载、落点层没筛」——落点被放大到同族全部指令上，而台账照样写 {@code APPLIED}。
     */
    private static final Set<AtKind> OPCODE_KINDS = Set.of(AtKind.INVOKE, AtKind.FIELD);

    private ExtrasParser() {
    }

    /** 一次解析的产物。 */
    record Result(String mixinClass, List<ExtrasPlan> plans, List<ExtrasRefusal> refusals) {

        Result {
            plans = List.copyOf(plans);
            refusals = List.copyOf(refusals);
        }

        static Result of(String mixinClass, List<ExtrasPlan> plans, List<ExtrasRefusal> refusals) {
            return new Result(mixinClass, plans, refusals);
        }
    }

    /**
     * 解析一个 Mixin 类的字节码。
     *
     * @param classBytes  类文件字节
     * @param translation 目标类名翻译器（Fabric 制品的 yarn/mojmap 名要先翻成宿主内部名）
     */
    static Result parse(byte[] classBytes, TargetNameTranslation translation) {
        ExtrasScanner.Scan scan;
        try {
            scan = ExtrasScanner.scan(classBytes);
        } catch (RuntimeException malformed) {
            return Result.of("", List.of(), List.of(refuseUnreadableClass(malformed)));
        }
        List<ExtrasRefusal> refusals = new ArrayList<>();
        if (!scan.declaresMixin()) {
            refusals.add(new ExtrasRefusal(LedgerCodes.MIXIN_ANNOTATION_MISSING, scan.className(), "", "<class>",
                    "类上没有 @Mixin 注解，注入目标类无从确定"));
            return Result.of(scan.className(), List.of(), refusals);
        }
        List<String> targets = resolveTargets(scan, translation, refusals);
        List<ExtrasPlan> plans = new ArrayList<>();
        for (ExtrasScanner.Handler handler : scan.handlers()) {
            for (ExtrasScanner.Annotated annotation : handler.annotations()) {
                Optional<ExtrasKind> kind = ExtrasKind.byDescriptor(annotation.descriptor());
                if (kind.isPresent()) {
                    plans.addAll(parseDeclaration(scan.className(), handler, annotation, kind.get(), targets,
                            refusals));
                }
            }
        }
        return Result.of(scan.className(), plans, refusals);
    }

    private static List<String> resolveTargets(ExtrasScanner.Scan scan, TargetNameTranslation translation,
            List<ExtrasRefusal> refusals) {
        Set<String> resolved = new LinkedHashSet<>();
        for (String requested : scan.targetClasses()) {
            String internal = requested.replace('.', '/');
            TargetNameTranslation.Outcome outcome = translation.translate(internal);
            if (outcome instanceof TargetNameTranslation.Outcome.Translated translated) {
                resolved.add(translated.internalName());
            } else if (outcome instanceof TargetNameTranslation.Outcome.ModOwnClass own) {
                resolved.add(own.internalName());
            } else if (outcome instanceof TargetNameTranslation.Outcome.NotInVersion missing) {
                refusals.add(new ExtrasRefusal(LedgerCodes.TARGET_CLASS_NOT_IN_VERSION, scan.className(),
                        requested, requested, "目标类在本版本里不存在：" + missing.evidence()));
            } else if (outcome instanceof TargetNameTranslation.Outcome.NotIndexed uncovered) {
                refusals.add(new ExtrasRefusal(LedgerCodes.TARGET_CLASS_NOT_INDEXED, scan.className(), requested,
                        requested, "目标类的命名空间加载器索引没覆盖，判不了它在不在：" + uncovered.evidence()));
            } else {
                refusals.add(new ExtrasRefusal(LedgerCodes.TARGET_CLASS_ABSENT, scan.className(), requested,
                        requested, "目标类名翻译给了一个加载器不认识的结局 " + outcome + "，按「不确定就拒绝」处理"));
            }
        }
        if (scan.targetClasses().isEmpty()) {
            refusals.add(new ExtrasRefusal(LedgerCodes.MIXIN_TARGETS_MISSING, scan.className(), "", "<class>",
                    "@Mixin 既没写 value 也没写 targets，不知道要改哪个类"));
        }
        return List.copyOf(resolved);
    }

    private static List<ExtrasPlan> parseDeclaration(String mixinClass, ExtrasScanner.Handler handler,
            ExtrasScanner.Annotated annotation, ExtrasKind kind, List<String> targets,
            List<ExtrasRefusal> refusals) {
        Map<String, Object> elements = annotation.elements();
        String subject = handler.name() + handler.descriptor();
        List<ExtrasRefusal> local = new ArrayList<>();

        Set<String> known = new LinkedHashSet<>(COMMON_ELEMENTS);
        if (kind != ExtrasKind.WRAP_METHOD) {
            known.addAll(POINT_ELEMENTS);
        }
        if (kind == ExtrasKind.WRAP_OPERATION) {
            known.addAll(CONSTANT_ELEMENT);
        }
        for (String element : elements.keySet()) {
            if (!known.contains(element)) {
                local.add(new ExtrasRefusal(LedgerCodes.ELEMENT_UNSUPPORTED, mixinClass, "", subject,
                        "注解上的 " + element + " 元素加载器没有解释，按「不确定就拒绝」处理"));
            }
        }

        List<String> selectors = stringsOf(elements.get("method"));
        if (selectors.isEmpty()) {
            local.add(new ExtrasRefusal(LedgerCodes.SELECTOR_MISSING, mixinClass, "", subject,
                    kind.annotationName() + " 没有给出 method 选择器"));
        }
        if (!local.isEmpty()) {
            absorb(refusals, local, kind);
            return List.of();
        }

        OptionalInt require = integerOf(elements.get("require"));
        OptionalInt expect = integerOf(elements.get("expect"));
        OptionalInt allow = integerOf(elements.get("allow"));

        List<Map<String, Object>> ats = annotationsOf(elements.get("at"));
        List<Map<String, Object>> constantElements = annotationsOf(elements.get("constant"));
        List<InjectionPoint> points = new ArrayList<>();
        if (kind == ExtrasKind.WRAP_METHOD) {
            points.add(null);
        } else if (!constantElements.isEmpty()) {
            // @WrapOperation(constant = @Constant(...))：注入点由常量判别式定，at 必须缺席。
            // 两个都写在上游是硬失败——@WrapOperation 的注入信息构造里原话是
            // 「must specify exactly one of `at` and `constant`」并抛 IllegalStateException
            // （证据：libs/mixinextras-common-0.4.1.jar 的 WrapOperationInjectionInfo 常量池里这条串
            // 与 java/lang/IllegalStateException 相邻）。加载器同样拒绝，不替作者挑一个。
            if (!ats.isEmpty()) {
                local.add(new ExtrasRefusal(LedgerCodes.ELEMENT_UNSUPPORTED, mixinClass, "", subject,
                        kind.annotationName() + " 同时写了 at 与 constant：上游对这一档是硬失败"
                                + "（must specify exactly one of `at` and `constant`）；加载器不替作者挑一个"));
            } else if (!listOf(elements.get("slice")).isEmpty()) {
                local.add(new ExtrasRefusal(LedgerCodes.SLICE_ARRAY_UNSUPPORTED, mixinClass, "", subject,
                        kind.annotationName() + " 带了 @Slice：加载器还没有把 slice 区间带进 MixinExtras 的落点搜索，"
                                + "按「不确定就拒绝」处理——按整个方法搜会把落点放大"));
            } else {
                // 上游 constant() 是数组，parseInjectionPoints 为每一份 @Constant 各建一个注入点。
                // 只取第一份会把后面几份静默丢掉——那正是「静默少做」，玩家少功能而台账一条都不留。
                for (Map<String, Object> constantElement : constantElements) {
                    parseConstantElement(mixinClass, subject, kind, constantElement, local)
                            .ifPresent(points::add);
                }
            }
        } else {
            if (ats.isEmpty()) {
                local.add(new ExtrasRefusal(LedgerCodes.AT_MISSING, mixinClass, "", subject,
                        kind.annotationName() + " 没有给出 at 注入点"));
            }
            if (!listOf(elements.get("slice")).isEmpty()) {
                local.add(new ExtrasRefusal(LedgerCodes.SLICE_ARRAY_UNSUPPORTED, mixinClass, "", subject,
                        kind.annotationName() + " 带了 @Slice：加载器还没有把 slice 区间带进 MixinExtras 的落点搜索，"
                                + "按「不确定就拒绝」处理——按整个方法搜会把落点放大"));
            }
            for (Map<String, Object> at : ats) {
                parseAt(mixinClass, subject, kind, at, local).ifPresent(points::add);
            }
        }
        if (!local.isEmpty()) {
            absorb(refusals, local, kind);
            return List.of();
        }

        List<ExtrasPlan> plans = new ArrayList<>();
        for (String selector : selectors) {
            Optional<ExtrasPlan.Selector> parsed = ExtrasPlan.Selector.parse(selector);
            if (parsed.isEmpty()) {
                local.add(new ExtrasRefusal(LedgerCodes.SELECTOR_WITHOUT_DESCRIPTOR, mixinClass, "", subject,
                        "选择器 " + selector + " 没有带方法描述符：同名重载会挑错，只接受 name(descriptor) 形态"));
                continue;
            }
            ExtrasPlan.Selector shape = parsed.get();
            for (String target : targets) {
                for (InjectionPoint point : points) {
                    plans.add(new ExtrasPlan(mixinClass, kind, subject, target, shape.name(), shape.descriptor(),
                            selector, Optional.ofNullable(point), require, expect, allow));
                }
            }
        }
        absorb(refusals, local, kind);
        return plans;
    }

    /**
     * {@code @Constant} 判别式 → 一个 {@code CONSTANT} 注入点。
     *
     * <p>只搬音 {@code @Constant} 的元素：判别式本体走 {@link ConstantArgs#parse(java.util.Map)}
     * （与 {@code @At.args} 同一套读取），{@code ordinal} 落在注入点上（「同一次匹配里的第几个」），
     * {@code log} 承载但不解释（它只影响上游的日志输出）。
     *
     * <p>「同一套读取」指的是 {@code @At.args} 与 {@code @Constant} 这两条本层入口；{@code @ModifyConstant}
     * 那一族另有一份实现（{@code inject/constant/ConstantTransform#constantValue}），两者尚未合并——
     * 记在这里是为了别让人按「全仓只有一份」去读它。
     *
     * <p>一个判别式都没写时拒绝，而不是「按处理器返回类型匹配」：那是上游的另一条判据
     * （{@code ConstantMatch.Kind.BY_TYPE}），本层没承载；把「没写」当成「随便哪个常量」会让这条注入
     * 落在没人指定的位置上，而台账写 APPLIED。
     */
    private static Optional<InjectionPoint> parseConstantElement(String mixinClass, String subject,
            ExtrasKind kind, Map<String, Object> constant, List<ExtrasRefusal> refusals) {
        java.util.Map<String, String> pairs = new java.util.TreeMap<>();
        OptionalInt ordinal = OptionalInt.empty();
        for (java.util.Map.Entry<String, Object> element : constant.entrySet()) {
            String name = element.getKey();
            if ("ordinal".equals(name)) {
                if (element.getValue() instanceof Integer number && number >= 0) {
                    ordinal = OptionalInt.of(number);
                }
                continue;
            }
            if (!ConstantArgs.ELEMENTS.contains(name)) {
                refusals.add(new ExtrasRefusal(LedgerCodes.ELEMENT_UNSUPPORTED, mixinClass, "", subject,
                        "@Constant 上的 " + name + " 元素加载器没有解释：@Constant 只读 "
                                + new java.util.TreeSet<>(ConstantArgs.ELEMENTS)));
                return Optional.empty();
            }
            pairs.put(name, String.valueOf(element.getValue()));
        }
        ConstantArgs.Parse parsed = ConstantArgs.parse(pairs);
        if (parsed.failed()) {
            refusals.add(new ExtrasRefusal(codeOf(parsed.reason().orElseThrow()), mixinClass, "", subject,
                    kind.annotationName() + " 的 @Constant(" + pairs + ") 无法成为判别式：" + parsed.detail()));
            return Optional.empty();
        }
        return Optional.of(new InjectionPoint(AtKind.CONSTANT, Optional.empty(), ordinal,
                Optional.empty(), OptionalInt.empty(), OptionalInt.empty(), parsed.args()));
    }

    private static Optional<InjectionPoint> parseAt(String mixinClass, String subject, ExtrasKind kind,
            Map<String, Object> at, List<ExtrasRefusal> refusals) {
        for (String element : at.keySet()) {
            if (!AT_ELEMENTS.contains(element)) {
                refusals.add(new ExtrasRefusal(LedgerCodes.AT_ELEMENT_UNSUPPORTED, mixinClass, "", subject,
                        "@At 上的 " + element + " 元素加载器没有解释，按「不确定就拒绝」处理"));
                return Optional.empty();
            }
        }
        Object raw = at.get("value");
        if (!(raw instanceof String literal)) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_KIND_UNKNOWN, mixinClass, "", subject,
                    "@At 没有给出 value（注入点种类），加载器不按任何版本推断缺省值"));
            return Optional.empty();
        }
        Optional<AtKind> kindOfPoint = AtKind.byName(literal);
        if (kindOfPoint.isEmpty()) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_KIND_UNKNOWN, mixinClass, "", subject,
                    "@At(\"" + literal + "\") 不在加载器的注入点词表里：它可能是拼写错误，也可能是模组插件注册的注入点"));
            return Optional.empty();
        }
        AtKind atKind = kindOfPoint.get();
        if (!accepts(kind, atKind)) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_KIND_UNSUPPORTED, mixinClass, "", subject,
                    kind.annotationName() + " 的注入点 " + atKind + " 加载器没有承载：这一族承载的注入点是 "
                            + acceptsText(kind)));
            return Optional.empty();
        }
        Optional<String> shapeProblem = shapeProblem(atKind, at.get("target"));
        if (shapeProblem.isPresent()) {
            refusals.add(new ExtrasRefusal(
                    AtKind.TARGET_BEARING.contains(atKind) ? LedgerCodes.AT_TARGET_MISSING
                            : LedgerCodes.AT_TARGET_UNEXPECTED,
                    mixinClass, "", subject, shapeProblem.get()));
            return Optional.empty();
        }
        String target = at.get("target") instanceof String text ? text : "";
        if (AtKind.TARGET_BEARING.contains(atKind) && ExtrasTargetRef.parse(target).isEmpty()) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_TARGET_MALFORMED, mixinClass, "", subject,
                    "@At.target 字面量 " + target + " 不是加载器认识的形态：只接受 Lowner;name(desc) 这类带"
                            + "命名空间与描述符的写法"));
            return Optional.empty();
        }
        OptionalInt ordinal = integerOf(at.get("ordinal"));
        if (!ordinal.isEmpty() && ordinal.getAsInt() < -1) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_KIND_UNSUPPORTED, mixinClass, "", subject,
                    "@At.ordinal = " + ordinal.getAsInt() + " 不成立：上游只把 -1 当作「全部匹配」"));
            return Optional.empty();
        }
        Optional<AtShift> shift = Optional.empty();
        if (at.get("shift") instanceof String shiftName) {
            shift = AtShift.byName(shiftName);
            if (shift.isEmpty()) {
                refusals.add(new ExtrasRefusal(LedgerCodes.AT_ELEMENT_UNSUPPORTED, mixinClass, "", subject,
                        "@At.shift = " + shiftName + " 不在加载器的取值里"));
                return Optional.empty();
            }
        }
        OptionalInt by = integerOf(at.get("by"));
        if (shift.isEmpty() && !by.isEmpty()) {
            refusals.add(refuseAtElement(mixinClass, subject,
                    "@At 写了 by=" + by.getAsInt() + " 却没写 shift：步长没有宿主，加载器不猜它属于哪种位移"));
            return Optional.empty();
        }
        OptionalInt opcode = integerOf(at.get("opcode"));
        if (!opcode.isEmpty() && (!OPCODE_KINDS.contains(atKind) || opcode.getAsInt() <= 0
                || opcode.getAsInt() > 255)) {
            refusals.add(refuseAtElement(mixinClass, subject,
                    "@At.opcode = " + opcode.getAsInt() + " 不能用在 " + atKind + " 上：它只在 "
                            + "INVOKE / FIELD 上按操作码收窄，取值须是 1..255；"
                            + "忽略它会把落点放大到同族全部指令上"));
            return Optional.empty();
        }
        List<String> rawArgs = stringsOf(at.get("args"));
        if (!rawArgs.isEmpty() && atKind != AtKind.CONSTANT) {
            refusals.add(refuseAtElement(mixinClass, subject,
                    "@At 写了 args=" + rawArgs + "，而只有 CONSTANT 注入点解释它（常量判别式）："
                            + atKind + " 上没有它要筛的东西，忽略等于悄悄丢掉作者的筛选条件"));
            return Optional.empty();
        }
        Optional<ConstantArgs> constant = Optional.empty();
        if (atKind == AtKind.CONSTANT) {
            if (rawArgs.isEmpty()) {
                refusals.add(new ExtrasRefusal(LedgerCodes.AT_CONSTANT_DISCRIMINATOR_MISSING, mixinClass, "",
                        subject, "@At(\"CONSTANT\") 没有 args 判别式：它必须指明落在哪一种常量上"
                                + "（上游 BeforeConstant 在这一档直接抛 No constant discriminator could be parsed）"));
                return Optional.empty();
            }
            ConstantArgs.Parse parsed = ConstantArgs.parse(rawArgs);
            if (parsed.failed()) {
                refusals.add(new ExtrasRefusal(codeOf(parsed.reason().orElseThrow()), mixinClass, "", subject,
                        "@At(\"CONSTANT\") 的 args=" + rawArgs + " 无法成为判别式：" + parsed.detail()));
                return Optional.empty();
            }
            constant = parsed.args();
        }
        return Optional.of(new InjectionPoint(atKind,
                AtKind.TARGET_BEARING.contains(atKind) ? Optional.of(target) : Optional.empty(),
                ordinal.isEmpty() || ordinal.getAsInt() == -1 ? OptionalInt.empty() : ordinal,
                shift, by, opcode, constant));
    }

    /** 类字节码读不动：一条类级事实，不带注解名。 */
    private static ExtrasRefusal refuseUnreadableClass(RuntimeException malformed) {
        return new ExtrasRefusal(LedgerCodes.UNREADABLE_CLASS, "", "", "<class>",
                "类字节码读不动，这个类里的注入声明全部放弃：" + malformed.getClass().getSimpleName());
    }

    /** {@code @At} 上的元素形态不成立。 */
    private static ExtrasRefusal refuseAtElement(String mixinClass, String subject, String reason) {
        return new ExtrasRefusal(LedgerCodes.AT_ELEMENT_UNSUPPORTED, mixinClass, "", subject, reason);
    }

    private static Optional<String> shapeProblem(AtKind atKind, Object target) {
        if (AtKind.TARGET_BEARING.contains(atKind)) {
            if (!(target instanceof String text) || text.isBlank()) {
                return Optional.of("注入点 " + atKind + " 必须给出 target，而这条声明里没有");
            }
            return Optional.empty();
        }
        if (target instanceof String text && !text.isBlank()) {
            return Optional.of("注入点 " + atKind + " 不接受 target，而这条声明写了 " + text);
        }
        return Optional.empty();
    }

    private static boolean accepts(ExtrasKind kind, AtKind at) {
        return switch (kind) {
            case WRAP_OPERATION -> at == AtKind.INVOKE || at == AtKind.FIELD || at == AtKind.NEW
                    || at == AtKind.CONSTANT;
            case MODIFY_EXPRESSION_VALUE -> at == AtKind.INVOKE || at == AtKind.FIELD || at == AtKind.NEW
                    || at == AtKind.CONSTANT;
            case MODIFY_RETURN_VALUE -> at == AtKind.RETURN || at == AtKind.TAIL;
            case WRAP_WITH_CONDITION, WRAP_WITH_CONDITION_V2 -> at == AtKind.INVOKE || at == AtKind.FIELD;
            case MODIFY_RECEIVER, MODIFY_ARGS -> at == AtKind.INVOKE;
            case WRAP_METHOD -> false;
        };
    }

    private static String acceptsText(ExtrasKind kind) {
        return switch (kind) {
            case WRAP_OPERATION -> "INVOKE / FIELD / NEW / CONSTANT";
            case MODIFY_EXPRESSION_VALUE -> "INVOKE / FIELD / NEW / CONSTANT";
            case MODIFY_RETURN_VALUE -> "RETURN / TAIL";
            case WRAP_WITH_CONDITION, WRAP_WITH_CONDITION_V2 -> "INVOKE / FIELD";
            case MODIFY_RECEIVER, MODIFY_ARGS -> "INVOKE";
            case WRAP_METHOD -> "<无注入点：整方法接管>";
        };
    }

    /**
     * 常量判别式读不出来的原因对应哪个拒绝码：四种修复动作不同，不许并成一条。
     *
     * <p>与 {@code AtReader#codeOf} 同一套映射：同一个 args 在两条解析路径下必须给同一枚码，
     * 否则按码聚合的报表会把同一种形态算成两件事。
     */
    private static String codeOf(ConstantArgs.Reason reason) {
        return switch (reason) {
            case DISCRIMINATOR_MISSING -> LedgerCodes.AT_CONSTANT_DISCRIMINATOR_MISSING;
            // 冲突与零比较各用「不加 AT_ 前缀」的那两枚：那是 AtReader 经 ledgerCodeOf 产出的码，
            // 同一个 args 在两条解析路径下必须是同一枚（按码聚合的报表不会把一件事算成两件）。
            case DISCRIMINATOR_CONFLICT -> LedgerCodes.CONSTANT_DISCRIMINATOR_CONFLICT;
            case VALUE_UNREADABLE, ELEMENT_UNKNOWN -> LedgerCodes.AT_ELEMENT_UNSUPPORTED;
            case ZERO_CONDITION_UNSUPPORTED -> LedgerCodes.CONSTANT_ZERO_CONDITION_UNSUPPORTED;
        };
    }

    /** 把局部拒绝折进总表并补上注解名：同一条声明可能在两个注解上各拒一次，记录表要能分开数。 */
    private static void absorb(List<ExtrasRefusal> sink, List<ExtrasRefusal> local, ExtrasKind kind) {
        for (ExtrasRefusal refusal : local) {
            sink.add(refusal.annotated(kind.annotationName()).withKind(kind.name()));
        }
    }

    private static List<String> stringsOf(Object value) {
        List<String> values = new ArrayList<>();
        if (value instanceof String single) {
            values.add(single);
            return List.copyOf(values);
        }
        for (Object element : listOf(value)) {
            if (element instanceof String text && !text.isBlank()) {
                values.add(text);
            }
        }
        return List.copyOf(values);
    }

    private static List<?> listOf(Object value) {
        if (value instanceof List<?> list) {
            return list;
        }
        return List.of();
    }

    /**
     * 一个「注解或注解数组」元素 → 其中的注解表。
     *
     * <p>两种形态都要认，因为上游就是这么声明的（依据：{@code libs/mixinextras-common-0.4.1.jar} 的注解字节
     * 与 45 件语料实测）：
     *
     * <ul>
     *   <li>七族 MixinExtras 注解的 {@code at()} 是 {@code @At[]}（与 {@code @Inject} 同形），写出来是数组；</li>
     *   <li>{@code @ModifyArgs} 是本家注解，{@code at()} 是**单个** {@code @At}——语料里 8 条声明全部是这种形态，
     *       {@code @ModifyArg} 66/66、{@code @Redirect} 323/323、{@code @ModifyVariable} 84/85 也都是单数。</li>
     * </ul>
     *
     * <p>只认数组的后果：整组实参那一族（本层已经承接）在真实制品上一条都读不到 at，全部落
     * {@code AT_MISSING} 被拒——而作者手里的声明是对的。
     */
    private static List<Map<String, Object>> annotationsOf(Object value) {
        if (value instanceof Map<?, ?> single) {
            return List.of(asMap(single));
        }
        List<Map<String, Object>> annotations = new ArrayList<>();
        for (Object element : listOf(value)) {
            if (element instanceof Map<?, ?> map) {
                annotations.add(asMap(map));
            }
        }
        return List.copyOf(annotations);
    }

    private static Map<String, Object> asMap(Map<?, ?> map) {
        Map<String, Object> typed = new java.util.LinkedHashMap<>();
        map.forEach((key, item) -> typed.put(String.valueOf(key), item));
        return java.util.Collections.unmodifiableMap(typed);
    }

    private static OptionalInt integerOf(Object value) {
        if (value instanceof Integer number) {
            return OptionalInt.of(number);
        }
        return OptionalInt.empty();
    }
}
