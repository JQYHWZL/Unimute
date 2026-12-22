package dev.unimute.inject.arg;

import dev.unimute.inject.AtKind;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.objectweb.asm.Type;

/**
 * 把一条 {@link ArgPlan} 落到宿主字节码上：先按 {@code @Slice} 求出可搜索的指令区间，再在区间内按
 * {@code @At} 找出匹配指令，最后把 {@code @ModifyArg} 的实参序号或 {@code @ModifyVariable} 的槽位解出来。
 *
 * <p>这一步是"Slice 承载"的兑现处：没有它，计划里的 slice 只是一段文本；有了它，同一个
 * {@code @At(INVOKE, push, ordinal=0)} 在"方法开头"与"getBuffer 之后"会落到不同的调用上，
 * 测试可以直接断言指令序号。
 *
 * <p>定位纪律：
 *
 * <ol>
 *   <li><b>区间端点是闭区间</b>（Mixin {@code MethodSlice} 的语义）：{@code from}/{@code to} 匹配到的
 *       指令本身可以成为注入点；端点匹配不到是 {@link ArgRefusalCode#SLICE_ENDPOINT_UNMATCHED}，
 *       不是"退化成全方法"。</li>
 *   <li><b>序号在区间内计数</b>：{@code at.ordinal} 统计的是区间内的第几条同类匹配，
 *       与 Mixin 的 slice 语义一致；越界是 {@link ArgRefusalCode#POINT_ORDINAL_OUT_OF_RANGE}。</li>
 *   <li><b>实参序号不猜</b>：显式 index 核对形参个数与类型；{@code index=-1} 按处理器返回类型找唯一
 *       同类型形参，找不到或不唯一都拒绝。</li>
 *   <li><b>局部变量判别器按 Mixin 优先级</b>：{@code ordinal > index > name > 隐式}；判别在<b>注入点</b>
 *       的局部变量视图上做，不在整张 LocalVariableTable 上做（见下）。</li>
 * </ol>
 *
 * <h2>槽位为什么必须按注入点求</h2>
 *
 * <p>LocalVariableTable 是<b>区间表</b>：同一个槽号在不同 pc 上可以是完全不同的变量，同一个变量也可能
 * 只在方法中段存在。因此 {@code @ModifyVariable} 的槽位解析有三条不能省的判据：
 *
 * <ol>
 *   <li><b>候选只在注入点的作用域内取</b>：不在作用域里的条目参不参与序号计数、也不参与名字匹配。
 *       {@code @At("STORE")} 的证据点取<b>该 store 的下一条指令</b>（上游 {@code AfterStoreLocal} 把检查
 *       推迟到 store 之后，因为变量的作用域正是从 store 之后开始），{@code @At("LOAD")} 取 load 指令本身。</li>
 *   <li><b>类型按那个 pc 上的条目核对</b>：不是按"这个槽号出现过的第一条"。取错一条会把 {@code int}
 *       当 {@code float} 读写，运行期表现是 {@code VerifyError}，首帧却指向模组处理器。</li>
 *   <li><b>再用 ASM 帧交叉验证</b>：两套独立证据（LVT 与帧）都有确定答案却不同，说明手里这份宿主字节码
 *       自相矛盾——拒绝并给出码，不挑一边照做。</li>
 * </ol>
 *
 * <p>{@code this} 永不进入候选（槽位从 {@link MethodCode.Method#baseArgIndex()} 起），{@code long}/
 * {@code double} 的第二格是 TOP、同样不作候选：这两个都是上游的候选边界，同时也是槽号算法的一部分
 * （{@code this} 占一槽、按描述符宽度占槽）。
 */
public final class ArgPointResolver {

    private static final String ARGS_CARRIER =
            "Lorg/spongepowered/asm/mixin/injection/invoke/arg/Args;";

    /**
     * 定位一条计划。
     *
     * @throws IllegalArgumentException 计划与宿主类不匹配到无法归类（正常失败全部走拒绝记录）
     */
    public ArgResolveResult resolve(ArgPlan plan, byte[] hostClassBytes) {
        MethodCode.ClassScan scan;
        try {
            scan = MethodCode.scan(hostClassBytes, plan.targetMethod(), plan.targetDescriptor());
        } catch (RuntimeException malformed) {
            return refused(plan, refuseUnreadable(malformed, plan));
        }

        if (!normalize(scan.className()).equals(normalize(plan.targetClass()))) {
            return refused(plan, new ArgRefusal(
                    ArgRefusalCode.TARGET_CLASS_ABSENT,
                    plan.targetClass(),
                    plan.targetSelector(),
                    "宿主字节码里的类名是 " + scan.className() + "，与计划目标 " + plan.targetClass()
                            + " 不一致；@Mixin 目标与宿主代数对不上"));
        }
        Optional<MethodCode.Method> found = scan.method();
        if (found.isEmpty()) {
            return refused(plan, new ArgRefusal(
                    ArgRefusalCode.TARGET_METHOD_ABSENT,
                    plan.targetClass(),
                    plan.targetSelector(),
                    "宿主类存在，但没有声明方法 " + plan.targetSelector()
                            + "；选择器或宿主代数与目标不一致"));
        }
        MethodCode.Method method = found.get();
        if (!method.hasBody()) {
            return refused(plan, new ArgRefusal(
                    ArgRefusalCode.TARGET_METHOD_WITHOUT_BODY,
                    plan.targetClass(),
                    plan.targetSelector(),
                    "宿主方法 " + plan.targetSelector() + " 只有声明、没有方法体（abstract/native 方法没有 Code 属性，"
                            + "既没有指令、也没有局部变量表与帧），没有可以注入的位置；这次没有改"));
        }

        List<ArgRefusal> refusals = new ArrayList<>();
        if (plan.kind() == ArgKind.MODIFY_VARIABLE) {
            if (!variableHandlerShape(plan, refusals)) {
                return refused(plan, refusals);
            }
            if (!declaredIndexIsInTheSlotSpace(plan, method, refusals)) {
                return refused(plan, refusals);
            }
        }

        Optional<Range> range = resolveSlice(plan, method, refusals);
        if (range.isEmpty()) {
            return refused(plan, refusals);
        }

        Optional<List<Integer>> matched = matchQuery(plan, method, range.get(), refusals);
        if (matched.isEmpty()) {
            if (refusals.isEmpty()) {
                return new ArgResolveResult.Skipped(plan,
                        "@" + plan.annotation() + " 的 at=" + plan.at().describe() + " 在 " + plan.slice().describe()
                                + " 内零匹配；这条声明没有计数要求（require=0），按上游 soft-fail 跳过，不判死制品");
            }
            return refused(plan, refusals);
        }

        if (!countsAgree(plan, matched.get().size(), refusals)) {
            return refused(plan, refusals);
        }
        List<ArgPoint> points = buildPoints(plan, method, matched.get(), refusals, range.get().selection());
        if (!refusals.isEmpty()) {
            return refused(plan, refusals);
        }
        if (points.isEmpty()) {
            return refused(plan, new ArgRefusal(
                    ArgRefusalCode.POINT_UNMATCHED,
                    plan.targetClass(),
                    declaration(plan),
                    "@" + plan.annotation() + " 的 at=" + plan.at().describe() + " 在 " + plan.slice().describe()
                            + " 区间内没有匹配到任何指令"));
        }
        return new ArgResolveResult.Resolved(plan, points);
    }

