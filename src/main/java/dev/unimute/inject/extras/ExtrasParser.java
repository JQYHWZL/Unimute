package dev.unimute.inject.extras;

import dev.unimute.inject.AtElements;
import dev.unimute.inject.AtKind;
import dev.unimute.inject.AtShift;
import dev.unimute.inject.ConstantArgs;
import dev.unimute.inject.InjectionPoint;
import dev.unimute.inject.LedgerCodes;
import dev.unimute.inject.TargetMethodInventory;
import dev.unimute.inject.TargetNameTranslation;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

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
    private static final Set<String> AT_ELEMENTS =
            union(AtElements.COMMON, Set.of("by", "opcode", "desc", "slice"));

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
     * @param inventory   宿主成员清单（含继承链），裸名选择器的唯一解析用；按需供给，绝大多数批次用不到
     */
    static Result parse(byte[] classBytes, TargetNameTranslation translation,
            Supplier<TargetMethodInventory> inventory) {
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
                            translation, inventory, refusals));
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
            TargetNameTranslation translation, Supplier<TargetMethodInventory> inventory,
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
        // 自研 slice 契约（与 inject/SliceReader.java、arg/Slice.java 完全同一口径）：
        // 1) slice 写成数组（含空数组）一律 SLICE_ARRAY_UNSUPPORTED 拒绝（自研只承载单条 slice）；
        // 2) 单数 slice = @Slice(from=..., to=...) 解析为自研 Slice 闭区间，from 缺省 HEAD、to 缺省 TAIL，id 只溯源；
        // 3) @At(slice="id") 只有在显式指认本条 slice 的显式 id 时才允许，否则 AT_SLICE_SELECTION_UNSUPPORTED。
        Optional<dev.unimute.inject.arg.Slice> sliceSpec = Optional.empty();
        Object rawSlice = elements.get("slice");
        if (kind != ExtrasKind.WRAP_METHOD) {
            if (rawSlice instanceof List<?>) {
                local.add(new ExtrasRefusal(LedgerCodes.SLICE_ARRAY_UNSUPPORTED, mixinClass, "", subject,
                        "@" + kind.annotationName() + " 的 slice 写成了数组：上游允许声明多条再按 id 选一条，"
                                + "加载器只承载单条 slice（自研契约，与 SliceReader 一致）。把第一条算上会封错区间，"
                                + "请改为单数 slice = @Slice(from = ..., to = ...)"));
            } else if (rawSlice != null) {
                if (rawSlice instanceof Map<?, ?>) {
                    sliceSpec = parseSelfSlice(mixinClass, subject, asMap((Map<?, ?>) rawSlice), local);
                } else {
                    local.add(new ExtrasRefusal(LedgerCodes.SLICE_ELEMENT_UNSUPPORTED, mixinClass, "", subject,
                            "@" + kind.annotationName() + " 的 slice 不是单数 @Slice 注解形态，加载器不猜区间"));
                }
            }
        }
        List<ParsedAt> points = new ArrayList<>();
        if (kind == ExtrasKind.WRAP_METHOD) {
            points.add(new ParsedAt(null, null, Optional.empty()));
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
            }
            for (Map<String, Object> constantElement : constantElements) {
                parseConstantElement(mixinClass, subject, kind, constantElement, local)
                        .ifPresent(point -> points.add(new ParsedAt(point, null, Optional.empty())));
            }
        } else {
            if (ats.isEmpty()) {
                local.add(new ExtrasRefusal(LedgerCodes.AT_MISSING, mixinClass, "", subject,
                        kind.annotationName() + " 没有给出 at 注入点"));
            }
            for (Map<String, Object> at : ats) {
                parseAt(mixinClass, subject, kind, at, local, false).ifPresent(points::add);
            }
        }
        if (local.isEmpty()) {
            // 与 AtReader 第 203–213 行逐字同口径：只有 @At.slice 显式等于本条 slice 显式写的 id 才承载。
            Optional<String> explicitSliceId = Optional.empty();
            if (sliceSpec.isPresent() && rawSlice instanceof Map<?, ?> sm) {
                Object idVal = asMap(sm).get("id");
                if (idVal instanceof String idStr) {
                    explicitSliceId = Optional.of(idStr);
                }
            }
            for (ParsedAt pointItem : points) {
                if (pointItem.sliceName().isPresent()) {
                    String sliceName = pointItem.sliceName().get();
                    if (explicitSliceId.isEmpty() || !explicitSliceId.get().equals(sliceName)) {
                        local.add(new ExtrasRefusal(LedgerCodes.AT_SLICE_SELECTION_UNSUPPORTED, mixinClass, "", subject,
                                "@At 的 slice=\"" + sliceName + "\" 要在多条 @Slice 里按 id 挑一条，而本条声明在当前自研形态下只有 "
                                        + (sliceSpec.isEmpty() ? "没有 slice" : (explicitSliceId.isEmpty() ? "一条未显式写 id 的单 slice" : "id 为 \"" + explicitSliceId.get() + "\" 的单 slice"))
                                        + "：挑不中就只能拒绝（自研单 slice 契约，见 AtReader），不按整方法算"));
                    }
                }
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
                // 裸名（method = "tick"）在目标类的成员表里能唯一推出描述符时就用那个候选；
                // 形态本身不成立（括号不闭合、正则、量词）的仍然按原判据拒，不猜。
                resolveDescriptorless(mixinClass, subject, kind, selector, targets, points, require, expect, allow,
                        sliceSpec, translation, inventory, plans, local);
                continue;
            }
            ExtrasPlan.Selector shape = parsed.get();
            for (String target : targets) {
                for (ParsedAt pointEntry : points) {
                    // descFilter 组件只在 at+desc 组合路径承载筛选器；descPoint 路径把筛选器放在 descPoint.filter() 里，
                    // 两个字段不同时塞同一份条件（避免 atText() 重复打印、避免两个真源不一致）。
                    plans.add(new ExtrasPlan(mixinClass, kind, subject, target, shape.name(), shape.descriptor(),
                            selector, Optional.ofNullable(pointEntry.point()), require, expect, allow,
                            Optional.empty(), sliceSpec, Optional.ofNullable(pointEntry.descPoint())));
                }
            }
        }
        absorb(refusals, local, kind);
        return plans;
    }

    /**
     * 不带描述符的选择器（{@code method = "tick"} / SRG 形态 {@code m_104399_}）的唯一名解析：
     * 在目标类（含父类与接口的继承链）的成员表里按名字找，<b>恰好一个候选才接受</b>——
     * 用那个候选的真实描述符继续走既有判据；0 个或 ≥ 2 个候选维持带码拒绝，歧义不猜。
     *
     * <p>为什么这是「描述符可以从目标类唯一推出」这条真实能力而不是放宽判据：
     * 拒绝裸名的理由只有一个——同名重载会挑错。当成员表里同名成员只有一条时，这个理由不成立，
     * 描述符没有第二个取值；照旧拒绝是把「有歧义」当成「必有歧义」。歧义场景（多个重载、
     * 名字同时命中方法与父类桥方法等）一条都不放：≥ 2 个候选仍然拒绝，与注入点族的
     * {@code SelectorParser} 裸名路径、实参族的 {@code TARGET_MEMBER_AMBIGUOUS} 同一处置。
     *
     * <p>成员判据只有一个来源：{@link TargetMethodInventory}（ExtrasStage 由类表经
     * {@link TargetMethodInventory#ofClassTable} 建，与注入点族同一份 {@code HostMembers} 索引），
     * 这里不另起一套。SRG 形态的名字先过 {@link TargetNameTranslation#translateBareName}
     * 投影到宿主名（与注入点族裸名同一条翻译链），再对投影后的名字做唯一性判定；
     * 翻译口不回答（空集）按原文核对——空集是「这一处我不翻」，不是失败。
     *
     * <p>多个 {@code @Mixin} 目标类各自独立解析：一个目标唯一、另一个歧义时，前者的计划照建、
     * 后者带码拒绝——同一份选择器在不同目标类上的可解性本来就不同，整类连坐会把可落的注入也丢掉。
     */
    private static void resolveDescriptorless(
            String mixinClass, String subject, ExtrasKind kind, String selector, List<String> targets,
            List<ParsedAt> points, OptionalInt require, OptionalInt expect, OptionalInt allow,
            Optional<dev.unimute.inject.arg.Slice> sliceSpec, TargetNameTranslation translation,
            Supplier<TargetMethodInventory> inventory, List<ExtrasPlan> plans, List<ExtrasRefusal> local) {
        if (!(dev.unimute.preflight.selector.SelectorResolver.parse(selector)
                instanceof dev.unimute.preflight.selector.SelectorResolver.Parsed.Descriptorless bare)) {
            local.add(new ExtrasRefusal(LedgerCodes.SELECTOR_WITHOUT_DESCRIPTOR, mixinClass, "", subject,
                    "选择器 " + selector + " 没有带方法描述符：同名重载会挑错，只接受 name(descriptor) 形态"));
            return;
        }
        for (String target : targets) {
            resolveOnTarget(mixinClass, subject, kind, selector, bare.name(), target, points, require, expect,
                    allow, sliceSpec, translation, inventory, plans, local);
        }
    }

    /** 裸名在一个目标类上的解析：投影名字 → 成员表取候选 → 三态（唯一接受 / 缺席 / 歧义）。 */
    private static void resolveOnTarget(
            String mixinClass, String subject, ExtrasKind kind, String selector, String bareName, String target,
            List<ParsedAt> points, OptionalInt require, OptionalInt expect, OptionalInt allow,
            Optional<dev.unimute.inject.arg.Slice> sliceSpec, TargetNameTranslation translation,
            Supplier<TargetMethodInventory> inventory, List<ExtrasPlan> plans, List<ExtrasRefusal> local) {
        TargetMethodInventory members = inventory.get();
        Optional<Set<String>> visible = members.declaredMethods(target);
        if (visible.isEmpty()) {
            local.add(new ExtrasRefusal(LedgerCodes.TARGET_CLASS_ABSENT, mixinClass, target.replace('/', '.'),
                    subject, "宿主清单里没有目标类 " + target + "，无法核对裸名选择器 " + selector));
            return;
        }
        // 构造器与静态初始化器不继承（JVMS §2.9/§8.2）：这两个名字只认目标类自己声明的那一份，
        // 沿继承链展开会把父类的 <init> 算成候选——与注入点族 specialName 的边界同一条。
        boolean initializer = "<init>".equals(bareName) || "<clinit>".equals(bareName);
        Set<String> scope;
        if (initializer) {
            Optional<Set<String>> own = members.ownDeclaredMethods(target);
            if (own.isEmpty()) {
                local.add(new ExtrasRefusal(LedgerCodes.TARGET_CLASS_ABSENT, mixinClass, target.replace('/', '.'),
                        subject, "宿主清单里没有目标类 " + target + " 的自声明表，无法核对构造器选择器 " + selector));
                return;
            }
            scope = own.get();
        } else {
            scope = visible.get();
        }
        Set<String> names = projectedNames(translation, mixinClass, target, bareName);
        // 方法选择器的候选只可能是方法（清单本身只索引方法；字段不进这份索引，也不会被方法选择器命中）。
        // 父类桥方法是真实存在于字节里的方法，按原样进候选集：与真方法并存时就是 ≥ 2 个候选，照歧义拒绝。
        Set<String> candidates = new TreeSet<>();
        for (String member : scope) {
            for (String name : names) {
                if (member.startsWith(name + "(")) {
                    candidates.add(member);
                    break;
                }
            }
        }
        if (candidates.size() == 1) {
            String resolved = candidates.iterator().next();
            int paren = resolved.indexOf('(');
            // 计划里的 selector 保留制品原文（裸名），落点写解析出来的唯一成员：记录表上一眼能看出
            // 「这条是按名字推出的描述符」，而不是以为模组写了带描述符的选择器。
            for (ParsedAt pointEntry : points) {
                plans.add(new ExtrasPlan(mixinClass, kind, subject, target, resolved.substring(0, paren),
                        resolved.substring(paren), selector, Optional.ofNullable(pointEntry.point()), require,
                        expect, allow, Optional.empty(), sliceSpec, Optional.ofNullable(pointEntry.descPoint())));
            }
            return;
        }
        if (candidates.isEmpty()) {
            local.add(new ExtrasRefusal(LedgerCodes.TARGET_METHOD_ABSENT, mixinClass, target.replace('/', '.'),
                    subject, "选择器 " + selector + " 没有带方法描述符，而 " + target + " 的成员表（含父类与接口，"
                            + scope.size() + " 条成员" + (names.size() > 1 ? "，按投影后的名字 " + names + " 查" : "")
                            + "）里没有任何同名方法：这是成员真的不存在，不是加载器没看见"));
            return;
        }
        local.add(new ExtrasRefusal(LedgerCodes.TARGET_MEMBER_AMBIGUOUS, mixinClass, target.replace('/', '.'),
                subject, "选择器 " + selector + " 没有带方法描述符，在 " + target + " 的成员表（含父类与接口）里有 "
                        + candidates.size() + " 个同名候选：" + candidates
                        + "；同名重载会挑错，不替模组挑一个（挑错会把注入静默挪到另一个成员上），需要模组侧补全描述符"));
    }

    /** 裸名的投影：SRG 形态与 mojmap 名过翻译口；空集 = 翻译口不回答，按原文核对（合同如此，不是失败）。 */
    private static Set<String> projectedNames(
            TargetNameTranslation translation, String mixinClass, String target, String bareName) {
        Set<String> projected = translation.translateBareName(mixinClass.replace('.', '/'), target, bareName);
        return projected.isEmpty() ? Set.of(bareName) : projected;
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

    /** 一条解析后的 {@code @At}：普通 {@code point} 与 {@code descPoint} 恰有一个非空（{@code WRAP_METHOD} 时都为 null）。 */
    private record ParsedAt(InjectionPoint point, ExtrasPlan.DescPoint descPoint, java.util.Optional<String> sliceName) {
    }

    private static Optional<ParsedAt> parseAt(String mixinClass, String subject, ExtrasKind kind,
            Map<String, Object> at, List<ExtrasRefusal> refusals, boolean sliceEndpoint) {
        for (String element : at.keySet()) {
            if (!AT_ELEMENTS.contains(element) || (sliceEndpoint && "slice".equals(element))) {
                refusals.add(new ExtrasRefusal(LedgerCodes.AT_ELEMENT_UNSUPPORTED, mixinClass, "", subject,
                        sliceEndpoint && "slice".equals(element)
                                ? "@Slice 的端点里不能再写 slice 引用（端点用于划定窗口边界，不嵌套 slice）"
                                : "@At 上的 " + element + " 元素加载器没有解释，按「不确定就拒绝」处理"));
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
        if (sliceEndpoint) {
            if (!SLICE_ENDPOINT_KINDS.contains(atKind)) {
                refusals.add(new ExtrasRefusal(LedgerCodes.AT_KIND_UNSUPPORTED, mixinClass, "", subject,
                        "@Slice 端点种类 " + atKind + " 加载器没有承载：支持 "
                                + SLICE_ENDPOINT_KINDS.stream().sorted().map(Enum::name).toList()));
                return Optional.empty();
            }
        } else if (!accepts(kind, atKind)) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_KIND_UNSUPPORTED, mixinClass, "", subject,
                    kind.annotationName() + " 的注入点 " + atKind + " 加载器没有承载：这一族承载的注入点是 "
                            + acceptsText(kind)));
            return Optional.empty();
        }
        String target = at.get("target") instanceof String text ? text : "";
        Optional<String> sliceRef = Optional.empty();
        if (at.get("slice") instanceof String sliceText) {
            sliceRef = Optional.of(sliceText);
        } else if (at.get("slice") != null) {
            refusals.add(refuseAtElement(mixinClass, subject, "@At.slice 必须是字符串 id"));
            return Optional.empty();
        }
        ExtrasPlan.DescFilter descFilter = null;
        if (at.get("desc") != null) {
            List<ExtrasRefusal> descRefusals = new ArrayList<>();
            ExtrasPlan.DescFilter parsedDesc =
                    parseDescFilter(mixinClass, subject, atKind, at.get("desc"), descRefusals);
            if (!descRefusals.isEmpty() || parsedDesc == null) {
                refusals.addAll(descRefusals);
                return Optional.empty();
            }
            descFilter = parsedDesc;
            if (sliceEndpoint) {
                refusals.add(refuseAtElement(mixinClass, subject,
                        "@Slice 端点请用 target 定位，端点上的 desc 加载器未承载（不静默忽略）"));
                return Optional.empty();
            }
            if (!target.isBlank()) {
                refusals.add(refuseAtElement(mixinClass, subject,
                        "@At 同时写了非空 target 与 desc：上游 InjectionPointData.getTarget 此处会以 target 优先"
                                + "而忽略 desc；本加载器不静默丢弃筛选条件，请只保留其中一种"));
                return Optional.empty();
            }
            if (atKind != AtKind.INVOKE && atKind != AtKind.FIELD) {
                refusals.add(refuseAtElement(mixinClass, subject,
                        "@At.desc 是目标成员描述符选择器，只作用于 INVOKE / FIELD，不能用在 " + atKind + " 上"));
                return Optional.empty();
            }
        } else {
            Optional<String> shapeProblem = shapeProblem(atKind, at.get("target"));
            if (shapeProblem.isPresent()) {
                refusals.add(new ExtrasRefusal(
                        AtKind.TARGET_BEARING.contains(atKind) ? LedgerCodes.AT_TARGET_MISSING
                                : LedgerCodes.AT_TARGET_UNEXPECTED,
                        mixinClass, "", subject, shapeProblem.get()));
                return Optional.empty();
            }
            if (AtKind.TARGET_BEARING.contains(atKind) && ExtrasTargetRef.parse(target).isEmpty()) {
                refusals.add(new ExtrasRefusal(LedgerCodes.AT_TARGET_MALFORMED, mixinClass, "", subject,
                        "@At.target 字面量 " + target + " 不是加载器认识的形态：只接受 Lowner;name(desc) 这类带"
                                + "命名空间与描述符的写法"));
                return Optional.empty();
            }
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
        OptionalInt effectiveOrdinal = ordinal.isEmpty() || ordinal.getAsInt() == -1
                ? OptionalInt.empty() : ordinal;
        if (descFilter != null) {
            ExtrasPlan.DescPoint descPoint = new ExtrasPlan.DescPoint(atKind, effectiveOrdinal, shift, by,
                    opcode, descFilter);
            return Optional.of(new ParsedAt(null, descPoint, sliceRef));
        }
        InjectionPoint point = new InjectionPoint(atKind,
                AtKind.TARGET_BEARING.contains(atKind) ? Optional.of(target) : Optional.empty(),
                effectiveOrdinal, shift, by, opcode, constant);
        return Optional.of(new ParsedAt(point, null, sliceRef));
    }

    /**
     * 解析注解的 {@code slice} 元素（{@code @Slice} 或 {@code @Slice[]}）成自研 {@code SliceSpec} 列表。
     *
     * <p>自研口径：一切形态问题都落 {@code ExtrasRefusal} 带码进台账，绝不抛未捕获异常中断整批注入。
     * 自研只承载<b>单数</b> {@code slice}（数组在调用方按 {@code SLICE_ARRAY_UNSUPPORTED} 拒绝），
     * 端点缺省 {@code from=HEAD}、{@code to=TAIL}；未知元素 / 未知说明符 / 端点 {@code shift} 一律带码拒绝，
     * 绝不悄悄当全方法。</p>
     */
        private static final Set<String> SLICE_ELEMENTS = Set.of("id", "from", "to");
    private static final Set<String> SLICE_ENDPOINT_AT_ELEMENTS =
            Set.of("value", "target", "ordinal", "shift", "remap", "args");
    private static final Set<AtKind> SLICE_ENDPOINT_KINDS = Set.of(
            AtKind.HEAD, AtKind.RETURN, AtKind.TAIL, AtKind.INVOKE, AtKind.FIELD, AtKind.NEW, AtKind.CONSTANT);

    /**
     * 按自研 {@code SliceReader} 同一口径解析单数 {@code slice = @Slice(...)} 为 {@code dev.unimute.inject.arg.Slice}。
     * 缺省 {@code from=HEAD}、{@code to=TAIL}；白名单只有 id/from/to（未知元素报 SLICE_ELEMENT_UNSUPPORTED）。
     */
    private static Optional<dev.unimute.inject.arg.Slice> parseSelfSlice(String mixinClass, String subject,
            Map<String, Object> sliceMap, List<ExtrasRefusal> refusals) {
        List<ExtrasRefusal> sliceRefusals = new ArrayList<>();
        for (String element : sliceMap.keySet()) {
            if (!SLICE_ELEMENTS.contains(element)) {
                sliceRefusals.add(new ExtrasRefusal(LedgerCodes.SLICE_ELEMENT_UNSUPPORTED, mixinClass, "", subject,
                        "@Slice 上的 " + element + " 元素加载器没有解释；slice 只承载 id/from/to，忽略会改变搜索区间"));
            }
        }
        String id = sliceMap.get("id") instanceof String s ? s : "";
        dev.unimute.inject.arg.ArgAt defaultFrom = new dev.unimute.inject.arg.ArgAt(AtKind.HEAD,
                Optional.empty(), OptionalInt.empty(), dev.unimute.inject.arg.ArgAt.Shift.NONE,
                dev.unimute.inject.arg.ArgAt.Specifier.DEFAULT);
        dev.unimute.inject.arg.ArgAt defaultTo = new dev.unimute.inject.arg.ArgAt(AtKind.TAIL,
                Optional.empty(), OptionalInt.empty(), dev.unimute.inject.arg.ArgAt.Shift.NONE,
                dev.unimute.inject.arg.ArgAt.Specifier.DEFAULT);
        Optional<dev.unimute.inject.arg.ArgAt> from = sliceMap.get("from") == null ? Optional.of(defaultFrom)
                : parseSliceEndpoint(mixinClass, subject, sliceMap.get("from"), "from", sliceRefusals);
        Optional<dev.unimute.inject.arg.ArgAt> to = sliceMap.get("to") == null ? Optional.of(defaultTo)
                : parseSliceEndpoint(mixinClass, subject, sliceMap.get("to"), "to", sliceRefusals);
        if (!sliceRefusals.isEmpty() || from.isEmpty() || to.isEmpty()) {
            refusals.addAll(sliceRefusals);
            return Optional.empty();
        }
        dev.unimute.inject.arg.Slice built = new dev.unimute.inject.arg.Slice(id, from.get(), to.get());
        if (built.hasUnrecognized()) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_KIND_UNSUPPORTED, mixinClass, "", subject,
                    built.describeUnrecognized()));
            return Optional.empty();
        }
        return Optional.of(built);
    }

    /**
     * 解析 {@code @Slice} 的 {@code from}/{@code to} 端点，与 {@code SliceReader.endpoint} 逐条对齐：
     * 端点种类限 HEAD/RETURN/TAIL/INVOKE/FIELD/NEW/CONSTANT；说明符限 FIRST/LAST/ONE；拒绝 shift 平移；
     * target 与 ordinal、args 规则与自研主注入相同。任何一端解释不了都带码拒绝，绝不退化成全方法。
     */
    private static Optional<dev.unimute.inject.arg.ArgAt> parseSliceEndpoint(String mixinClass, String subject,
            Object raw, String label, List<ExtrasRefusal> refusals) {
        String origin = "slice." + label;
        if (!(raw instanceof Map<?, ?>)) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_ELEMENT_UNSUPPORTED, mixinClass, "", subject,
                    origin + " 不是 @At 注解形态，无法确定区间边界"));
            return Optional.empty();
        }
        Map<String, Object> at = asMap((Map<?, ?>) raw);
        for (String name : at.keySet()) {
            if (!SLICE_ENDPOINT_AT_ELEMENTS.contains(name)) {
                refusals.add(new ExtrasRefusal(LedgerCodes.AT_ELEMENT_UNSUPPORTED, mixinClass, "", subject,
                        "slice 端点上的 " + name + " 元素未被解释；slice 端点只读 value/target/ordinal/shift/remap/args，忽略会改变区间端点"));
                return Optional.empty();
            }
        }
        if (!(at.get("value") instanceof String value)) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_KIND_UNKNOWN, mixinClass, "", subject,
                    origin + " 缺少 value，无法确定端点种类"));
            return Optional.empty();
        }
        int colon = value.indexOf(':');
        String kindText = colon < 0 ? value : value.substring(0, colon);
        Optional<AtKind> kindOpt = AtKind.byName(kindText);
        if (kindOpt.isEmpty()) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_KIND_UNKNOWN, mixinClass, "", subject,
                    origin + " 的 value=\"" + value + "\" 不在注入点词表内"));
            return Optional.empty();
        }
        AtKind kind = kindOpt.get();
        if (!SLICE_ENDPOINT_KINDS.contains(kind)) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_KIND_UNSUPPORTED, mixinClass, "", subject,
                    origin + " 的端点种类 " + kind + " 不是加载器承载的区间边界种类（承载 " + SLICE_ENDPOINT_KINDS + "）"));
            return Optional.empty();
        }
        dev.unimute.inject.arg.ArgAt.Specifier specifier = dev.unimute.inject.arg.ArgAt.Specifier.DEFAULT;
        if (colon >= 0) {
            String spec = value.substring(colon + 1).toUpperCase(java.util.Locale.ROOT);
            specifier = switch (spec) {
                case "FIRST" -> dev.unimute.inject.arg.ArgAt.Specifier.FIRST;
                case "LAST" -> dev.unimute.inject.arg.ArgAt.Specifier.LAST;
                case "ONE" -> dev.unimute.inject.arg.ArgAt.Specifier.ONE;
                default -> null;
            };
            if (specifier == null) {
                refusals.add(new ExtrasRefusal(LedgerCodes.AT_KIND_UNKNOWN, mixinClass, "", subject,
                        origin + " 的说明符 \"" + value + "\" 不在 FIRST/LAST/ONE 词表内（:ALL 端点无法收敛到单条边界，不承载）"));
                return Optional.empty();
            }
        }
        if (at.get("shift") != null) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_ELEMENT_UNSUPPORTED, mixinClass, "", subject,
                    origin + " 端点带 shift：加载器尚未实现区间边界的 shift 平移语义（加载器能力缺口），"
                            + "忽略它会静默改变区间边界，所以拒绝"));
            return Optional.empty();
        }
        OptionalInt ordinal = integerOf(at.get("ordinal"));
        Optional<dev.unimute.inject.arg.MemberRef> targetRef = Optional.empty();
        String targetText = at.get("target") instanceof String t ? t : "";
        if (AtKind.TARGET_BEARING.contains(kind)) {
            if (targetText.isEmpty()) {
                refusals.add(new ExtrasRefusal(LedgerCodes.AT_TARGET_MISSING, mixinClass, "", subject,
                        origin + "=" + kind + " 必须给出 target，否则端点无从匹配"));
                return Optional.empty();
            }
            Optional<dev.unimute.inject.arg.MemberRef> parsedTarget = switch (kind) {
                case INVOKE -> dev.unimute.inject.arg.MemberRef.parseMethod(targetText);
                case FIELD -> dev.unimute.inject.arg.MemberRef.parseField(targetText);
                case NEW -> dev.unimute.inject.arg.MemberRef.parseType(targetText);
                default -> Optional.empty();
            };
            if (parsedTarget.isEmpty()) {
                refusals.add(new ExtrasRefusal(LedgerCodes.AT_TARGET_MALFORMED, mixinClass, "", subject,
                        origin + " 的 target=\"" + targetText + "\" 不是 " + kind + " 端点接受的字面量形态"));
                return Optional.empty();
            }
            targetRef = parsedTarget;
        } else if (at.get("target") != null && !targetText.isEmpty()) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_TARGET_UNEXPECTED, mixinClass, "", subject,
                    origin + "=" + kind + " 不接受 target=\"" + targetText + "\""));
            return Optional.empty();
        }
        List<String> rawArgs = stringsOf(at.get("args"));
        Optional<ConstantArgs> constant = Optional.empty();
        if (!rawArgs.isEmpty() && kind != AtKind.CONSTANT) {
            refusals.add(new ExtrasRefusal(LedgerCodes.AT_ELEMENT_UNSUPPORTED, mixinClass, "", subject,
                    origin + " 写了 args=" + rawArgs + "，但只有 CONSTANT 端点解释 args"));
            return Optional.empty();
        }
        if (kind == AtKind.CONSTANT) {
            if (rawArgs.isEmpty()) {
                refusals.add(new ExtrasRefusal(LedgerCodes.AT_CONSTANT_DISCRIMINATOR_MISSING, mixinClass, "", subject,
                        origin + "=CONSTANT 没有 args 判别式：区间边界必须指明落在哪一种常量上"));
                return Optional.empty();
            }
            ConstantArgs.Parse parsed = ConstantArgs.parse(rawArgs);
            if (parsed.failed()) {
                refusals.add(new ExtrasRefusal(codeOf(parsed.reason().orElseThrow()), mixinClass, "", subject,
                        origin + "=CONSTANT 的 args 无法成为判别式：" + parsed.detail()));
                return Optional.empty();
            }
            constant = parsed.args();
        }
        return Optional.of(new dev.unimute.inject.arg.ArgAt(kind, targetRef, ordinal,
                dev.unimute.inject.arg.ArgAt.Shift.NONE, specifier, constant));
    }

    /**
     * 解析 {@code @At.desc}（上游类型为嵌套注解 {@code @Desc}）。
     *
     * <p>字节码形态：{@code ExtrasScanner.Mapper} 把嵌套注解读成 {@code Map<String, Object>}，
     * 把 {@code Class} 值（ASM {@code Type}）转成 {@code type.getInternalName()} 字符串
     * （对象内部名如 {@code bench/ChainHost}；原始类型描述符如 {@code V}/{@code I}；数组描述符如 {@code [I}）。
     * 本方法把每个写了的字段都变成真筛选条件，写了不支持的字段就带码拒绝、绝不忽略。
     */
    private static ExtrasPlan.DescFilter parseDescFilter(String mixinClass, String subject, AtKind atKind,
            Object rawDesc, List<ExtrasRefusal> refusals) {
        if (!(rawDesc instanceof Map<?, ?> map)) {
            refusals.add(refuseAtElement(mixinClass, subject,
                    "@At.desc 上游类型是嵌套注解 @Desc，实际读到 " + rawDesc.getClass().getSimpleName()));
            return null;
        }
        Map<String, Object> desc = asMap(map);
        Set<String> allowed = Set.of("id", "owner", "value", "ret", "args", "min", "max");
        for (String key : desc.keySet()) {
            if (!allowed.contains(key)) {
                refusals.add(refuseAtElement(mixinClass, subject,
                        "@Desc 上出现了不认识的元素 " + key + "，按「不确定就拒绝」处理"));
                return null;
            }
        }
        if (desc.get("id") != null && !(desc.get("id") instanceof String)) {
            refusals.add(refuseAtElement(mixinClass, subject, "@Desc.id 必须是字符串"));
            return null;
        }
        String descId = desc.get("id") instanceof String s ? s : "at";
        if (!descId.equalsIgnoreCase("at")) {
            refusals.add(refuseAtElement(mixinClass, subject,
                    "@Desc.id = \"" + descId + "\" 指向命名动态选择器注册表引用（上游 InjectionPointData.getTarget"
                            + " 只对 id=\"at\" 把 desc 当当前注入点筛选）；加载器不静默忽略，带码拒绝"));
            return null;
        }
        if (desc.containsKey("min") || desc.containsKey("max")) {
            refusals.add(refuseAtElement(mixinClass, subject,
                    "@Desc 显式写了 min/max 量词（上游 Quantifier 用于可重复描述符匹配计数），"
                            + "加载器未承载量词计数，不静默忽略"));
            return null;
        }
        Optional<String> ownerInternal = Optional.empty();
        if (desc.get("owner") != null) {
            org.objectweb.asm.Type ownerType = classValueToType(desc.get("owner"));
            if (ownerType == null) {
                refusals.add(refuseAtElement(mixinClass, subject, "@Desc.owner 的 Class 值无法解析"));
                return null;
            }
            if (ownerType.getSort() == org.objectweb.asm.Type.OBJECT) {
                ownerInternal = Optional.of(ownerType.getInternalName());
            } else if (ownerType.getSort() != org.objectweb.asm.Type.VOID) {
                refusals.add(refuseAtElement(mixinClass, subject,
                        "@Desc.owner 只能是类或 void.class（不限属主），不能是数组或原始标量类型"));
                return null;
            }
        }
        Optional<String> memberName = Optional.empty();
        if (desc.get("value") != null) {
            if (!(desc.get("value") instanceof String valueText)) {
                refusals.add(refuseAtElement(mixinClass, subject, "@Desc.value（成员名）必须是字符串"));
                return null;
            }
            if (!valueText.isBlank()) {
                memberName = Optional.of(valueText);
            }
        }
        Optional<String> fieldDesc = Optional.empty();
        Optional<List<String>> methodArgDescs = Optional.empty();
        Optional<String> methodReturnDesc = Optional.empty();
        if (desc.get("ret") != null) {
            org.objectweb.asm.Type retType = classValueToType(desc.get("ret"));
            if (retType == null) {
                refusals.add(refuseAtElement(mixinClass, subject, "@Desc.ret 的 Class 值无法解析"));
                return null;
            }
            if (atKind == AtKind.FIELD) {
                fieldDesc = Optional.of(retType.getDescriptor());
            } else {
                methodReturnDesc = Optional.of(retType.getDescriptor());
            }
        }
        if (desc.get("args") != null) {
            if (!(desc.get("args") instanceof List<?> argList)) {
                refusals.add(refuseAtElement(mixinClass, subject, "@Desc.args 必须是 Class<?>[] 列表"));
                return null;
            }
            if (atKind != AtKind.INVOKE) {
                refusals.add(refuseAtElement(mixinClass, subject,
                        "@Desc.args 描述的是方法参数列表，不能用于字段（FIELD）目标，写了会被忽略所以拒绝"));
                return null;
            }
            List<String> argDescs = new ArrayList<>();
            for (Object item : argList) {
                org.objectweb.asm.Type argType = classValueToType(item);
                if (argType == null || argType.getSort() == org.objectweb.asm.Type.VOID) {
                    refusals.add(refuseAtElement(mixinClass, subject,
                            "@Desc.args 里出现了非法参数类型：" + item));
                    return null;
                }
                argDescs.add(argType.getDescriptor());
            }
            methodArgDescs = Optional.of(List.copyOf(argDescs));
        }
        return new ExtrasPlan.DescFilter(ownerInternal, memberName, fieldDesc, methodArgDescs, methodReturnDesc);
    }

    /** 把注解里的 Class 值（ASM {@code Type} 或内部名/描述符字符串）还原为 {@code Type}。 */
    private static org.objectweb.asm.Type classValueToType(Object value) {
        if (value instanceof org.objectweb.asm.Type type) {
            return type;
        }
        if (!(value instanceof String text) || text.isBlank()) {
            return null;
        }
        if (text.length() == 1 && "VZBCSIJFD".indexOf(text.charAt(0)) >= 0) {
            return org.objectweb.asm.Type.getType(text);
        }
        if (text.startsWith("[")) {
            return org.objectweb.asm.Type.getType(text);
        }
        if (text.startsWith("L") && text.endsWith(";")) {
            return org.objectweb.asm.Type.getType(text);
        }
        return org.objectweb.asm.Type.getObjectType(text.replace('.', '/'));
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