    /** 解析期不知道 mixin 配置，配置级下界按上游缺省 0 处理：它由落地闸按整份配置再核一次。 */
    private static final int NO_CONFIG_BOUND = 0;

    /**
     * 计数核对：判据取自 {@link CountRequirement#bounds}，<b>不在这里自己算</b>。
     *
     * <p>此前这里自算一份（{@code matches < require} 拒、{@code expect > 0 && matches != expect} 拒），并写明
     * 「{@code expect = 0} 当作许可」——那句话是错的：上游 {@code expect} 的缺省值是 {@code -1}（含义「没写」），
     * 所以 {@code 0} 是一个真实取值，语义是「恰好 0 处」，即「此处不该有匹配」。两份判据在同一条声明上给出相反
     * 结论的形态已经出现过，结局取决于哪一份先跑；判据只许一份，解析期与落地期都取 {@link CountRequirement}。
     *
     * <p>{@code allow} 的上限不在这里判：{@code ArgRefusalCode} 里没有「超出上限」这一档，而落地闸
     * （{@code InjectionEngine#countViolation}）本来就会按同一份 bounds 判到它——两处都挂码等于一个越界数两遍。
     */
    /** 这条声明有没有计数要求：{@code require} 未写 / 0 时零匹配是 soft-fail，不是失败。 */
    private static boolean requiresMatch(ArgPlan plan) {
        int[] bounds = CountRequirement.bounds(
                plan.require(), plan.expect(), java.util.OptionalInt.empty(), NO_CONFIG_BOUND);
        return bounds[0] > 0;
    }

    private boolean countsAgree(ArgPlan plan, int matches, List<ArgRefusal> sink) {
        int[] bounds = CountRequirement.bounds(
                plan.require(), plan.expect(), java.util.OptionalInt.empty(), NO_CONFIG_BOUND);
        int least = bounds[0];
        int most = bounds[1];
        if (matches < least) {
            sink.add(refuse(plan, ArgRefusalCode.POINT_REQUIRE_UNMET,
                    "@" + plan.annotation() + " 的 at=" + plan.at().describe() + " 只匹配到 " + matches
                            + " 处，声明要求至少 " + least
                            + " 处；不足即失败是上游语义（InjectionInfo.java:466-471），不降级"));
            return false;
        }
        if (most >= 0 && matches > most) {
            sink.add(refuse(plan, ArgRefusalCode.POINT_EXPECT_MISMATCH,
                    "@" + plan.annotation() + " 的 at=" + plan.at().describe() + " 实际匹配 " + matches
                            + " 处，而 expect 是精确断言（要求恰好 " + most + " 处）；"
                            + "落点与作者预期不符时不改写"));
            return false;
        }
        return true;
    }

    private Optional<Range> resolveSlice(ArgPlan plan, MethodCode.Method method, List<ArgRefusal> sink) {
        int before = sink.size();
        int last = method.instructions().size() - 1;
        StringBuilder selection = new StringBuilder();
        OptionalInt from = endpoint(plan, method, plan.slice().from(), "slice.from", 0, last, sink, selection);
        OptionalInt to = endpoint(plan, method, plan.slice().to(), "slice.to", 0, last, sink, selection);
        if (sink.size() != before) {
            return Optional.empty();
        }
        if (from.getAsInt() > to.getAsInt()) {
            sink.add(refuse(plan, ArgRefusalCode.SLICE_REVERSED,
                    plan.slice().describe() + " 的 to 端点在第 " + to.getAsInt() + " 条指令，早于 from 端点的第 "
                            + from.getAsInt() + " 条；区间大小为负，Mixin 的 MethodSlice 会直接报错"));
            return Optional.empty();
        }
        return Optional.of(new Range(from.getAsInt(), to.getAsInt(), selection.toString()));
    }

    private OptionalInt endpoint(
            ArgPlan plan,
            MethodCode.Method method,
            ArgAt at,
            String where,
            int from,
            int to,
            List<ArgRefusal> sink,
            StringBuilder selection) {
        List<Integer> candidates = candidates(method, at, from, to, OptionalInt.empty());
        if (candidates.isEmpty()) {
            sink.add(refuse(plan, ArgRefusalCode.SLICE_ENDPOINT_UNMATCHED,
                    "slice 的 " + where + "=" + at.describe() + " 在方法 " + plan.targetSelector()
                            + " 里一条指令都没有匹配到；端点必须收敛到一条指令，不能退化成全方法"));
            return OptionalInt.empty();
        }
        if (at.ordinal().isPresent()) {
            int ordinal = at.ordinal().getAsInt();
            if (ordinal >= candidates.size()) {
                sink.add(refuse(plan, ArgRefusalCode.SLICE_ENDPOINT_UNMATCHED,
                        "slice 的 " + where + "=" + at.describe() + " 只有 " + candidates.size()
                                + " 条匹配，无法取 ordinal=" + ordinal + "；端点必须收敛到一条指令"));
                return OptionalInt.empty();
            }
            noteSelection(selection, where, at, candidates, candidates.get(ordinal));
            return OptionalInt.of(candidates.get(ordinal));
        }
        Optional<List<Integer>> selected = applySpecifier(candidates, at.specifier(), true);
        if (selected.isEmpty() || selected.get().size() != 1) {
            sink.add(refuse(plan, ArgRefusalCode.SLICE_ENDPOINT_NOT_UNIQUE,
                    "slice 的 " + where + "=" + at.describe() + " 匹配到 " + candidates.size()
                            + " 条指令，说明符 " + at.specifier() + " 未能收敛到一条"));
            return OptionalInt.empty();
        }
        noteSelection(selection, where, at, candidates, selected.get().get(0));
        return OptionalInt.of(selected.get().get(0));
    }

    /**
     * 端点有多条候选时，写下「匹配到几条、用了第几条（指令序号）」。
     *
     * <p>上游 {@code @Slice} 的端点缺省取第一条，但**选了就有代价**：区间边界挪一条，注入点就换了地方。
     * inject 族走 {@code InstructionRange} 时一直有这条说明，arg 族此前选了第一条什么也不说——两条路
     * 服务不同注解族，判据相同而记录不同，玩家看到的差别就是「有的注入能追到为什么选了这一段，有的不能」。
     */
    private static void noteSelection(
            StringBuilder note, String where, ArgAt at, List<Integer> candidates, int chosen) {
        if (candidates.size() <= 1) {
            return;
        }
        if (note.length() > 0) {
            note.append("；");
        }
        note.append(where).append('=').append(at.describe()).append(" 匹配到 ").append(candidates.size())
                .append(" 条，选用第 ").append(candidates.indexOf(chosen)).append(" 条（序号 ").append(chosen)
                .append('）');
    }

    /**
     * 找出区间内匹配 {@code @At} 的指令序号。
     *
     * <p>{@code @ModifyVariable} 的 {@code STORE}/{@code LOAD} 注入点在这里<b>不</b>按槽位过滤：槽位要按
     * 注入点的局部变量视图求（同一处槽号在不同 pc 上可能是不同变量），所以先按指令种类全部收上来，
     * 再由 {@link #buildPoints} 逐点判别。两条指令（存/取）本来就是两种 kind 的唯一变量 ——
     * 这个分辨以前靠「拿槽号去 filter」，现在靠「先收后判」，判据仍然只有一份。
     */
    private Optional<List<Integer>> matchQuery(
            ArgPlan plan,
            MethodCode.Method method,
            Range range,
            List<ArgRefusal> sink) {
        if (plan.kind() != ArgKind.MODIFY_VARIABLE && (plan.at().kind() == AtKind.STORE
                || plan.at().kind() == AtKind.LOAD)) {
            sink.add(refuse(plan, ArgRefusalCode.AT_KIND_UNSUPPORTED,
                    "@" + plan.annotation() + " 的 at=" + plan.at().kind()
                            + " 是 @ModifyVariable 专用的上下文注入点，实参注解不能使用"));
            return Optional.empty();
        }
        List<Integer> candidates = candidates(method, plan.at(), range.from(), range.to(), OptionalInt.empty());
        if (candidates.isEmpty()) {
            // 零匹配分两档：作者写了 require>=1 才是不成立（拒绝）；缺省 require=0 是上游的「fail soft」，
            // 由调用方记一条跳过。把两档折成拒绝，会把 `@ModifyArg` 上没写 require 的声明判死——
            // 而同一形态写成 `@Inject` 是 SKIPPED，一写法两种结局。
            if (requiresMatch(plan)) {
                sink.add(refuse(plan, ArgRefusalCode.POINT_UNMATCHED,
                        "@" + plan.annotation() + " 的 at=" + plan.at().describe() + " 在 " + plan.slice().describe()
                                + "（第 " + range.from() + ".." + range.to() + " 条指令）内没有匹配到任何指令"));
            }
            return Optional.empty();
        }
        if (plan.at().ordinal().isPresent()) {
            int ordinal = plan.at().ordinal().getAsInt();
            if (ordinal >= candidates.size()) {
                sink.add(refuse(plan, ArgRefusalCode.POINT_ORDINAL_OUT_OF_RANGE,
                        "@" + plan.annotation() + " 的 at.ordinal=" + ordinal + " 超出区间内的匹配条数 "
                                + candidates.size() + "（at=" + plan.at().describe() + "）"));
                return Optional.empty();
            }
            candidates = List.of(candidates.get(ordinal));
        }
        Optional<List<Integer>> specifier = applySpecifier(candidates, plan.at().specifier(), false);
        if (specifier.isEmpty()) {
            sink.add(refuse(plan, ArgRefusalCode.POINT_NOT_UNIQUE,
                    "@" + plan.annotation() + " 的 at=" + plan.at().describe() + " 使用 :ONE 说明符，但区间内匹配到 "
                            + candidates.size() + " 条指令"));
        }
        return specifier;
    }

    /**
     * 按 {@code @At} 选出候选指令序号，不做 ordinal 过滤（由调用方区分"无匹配"与"序号越界"）。
     */
    private List<Integer> candidates(
            MethodCode.Method method, ArgAt at, int from, int to, OptionalInt variableSlot) {
        List<Integer> matched = new ArrayList<>();
        if (from > to) {
            return matched;
        }
        if (at.kind() == AtKind.HEAD) {
            matched.add(from);
            return matched;
        }
        for (int index = from; index <= to; index++) {
            MethodCode.Instruction instruction = method.instructions().get(index);
            if (!matches(instruction, at, variableSlot)) {
                continue;
            }
            if (at.kind() == AtKind.INVOKE_ASSIGN) {
                // 上游 AfterInvoke 的落点：调用之后，紧跟的 store 再往后一条。
                int landing = assignmentLanding(method.instructions(), index);
                if (landing >= 0) {
                    matched.add(landing);
                }
                continue;
            }
            matched.add(index);
        }
        if (at.kind() == AtKind.TAIL && !matched.isEmpty()) {
            return List.of(matched.get(matched.size() - 1));
        }
        return matched;
    }

    private boolean matches(MethodCode.Instruction instruction, ArgAt at, OptionalInt variableSlot) {
        return switch (at.kind()) {
            case HEAD -> false;
            case TAIL, RETURN -> instruction.isReturn();
            case INVOKE -> instruction.isMethodCall()
                    && at.target().map(target -> matchesMember(target, instruction.owner(), instruction.name(),
                            instruction.descriptor())).orElse(false);
            case FIELD -> instruction.isFieldAccess()
                    && at.target().map(target -> matchesMember(target, instruction.owner(), instruction.name(),
                            instruction.descriptor())).orElse(false);
            case NEW -> instruction.isNew()
                    && at.target().map(target -> target.descriptor().equals(instruction.descriptor())).orElse(false);
            case CONSTANT -> at.constant()
                    .flatMap(probe -> instruction.constant().filter(probe::matches))
                    .isPresent();
            case STORE -> instruction.isStore()
                    && (variableSlot.isEmpty() || instruction.varIndex() == variableSlot.getAsInt());
            case LOAD -> instruction.isLoad()
                    && (variableSlot.isEmpty() || instruction.varIndex() == variableSlot.getAsInt());
            // ArgAt 不承载 opcode 元素（实参族的 @At 白名单没有它，写了会在解析层被拒），所以这里只按跳转匹配。
            case JUMP -> isJump(instruction.opcode());
            case INVOKE_ASSIGN -> instruction.isMethodCall()
                    && returnsValue(instruction.descriptor())
                    && at.target().map(target -> matchesMember(target, instruction.owner(), instruction.name(),
                            instruction.descriptor())).orElse(false);
            // INVOKE_STRING 需要「前一条是同一个字符串的 LDC」，实参族还没有这条判据。
            case INVOKE_STRING -> false;
        };
    }

    /** 上游 AfterInvoke 的落点：那次调用之后；紧跟的 store 再往后一条。无后续指令时给 -1。 */
    private static int assignmentLanding(List<MethodCode.Instruction> instructions, int callIndex) {
        int landing = callIndex + 1;
        if (landing >= instructions.size()) {
            return -1;
        }
        int opcode = instructions.get(landing).opcode();
        boolean store = opcode >= org.objectweb.asm.Opcodes.ISTORE
                && opcode <= org.objectweb.asm.Opcodes.ASTORE;
        return store ? landing + 1 : landing;
    }

    /** 返回类型非 void 的调用才可能被赋值：上游 AfterInvoke 直接丢掉 void 调用。 */
    private static boolean returnsValue(String descriptor) {
        int paren = descriptor.lastIndexOf(')');
        return paren >= 0 && paren + 1 < descriptor.length() && descriptor.charAt(paren + 1) != 'V';
    }

    /** 跳转指令（{@code JumpInsnNode} 那一族，不含 switch）。 */
    private static boolean isJump(int opcode) {
        return (opcode >= org.objectweb.asm.Opcodes.IFEQ && opcode <= org.objectweb.asm.Opcodes.JSR)
                || opcode == org.objectweb.asm.Opcodes.IFNULL
                || opcode == org.objectweb.asm.Opcodes.IFNONNULL;
    }

    private boolean matchesMember(MemberRef target, String owner, String name, String descriptor) {
        if (!target.descriptor().equals(descriptor)) {
            return false;
        }
        if (target.name().isPresent() && !target.name().get().equals(name)) {
            return false;
        }
        return target.owner().map(value -> value.equals(owner)).orElse(true);
    }

    private Optional<List<Integer>> applySpecifier(
            List<Integer> candidates, ArgAt.Specifier specifier, boolean sliceEndpoint) {
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        return switch (specifier) {
            case DEFAULT -> Optional.of(sliceEndpoint ? List.of(candidates.get(0)) : List.copyOf(candidates));
            case ALL -> sliceEndpoint ? Optional.empty() : Optional.of(List.copyOf(candidates));
            case FIRST -> Optional.of(List.of(candidates.get(0)));
            case LAST -> Optional.of(List.of(candidates.get(candidates.size() - 1)));
            case ONE -> candidates.size() == 1 ? Optional.of(List.of(candidates.get(0))) : Optional.empty();
        };
    }

    private List<ArgPoint> buildPoints(
            ArgPlan plan,
            MethodCode.Method method,
            List<Integer> matched,
            List<ArgRefusal> sink,
            String selection) {
        List<ArgPoint> points = new ArrayList<>();
        List<ArgRefusal> deferred = new ArrayList<>();
        for (int index : matched) {
            int shifted = shift(plan, index, method.instructions().size(), sink);
            if (shifted < 0) {
                continue;
            }
            MethodCode.Instruction matchedInstruction = method.instructions().get(index);
            MethodCode.Instruction instruction = method.instructions().get(shifted);
            if (plan.kind() == ArgKind.MODIFY_ARG) {
                OptionalInt argumentIndex = argumentIndex(plan, instruction, sink);
                if (argumentIndex.isPresent()) {
                    points.add(new ArgPoint(shifted, instruction.opcode(),
                            "arg@" + instruction.describe(), argumentIndex, OptionalInt.empty(), selection));
                }
                continue;
            }
            if (plan.kind() == ArgKind.MODIFY_ARGS) {
                if (!argsHandlerShape(plan)) {
                    sink.add(refuse(plan, ArgRefusalCode.HANDLER_SHAPE_UNSUPPORTED,
                            "条款侧判据：CLS-004（不确定时默认拒绝）。证据形态：注解 @" + plan.annotation()
                                    + " 声明在 " + plan.mixinClass() + "，处理器 " + plan.handler().member()
                                    + " 的第 1 个形参类型 = "
                                    + firstParameter(plan.handler())
                                    + "，返回值 = " + plan.handler().returnType().getDescriptor()
                                    + "，而 @" + plan.annotation() + " 只接受 void(" + ARGS_CARRIER
                                    + ")Args)。探过：宿主 " + plan.targetClass() + "#" + plan.targetSelector()
                                    + " 的 " + method.instructions().size() + " 条指令里的第 " + index
                                    + " 条（" + method.instructions().get(index).describe()
                                    + "）；参数位置只核了第 1 个形参，因为 Args 载体必须整表进"));
                    continue;
                }
                points.add(new ArgPoint(shifted, instruction.opcode(),
                        "args@" + instruction.describe(), OptionalInt.empty(), OptionalInt.empty(), selection));
                continue;
            }
            List<ArgRefusal> pointRefusals = new ArrayList<>();
            Optional<Variable> captured = variableAt(plan, method, matchedInstruction, pointRefusals);
            if (captured.isEmpty()) {
                if (pointRefusals.isEmpty()) {
                    continue;
                }
                if (isPointLocal(pointRefusals)) {
                    // 「这一处数不到第 ordinal 个同类型变量」「这一处名字不命中」是**这一点**不匹配，
                    // 不是整条声明失败：上游的判别器对每个注入点各求一次，某一点求不到就跳过它。
                    // 只有当所有注入点都求不到时，才把第一条理由作为整条声明的结局报出去。
                    deferred.addAll(pointRefusals);
                    continue;
                }
                // 类型不符、帧与局部变量表冲突、取不到帧：这一处就是错的，立刻停。
                sink.addAll(pointRefusals);
                break;
            }
            Variable variable = captured.get();
            if (plan.at().kind() == AtKind.STORE || plan.at().kind() == AtKind.LOAD) {
                if (matchedInstruction.varIndex() != variable.slot()) {
                    continue;
                }
                Optional<SlotFrames.Category> carried = matchedInstruction.variableCategory();
                SlotFrames.Category declared = categoryOf(variable.descriptor());
                if (carried.isPresent() && carried.get() != declared) {
                    sink.add(refuse(plan, ArgRefusalCode.VARIABLE_INDEX_TYPE_MISMATCH,
                            "@ModifyVariable 的槽位 " + variable.slot() + " 在第 " + index + " 条指令处声明为 "
                                    + variable.descriptor() + "（" + declared + "），而这条指令 "
                                    + matchedInstruction.describe() + " 搬运的是 " + carried.get()
                                    + "；改写前后的种类必须相同"));
                    continue;
                }
            }
            points.add(new ArgPoint(shifted, instruction.opcode(), instruction.describe(),
                    OptionalInt.empty(), OptionalInt.of(variable.slot()), selection));
        }
        points.sort(Comparator.comparingInt(ArgPoint::instructionIndex));
        if (points.isEmpty() && !deferred.isEmpty()) {
            // 一处都没落到：把第一条理由带出去。它与「一条指令都没匹配到」（POINT_UNMATCHED）不同，
            // 说的是「匹配到了指令，但那一处找不到这个变量」。
            sink.add(deferred.get(0));
        }
        return points;
    }

    /**
     * 这一条拒绝说的是「本注入点数不到要捕获的变量」，而不是「宿主字节码与我们的数据自相矛盾」。
     *
     * <p>前者可以逐点发生（上游对每个注入点各求一次判别器），后者一旦出现就是整条声明不能落地。
     */
    private static boolean isPointLocal(List<ArgRefusal> refusals) {
        Set<ArgRefusalCode> local = Set.of(
                ArgRefusalCode.VARIABLE_ORDINAL_NOT_FOUND,
                ArgRefusalCode.VARIABLE_NAME_NOT_FOUND,
                ArgRefusalCode.VARIABLE_NAME_AMBIGUOUS,
                ArgRefusalCode.VARIABLE_IMPLICIT_NOT_FOUND,
                ArgRefusalCode.VARIABLE_IMPLICIT_AMBIGUOUS);
        for (ArgRefusal refusal : refusals) {
            if (!local.contains(refusal.code())) {
                return false;
            }
        }
        return true;
    }

    private int shift(ArgPlan plan, int index, int instructionCount, List<ArgRefusal> sink) {
        int shifted = index;
        if (plan.at().shift() == ArgAt.Shift.BEFORE) {
            shifted = index - 1;
        }
        if (plan.at().shift() == ArgAt.Shift.AFTER) {
            shifted = index + 1;
        }
        if (shifted < 0 || shifted >= instructionCount) {
            sink.add(refuse(plan, ArgRefusalCode.POINT_SHIFT_OUT_OF_RANGE,
                    "@" + plan.annotation() + " 的 at.shift=" + plan.at().shift() + " 把第 " + index
                            + " 条指令平移到 " + shifted + "，越出方法指令边界 [0, " + instructionCount + ")"));
            return -1;
        }
        return shifted;
    }

    private OptionalInt argumentIndex(ArgPlan plan, MethodCode.Instruction invocation, List<ArgRefusal> sink) {
        if (!invocation.isMethodCall()) {
            sink.add(refuse(plan, ArgRefusalCode.POINT_UNMATCHED,
                    "@ModifyArg 的第 " + invocation.index() + " 条指令不是方法调用（" + invocation.describe()
                            + "），无法改写实参"));
            return OptionalInt.empty();
        }
        Type[] arguments = Type.getArgumentTypes(invocation.descriptor());
        Type returnType = plan.handler().returnType();
        Type[] handlerParameters = plan.handler().parameters();
        if (handlerParameters.length == 1) {
            if (!handlerParameters[0].equals(returnType)) {
                sink.add(refuse(plan, ArgRefusalCode.HANDLER_SHAPE_UNSUPPORTED,
                        "@ModifyArg 的单实参处理器 " + plan.handler().member() + " 要求参数类型与返回类型相同，实际 "
                                + handlerParameters[0].getDescriptor() + " -> " + returnType.getDescriptor()
                                + "；Mixin 在 sanityCheck 里直接拒绝这个形状"));
                return OptionalInt.empty();
            }
        } else if (!Arrays.equals(handlerParameters, arguments)) {
            sink.add(refuse(plan, ArgRefusalCode.HANDLER_SHAPE_UNSUPPORTED,
                    "@ModifyArg 的处理器 " + plan.handler().member() + " 有 " + handlerParameters.length
                            + " 个参数，但不等于被调用方法 " + invocation.describe() + " 的形参表 "
                            + Type.getMethodDescriptor(Type.VOID_TYPE, arguments)
                            + "；多实参形态必须逐个对齐"));
            return OptionalInt.empty();
        }
        if (arguments.length == 0) {
            sink.add(refuse(plan, ArgRefusalCode.INVOCATION_HAS_NO_ARGUMENTS,
                    "被注入的调用 " + invocation.describe() + " 没有实参，@ModifyArg 无实参可改"));
            return OptionalInt.empty();
        }
        if (plan.argumentIndex().isPresent()) {
            int index = plan.argumentIndex().getAsInt();
            if (index >= arguments.length) {
                sink.add(refuse(plan, ArgRefusalCode.ARG_INDEX_OUT_OF_RANGE,
                        "@ModifyArg 的 index=" + index + " 超出 " + invocation.describe() + " 的形参个数 "
                                + arguments.length));
                return OptionalInt.empty();
            }
            if (!arguments[index].equals(returnType)) {
                sink.add(refuse(plan, ArgRefusalCode.ARG_INDEX_TYPE_MISMATCH,
                        "@ModifyArg 的 index=" + index + " 指向 " + arguments[index].getDescriptor()
                                + "，但处理器返回 " + returnType.getDescriptor()
                                + "；改写前后类型必须相同"));
                return OptionalInt.empty();
            }
            return OptionalInt.of(index);
        }
        int unique = -1;
        for (int index = 0; index < arguments.length; index++) {
            if (!arguments[index].equals(returnType)) {
                continue;
            }
            if (unique >= 0) {
                sink.add(refuse(plan, ArgRefusalCode.ARG_INDEX_AMBIGUOUS,
                        "@ModifyArg 的 index 缺省（Mixin 的 -1 自动模式）时要求同类型实参唯一，但 "
                                + invocation.describe() + " 的第 " + unique + " 与 " + index + " 个实参都是 "
                                + returnType.getDescriptor() + "；必须显式给 index"));
                return OptionalInt.empty();
            }
            unique = index;
        }
        if (unique < 0) {
            sink.add(refuse(plan, ArgRefusalCode.ARG_INDEX_NOT_FOUND,
                    "@ModifyArg 的 index 缺省（Mixin 的 -1 自动模式）时按处理器返回类型 "
                            + returnType.getDescriptor() + " 找实参，但 " + invocation.describe()
                            + " 没有同类型实参"));
            return OptionalInt.empty();
        }
        return OptionalInt.of(unique);
    }

    private static String firstParameter(HandlerRef handler) {
        Type[] parameters = handler.parameters();
        return parameters.length == 0 ? "<无参数>" : parameters[0].getDescriptor();
    }

    private boolean argsHandlerShape(ArgPlan plan) {
        Type[] parameters = plan.handler().parameters();
        return parameters.length == 1
                && parameters[0].getDescriptor().equals(ARGS_CARRIER)
                && plan.handler().returnType().equals(Type.VOID_TYPE);
    }

    // ── 局部变量判别（按注入点） ────────────────────────────────────────────────

    /** {@code @ModifyVariable} 的候选按这一个形状核对：{@code (T)T}，第一个形参就是捕获类型。 */
    private boolean variableHandlerShape(ArgPlan plan, List<ArgRefusal> sink) {
        Type[] parameters = plan.handler().parameters();
        Type returnType = plan.handler().returnType();
        if (parameters.length == 0 || returnType.equals(Type.VOID_TYPE) || !parameters[0].equals(returnType)) {
            sink.add(refuse(plan, ArgRefusalCode.HANDLER_SHAPE_UNSUPPORTED,
                    "@ModifyVariable 的处理器 " + plan.handler().member()
                            + " 形状必须是 (T)T：第一个参数是捕获类型、返回值与它相同（可追加目标方法形参）；实际参数表 "
                            + describeParameters(plan.handler()) + "，返回值 " + returnType.getDescriptor()));
            return false;
        }
        return true;
    }

    /**
     * 显式 {@code index} 的先决核对：槽号必须真的在方法声明的槽空间里，且不能是 {@code this}。
     *
     * <p>这一步不看注入点，所以放在定位之前：{@code index} 越界说明模组要的槽在这个方法里根本不存在，
     * 与「哪一处注入」无关；把它拖到逐点循环里，会被同一份越界在每个候选指令上各报一次。
     */
    private boolean declaredIndexIsInTheSlotSpace(ArgPlan plan, MethodCode.Method method, List<ArgRefusal> sink) {
        if (plan.variableIndex().isEmpty()) {
            return true;
        }
        int slot = plan.variableIndex().getAsInt();
        if (slot == 0 && !method.isStatic()) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_INDEX_THIS,
                    "@ModifyVariable 的 index=0 在非静态方法上是 this，不是可捕获的局部变量；Mixin 也直接拒绝"));
            return false;
        }
        if (slot < method.baseArgIndex() || slot >= method.maxLocals()) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_INDEX_OUT_OF_RANGE,
                    "@ModifyVariable 的 index=" + slot + " 超出 " + plan.targetSelector() + " 的槽空间 ["
                            + method.baseArgIndex() + ", " + method.maxLocals() + ")；方法里没有这个槽，"
                            + "槽号按 this（占一槽）与形参宽度（long/double 占两槽）之后的位置算；这次没有改"));
            return false;
        }
        return true;
    }

    /**
     * 在一条已匹配指令的注入点上求捕获的变量：选槽 → 核对该 pc 上的类型 → 与 ASM 帧交叉验证。
     *
     * <p>证据点按上游的口径取：{@code @At("STORE")} 是 store 的<b>下一条</b>指令（变量的作用域从 store
     * 之后开始，{@code AfterStoreLocal} 的检查也推迟到那一条），其余注入点就是这条指令本身。
     *
     * <p>显式 {@code index} 且注入点是 {@code STORE}/{@code LOAD} 时，先按「这条指令存/取的是不是那个槽」
     * 过滤：否则每一次与本题无关的存取都会拿那个槽在该处的类型去判一次，同一份声明会在不同指令上报出
     * 互相矛盾的结论。
     */
    private Optional<Variable> variableAt(
            ArgPlan plan,
            MethodCode.Method method,
            MethodCode.Instruction instruction,
            List<ArgRefusal> sink) {
        boolean slotPoint = plan.at().kind() == AtKind.STORE || plan.at().kind() == AtKind.LOAD;
        if (slotPoint && plan.variableIndex().isPresent()
                && instruction.varIndex() != plan.variableIndex().getAsInt()) {
            return Optional.empty();
        }
        int pc = evidencePc(method, instruction);
        String capture = plan.handler().parameters()[0].getDescriptor();
        return selectLocal(plan, method, pc, capture, sink)
                .filter(variable -> !slotPoint || instruction.varIndex() == variable.slot())
                .flatMap(variable -> crossCheck(plan, method, pc, variable, sink));
    }

    /**
     * 判据落在哪一条指令上：store 之后（变量的作用域从那里开始），其余就在本指令。
     *
     * <p>不能一律用本指令：javac 写出的局部变量表条目从 store <b>之后</b>那条指令开始（实测
     * {@code double x = d();} 的 {@code dstore 4} 在偏移 3，而 {@code x} 的条目 start_pc=5），
     * 于是「store 那一条」上这个变量还没有作用域——按那里判会把每一处正常的按槽注入都判成越界。
     */
    private static int evidencePc(MethodCode.Method method, MethodCode.Instruction instruction) {
        int pc = instruction.isStore() ? instruction.index() + 1 : instruction.index();
        return Math.min(pc, Math.max(method.instructions().size() - 1, 0));
    }

    /** 判别器分派：{@code ordinal > index > name > 隐式}，与上游 {@code LocalVariableDiscriminator} 同序。 */
    private Optional<Variable> selectLocal(
            ArgPlan plan, MethodCode.Method method, int pc, String capture, List<ArgRefusal> sink) {
        if (plan.variableOrdinal().isPresent()) {
            return byOrdinal(plan, method, capture, pc, sink);
        }
        if (plan.variableIndex().isPresent()) {
            return byIndex(plan, method, capture, pc, sink);
        }
        if (!plan.variableNames().isEmpty()) {
            return byName(plan, method, capture, pc, sink);
        }
        return implicit(plan, method, capture, pc, sink);
    }

    /**
     * 注入点处、类型与捕获类型一致、且落在候选边界内的局部变量，按槽号排序。
     *
     * <p>边界两条：{@code this} 不在候选里（从 {@code baseArgIndex} 起），{@code long}/{@code double} 的
     * 第二格不在候选里（那一格没有自己的 LocalVariableTable 条目，本来就是 TOP）。
     */
    private static List<MethodCode.Local> candidatesAt(
            MethodCode.Method method, int pc, String capture, boolean argsOnly) {
        List<MethodCode.Local> found = new ArrayList<>();
        for (MethodCode.Local local : method.locals()) {
            if (local.slot() < method.baseArgIndex()) {
                continue;
            }
            if (!local.descriptor().equals(capture)) {
                continue;
            }
            if (!local.covers(pc)) {
                continue;
            }
            if (argsOnly && local.slot() >= method.argumentSlots()) {
                continue;
            }
            found.add(local);
        }
        found.sort(Comparator.comparingInt(MethodCode.Local::slot).thenComparingInt(MethodCode.Local::startIndex));
        return List.copyOf(found);
    }

    private Optional<Variable> byOrdinal(
            ArgPlan plan, MethodCode.Method method, String capture, int pc, List<ArgRefusal> sink) {
        int ordinal = plan.variableOrdinal().getAsInt();
        if (method.locals().isEmpty()) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_ORDINAL_WITHOUT_LVT,
                    "@ModifyVariable 的 ordinal=" + ordinal + " 需要 LocalVariableTable 才能数同类变量，但 "
                            + plan.targetSelector() + " 没有局部变量表（映射过的宿主 jar 通常被剥掉调试信息）；"
                            + "改用 index 且槽位是方法形参才能落地"));
            return Optional.empty();
        }
        List<MethodCode.Local> candidates = candidatesAt(method, pc, capture, plan.argsOnly());
        if (ordinal >= candidates.size()) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_ORDINAL_NOT_FOUND,
                    "@ModifyVariable 的 ordinal=" + ordinal + " 超出第 " + pc + " 条指令处同类型（" + capture
                            + "）且在同作用域内的变量条数 " + candidates.size()
                            + "；序号按槽号从小到大数，this 不参与计数"));
            return Optional.empty();
        }
        return Optional.of(variable(candidates.get(ordinal)));
    }

    private Optional<Variable> byIndex(
            ArgPlan plan, MethodCode.Method method, String capture, int pc, List<ArgRefusal> sink) {
        int slot = plan.variableIndex().getAsInt();
        if (method.locals().isEmpty()) {
            // 没有局部变量表时只认「槽位是方法形参」：形参类型由描述符给出，是可证的；其余槽位类型无从核对。
            Optional<String> argumentDescriptor = method.parameterDescriptorAt(slot);
            if (argumentDescriptor.isEmpty()) {
                sink.add(refuse(plan, ArgRefusalCode.VARIABLE_INDEX_WITHOUT_LVT,
                        "@ModifyVariable 的 index=" + slot + " 不是方法形参槽位，且 " + plan.targetSelector()
                                + " 没有 LocalVariableTable，无法核对槽位类型；非形参变量在没有局部变量表时无法落地"));
                return Optional.empty();
            }
            if (!argumentDescriptor.get().equals(capture)) {
                sink.add(refuse(plan, ArgRefusalCode.VARIABLE_INDEX_TYPE_MISMATCH,
                        "@ModifyVariable 的 index=" + slot + " 是形参槽位，类型 " + argumentDescriptor.get()
                                + "，与处理器捕获类型 " + capture + " 不一致"));
                return Optional.empty();
            }
            return Optional.of(new Variable(slot, capture, Optional.empty()));
        }
        List<MethodCode.Local> covering = method.localsCovering(slot, pc);
        if (covering.isEmpty()) {
            OptionalInt wideStart = method.secondHalfOf(slot, pc);
            if (wideStart.isPresent()) {
                sink.add(refuse(plan, ArgRefusalCode.VARIABLE_INDEX_TYPE_MISMATCH,
                        "@ModifyVariable 的 index=" + slot + " 是槽 " + wideStart.getAsInt() + " 上两格变量（"
                                + describeSlot(method, wideStart.getAsInt(), pc) + "）的第二格；"
                                + "long/double 占两槽，第二格是 TOP，不能单独读写"));
                return Optional.empty();
            }
            if (method.mentionsSlot(slot)) {
                sink.add(refuse(plan, ArgRefusalCode.VARIABLE_OUT_OF_SCOPE,
                        "@ModifyVariable 捕获的槽位 " + slot + " 在第 " + pc
                                + " 条指令处不在 LocalVariableTable 的作用域内；该处这个槽属于另一个变量，"
                                + "或者那个变量还没被声明"));
                return Optional.empty();
            }
            Optional<String> argumentDescriptor = method.parameterDescriptorAt(slot);
            if (argumentDescriptor.isPresent() && argumentDescriptor.get().equals(capture)) {
                return Optional.of(new Variable(slot, capture, Optional.empty()));
            }
            if (argumentDescriptor.isPresent()) {
                sink.add(refuse(plan, ArgRefusalCode.VARIABLE_INDEX_TYPE_MISMATCH,
                        "@ModifyVariable 的 index=" + slot + " 是形参槽位，类型 " + argumentDescriptor.get()
                                + "，与处理器捕获类型 " + capture + " 不一致"));
                return Optional.empty();
            }
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_INDEX_NOT_FOUND,
                    "@ModifyVariable 的 index=" + slot + " 在 " + plan.targetSelector()
                            + " 的 LocalVariableTable 里没有条目，也不是形参槽位"));
            return Optional.empty();
        }
        List<String> descriptors = covering.stream().map(MethodCode.Local::descriptor).distinct().toList();
        if (descriptors.size() > 1) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_INDEX_TYPE_MISMATCH,
                    "@ModifyVariable 的 index=" + slot + " 在第 " + pc + " 条指令处同时命中 " + descriptors.size()
                            + " 条类型不同的局部变量表条目（" + descriptors + "），"
                            + "这份局部变量表自相矛盾，不替它挑一条"));
            return Optional.empty();
        }
        if (!descriptors.get(0).equals(capture)) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_INDEX_TYPE_MISMATCH,
                    "@ModifyVariable 的 index=" + slot + " 在第 " + pc + " 条指令处的变量类型是 " + descriptors.get(0)
                            + "，与处理器捕获类型 " + capture + " 不一致；槽号按 this（占一槽）与形参宽度"
                            + "（long/double 占两槽）之后的位置算"));
            return Optional.empty();
        }
        return Optional.of(variable(covering.get(0)));
    }

    private Optional<Variable> byName(
            ArgPlan plan, MethodCode.Method method, String capture, int pc, List<ArgRefusal> sink) {
        if (method.locals().isEmpty()) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_NAME_WITHOUT_LVT,
                    "@ModifyVariable 的 name=" + plan.variableNames()
                            + " 需要 LocalVariableTable 才能按调试名匹配，但 " + plan.targetSelector()
                            + " 没有局部变量表；调试名在映射/混淆后会丢失，不能按名字猜槽位"));
            return Optional.empty();
        }
        List<MethodCode.Local> candidates = new ArrayList<>();
        for (MethodCode.Local local : candidatesAt(method, pc, capture, plan.argsOnly())) {
            if (plan.variableNames().contains(local.name())) {
                candidates.add(local);
            }
        }
        if (candidates.isEmpty()) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_NAME_NOT_FOUND,
                    "@ModifyVariable 的 name=" + plan.variableNames() + " 在第 " + pc
                            + " 条指令处没有命中类型为 " + capture + " 的变量"));
            return Optional.empty();
        }
        List<Integer> slots = candidates.stream().map(MethodCode.Local::slot).distinct().toList();
        if (slots.size() > 1) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_NAME_AMBIGUOUS,
                    "@ModifyVariable 的 name=" + plan.variableNames() + " 在第 " + pc + " 条指令处命中 " + slots.size()
                            + " 个同类型变量（槽位 " + slots + "），无法确定捕获哪一个"));
            return Optional.empty();
        }
        return Optional.of(variable(candidates.get(0)));
    }

    private Optional<Variable> implicit(
            ArgPlan plan, MethodCode.Method method, String capture, int pc, List<ArgRefusal> sink) {
        if (method.locals().isEmpty()) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_IMPLICIT_WITHOUT_LVT,
                    "@ModifyVariable 没有 ordinal/index/name 判别器时，必须在 LocalVariableTable 里证明"
                            + "同类型变量唯一，但 " + plan.targetSelector() + " 没有局部变量表"));
            return Optional.empty();
        }
        List<MethodCode.Local> candidates = candidatesAt(method, pc, capture, plan.argsOnly());
        List<Integer> slots = candidates.stream().map(MethodCode.Local::slot).distinct().toList();
        if (slots.isEmpty()) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_IMPLICIT_NOT_FOUND,
                    "@ModifyVariable 没有判别器，且第 " + pc + " 条指令处没有类型为 " + capture + " 的变量"));
            return Optional.empty();
        }
        if (slots.size() > 1) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_IMPLICIT_AMBIGUOUS,
                    "@ModifyVariable 没有判别器，但第 " + pc + " 条指令处有 " + slots.size() + " 个类型为 "
                            + capture + " 且在作用域内的变量（槽位 " + slots + "）；Mixin 的隐式模式要求唯一"));
            return Optional.empty();
        }
        return Optional.of(variable(candidates.get(0)));
    }

    /**
     * 帧与 LocalVariableTable 的交叉验证：只认「两边都有确定答案且不同」。
     *
     * <p>两侧比的是<b>种类</b>（{@code int}/{@code float}/{@code long}/{@code double}/引用）与两格变量的
     * 边界：种类不同、或两格值落在只有一格的位置（反之亦然），写出来的就是错宽度的指令。引用与引用之间
     * 不比描述符：帧在合并点上只会给出被抹平的父类型，把它当「不一致」会把每一处正常的分支合流都判死。
     *
     * <p>{@link SlotFrames.Category#EMPTY}（分析器这一格没有确定答案）不参与判定——不知道不是冲突；
     * 只有「我们根本没有帧可用」才是 {@link ArgRefusalCode#VARIABLE_FRAME_UNVERIFIABLE}，且那是拒绝，
     * 不是静默按 LVT 继续。
     */
    private Optional<Variable> crossCheck(
            ArgPlan plan, MethodCode.Method method, int pc, Variable variable, List<ArgRefusal> sink) {
        SlotFrames frames;
        try {
            frames = method.frames();
        } catch (SlotFrames.AnalysisFailed failed) {
            return refuseFrameEvidenceMissing(plan, pc, variable, failed.getMessage(), sink);
        }
        Optional<SlotFrames.Sight> sight = frames.at(pc, variable.slot());
        if (sight.isEmpty()) {
            // 方法能分析、而这条指令没有帧：那是不可达的死代码，写进去的注入永远不执行——那种「成功」是假的。
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_FRAME_UNVERIFIABLE,
                    "加载器在第 " + pc + " 条指令处没有帧（该指令不可达，不在任何执行路径上），"
                            + "没法核对槽位 " + variable.slot() + " 此刻的类型；写进死代码的注入不会执行，"
                            + "这次没有改，模组作者不需要改动"));
            return Optional.empty();
        }
        SlotFrames.Category declared = categoryOf(variable.descriptor());
        SlotFrames.Category seen = sight.get().category();
        if (seen != SlotFrames.Category.EMPTY && seen != declared) {
            sink.add(refuse(plan, ArgRefusalCode.VARIABLE_FRAME_CONFLICTS_WITH_LVT,
                    "加载器内部两套校验对槽位 " + variable.slot() + " 在第 " + pc + " 条指令处存着什么值的结论不一致："
                            + "局部变量表说是 " + variable.descriptor() + "（" + declared + "），栈帧说是 "
                            + sight.get().descriptor() + "（" + seen + "）。这次不按其中一边照做——"
                            + "那会把类型不符的读写写进字节码；这次没有改，模组作者不需要改动"));
            return Optional.empty();
        }
        if (declared == SlotFrames.Category.LONG || declared == SlotFrames.Category.DOUBLE) {
            Optional<SlotFrames.Sight> second = frames.at(pc, variable.slot() + 1);
            if (second.isPresent() && second.get().category() != SlotFrames.Category.EMPTY) {
                sink.add(refuse(plan, ArgRefusalCode.VARIABLE_FRAME_CONFLICTS_WITH_LVT,
                        "加载器内部两套校验对槽位 " + variable.slot() + " 的宽度结论不一致：局部变量表说它是两格的 "
                                + variable.descriptor() + "，栈帧里第二格（槽 " + (variable.slot() + 1) + "）却装着 "
                                + second.get().descriptor() + "（" + second.get().category() + "）"));
                return Optional.empty();
            }
        }
        return Optional.of(variable);
    }

    /**
     * 目标方法过不了数据流分析：本层唯一的独立证据取不到。
     *
     * <p>按 CLS-004「证据不足时默认拒绝」——分析器算不平的方法体，JVM 的校验器同样过不了，
     * 那种宿主类在 {@code defineClass} 时就会 {@code VerifyError}；如果在这里当成「没有帧就算了」，
     * 我们就会把一条注定失败的注入记成已落地。
     */
    private Optional<Variable> refuseFrameEvidenceMissing(
            ArgPlan plan, int pc, Variable variable, String problem, List<ArgRefusal> sink) {
        sink.add(refuse(plan, ArgRefusalCode.VARIABLE_FRAME_UNVERIFIABLE,
                "加载器无法在 " + plan.targetSelector() + " 的第 " + pc + " 条指令处取到栈帧证据，"
                        + "因此没法与局部变量表交叉核对槽位 " + variable.slot() + " 的类型：" + problem
                        + "；这次没有改，模组作者不需要改动"));
        return Optional.empty();
    }

    /** 描述符 → 帧的种类。{@code void} 在处理器形状核对里已经被拒，走到这里记「没有确定答案」。 */
    private static SlotFrames.Category categoryOf(String descriptor) {
        return switch (Type.getType(descriptor).getSort()) {
            case Type.BOOLEAN, Type.CHAR, Type.BYTE, Type.SHORT, Type.INT -> SlotFrames.Category.INT;
            case Type.FLOAT -> SlotFrames.Category.FLOAT;
            case Type.LONG -> SlotFrames.Category.LONG;
            case Type.DOUBLE -> SlotFrames.Category.DOUBLE;
            case Type.ARRAY, Type.OBJECT -> SlotFrames.Category.REFERENCE;
            default -> SlotFrames.Category.EMPTY;
        };
    }

    /** 某个槽在某个 pc 上的声明（给拒绝理由用）：拿不到条目时回报形参描述符或空串。 */
    private static String describeSlot(MethodCode.Method method, int slot, int pc) {
        List<MethodCode.Local> covering = method.localsCovering(slot, pc);
        if (!covering.isEmpty()) {
            return covering.get(0).descriptor() + " " + covering.get(0).name();
        }
        return method.parameterDescriptorAt(slot).orElse("");
    }

    private Variable variable(MethodCode.Local local) {
        return new Variable(local.slot(), local.descriptor(), Optional.of(local));
    }

    private String describeParameters(HandlerRef handler) {
        StringBuilder text = new StringBuilder("(");
        Type[] parameters = handler.parameters();
        for (int index = 0; index < parameters.length; index++) {
            if (index > 0) {
                text.append(", ");
            }
            text.append(parameters[index].getDescriptor());
        }
        return text.append(')').toString();
    }

    private ArgResolveResult refused(ArgPlan plan, List<ArgRefusal> refusals) {
        return new ArgResolveResult.Refused(plan, refusals);
    }

    private ArgResolveResult refused(ArgPlan plan, ArgRefusal refusal) {
        return new ArgResolveResult.Refused(plan, List.of(refusal));
    }

    private ArgRefusal refuseUnreadable(RuntimeException malformed, ArgPlan plan) {
        return new ArgRefusal(
                ArgRefusalCode.UNREADABLE_CLASS,
                plan.targetClass(),
                plan.targetSelector(),
                "宿主 class 字节码无法解析: " + malformed.getMessage());
    }

    private ArgRefusal refuse(ArgPlan plan, ArgRefusalCode code, String reason) {
        return new ArgRefusal(code, plan.targetClass(), declaration(plan), reason);
    }

    private String declaration(ArgPlan plan) {
        return plan.targetSelector() + " @" + plan.annotation();
    }

    private static String normalize(String className) {
        return className.replace('/', '.');
    }

    /** 指令区间，闭区间两端。 */
    private record Range(int from, int to, String selection) {

        private Range {
            selection = selection == null ? "" : selection;
        }
    }

    /** 捕获到的局部变量：槽位、描述符，以及可能的 LocalVariableTable 条目（用于作用域核对）。 */
    private record Variable(int slot, String descriptor, Optional<MethodCode.Local> local) {}

}
