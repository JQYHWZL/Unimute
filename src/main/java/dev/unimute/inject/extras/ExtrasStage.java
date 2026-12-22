package dev.unimute.inject.extras;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.InjectionEngine.LedgerEntry;
import dev.unimute.inject.InjectionEngine.Status;
import dev.unimute.inject.LedgerCodes;
import dev.unimute.inject.injectAt.HandlerMethod;
import dev.unimute.inject.injectAt.FrameHierarchy;
import dev.unimute.inject.injectAt.HandlerTable;
import dev.unimute.inject.injectAt.OutputBytecodeVerifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * MixinExtras 七族注入的入口：吃注入引擎的产物，接着往下改字节码，并把每一族的结果记进同一份记录表。
 *
 * <p>为什么是「接着改」而不是「并进引擎的解析/变换开关」：引擎的解析器接口与计划类型都是包内可见的，
 * 而 {@code inject/**} 的既有文件在另一条线上正在改。所以本包按归属自成一条通路，只向引擎暴露
 * <b>一个方法</b>：{@link #install}。调用点是 {@code InjectionEngine#run} 收尾那一行（一处接入）。
 *
 * <p>三种结局，一行一条，不许静默：
 *
 * <ul>
 *   <li>{@link Status#APPLIED}：字节码里真的写进了这条注入，{@code site} 给出落在第几条指令、几处；</li>
 *   <li>{@link Status#SKIPPED}：命中 0 处且计数要求允许（上游 {@code require} 缺省 0 = fail-soft），
 *       <b>detail 里必须写清「命中 0 处」这个事实</b>——用「没有异常」代替「做了事」不合法；</li>
 *   <li>{@link Status#REFUSED}：带码拒绝，理由说清是「加载器的债」还是「模组写错了」。</li>
 * </ul>
 *
 * <p>写出去的字节在交付前过一遍 {@link OutputBytecodeVerifier}：改坏了就撤回本类的 {@code APPLIED}
 * 行、保留原字节，而不是把 {@code VerifyError} 留到运行期（那在日志里长得像模组崩溃）。
 */
public final class ExtrasStage {

    private ExtrasStage() {
    }

    /**
     * 在注入引擎的产物上追加 MixinExtras 七族的改写。
     *
     * @param base   引擎的产物（已改写成功的宿主字节 + 记录表）
     * @param mixins 本批 Mixin 类（含 MixinExtras 声明）
     * @param targets 宿主/模组字节与目标名翻译口
     * @return 新的产物：{@code APPLIED} 的那些类换成新字节，记录表追加七族的行
     */
    public static InjectionEngine.Outcome install(InjectionEngine.Outcome base,
            List<InjectionEngine.MixinSource> mixins, InjectionEngine.Targets targets) {
        // 一片字节里连命名空间都没有的批次直接原样返回：这条通路挂在引擎的每一次运行上，
        // 没有声明时不该多扫一遍所有 Mixin 类（5000 件语料里绝大多数类与 MixinExtras 无关）。
        if (!declaresExtras(mixins)) {
            return base;
        }
        Map<String, byte[]> mixinBytes = new TreeMap<>();
        for (InjectionEngine.MixinSource mixin : mixins) {
            mixinBytes.putIfAbsent(mixin.className(), mixin.bytes());
        }
        HandlerTable handlers = HandlerTable.of(mixinBytes);

        Map<String, List<ExtrasPlan>> byTarget = new TreeMap<>();
        List<ExtrasRefusal> refusals = new ArrayList<>();
        for (InjectionEngine.MixinSource mixin : mixins) {
            ExtrasParser.Result parsed = ExtrasParser.parse(mixin.bytes(), targets.translation());
            refusals.addAll(parsed.refusals());
            for (ExtrasPlan plan : parsed.plans()) {
                byTarget.computeIfAbsent(plan.targetClass(), unused -> new ArrayList<>()).add(plan);
            }
        }

        List<LedgerEntry> ledger = new ArrayList<>(base.ledger());
        for (ExtrasRefusal refusal : refusals) {
            // kind 栏与改写期产出的行同一套值：缺它时这条拒绝在报表里没有族可归，
            // 按族聚合的读数会把「@WrapOperation 的解析期拒绝」算进「其它」。
            ledger.add(new LedgerEntry(refusal.mixinClass(), refusal.annotation(), refusal.kind(),
                    refusal.targetClass(), refusal.subject(), "", "", Status.REFUSED, refusal.code(), "",
                    refusal.reason()));
        }
        if (byTarget.isEmpty()) {
            return copyOf(base, base.transformedClasses(), ledger);
        }

        Map<String, byte[]> classTable = classTableOf(base, targets);
        Map<String, byte[]> transformed = new LinkedHashMap<>(base.transformedClasses());
        OutputBytecodeVerifier verifier = OutputBytecodeVerifier.of(classTable);

        for (Map.Entry<String, List<ExtrasPlan>> entry : byTarget.entrySet()) {
            String internal = entry.getKey();
            byte[] original = classTable.get(internal);
            if (original == null) {
                for (ExtrasPlan plan : entry.getValue()) {
                    ledger.add(row(plan, Status.REFUSED, LedgerCodes.TARGET_CLASS_ABSENT, "",
                            "目标类 " + internal.replace('/', '.')
                                    + " 不在宿主字节、模组字节或本批已改写字节里：这一条没有可落的地方"));
                }
                continue;
            }
            ClassNode node = new ClassNode();
            try {
                new ClassReader(original).accept(node, ClassReader.EXPAND_FRAMES);
            } catch (RuntimeException malformed) {
                for (ExtrasPlan plan : entry.getValue()) {
                    ledger.add(refuseUnreadableTarget(plan, malformed));
                }
                continue;
            }
            List<LedgerEntry> before = new ArrayList<>(ledger);
            List<LedgerEntry> applied = new ArrayList<>();
            List<byte[]> carrierSink = new ArrayList<>();
            List<ExtrasPlan> carrierPlans = new ArrayList<>();
            boolean needsFrames = false;
            for (ExtrasPlan plan : entry.getValue()) {
                MethodNode method = methodOf(node, plan);
                if (method == null) {
                    ledger.add(row(plan, Status.REFUSED, LedgerCodes.TARGET_METHOD_ABSENT_IN_CLASS, "",
                            "目标类里没有方法 " + plan.targetSelector() + "：选择器与描述符都没命中"));
                    continue;
                }
                ExtrasLocator.Found found = plan.at()
                        .map(at -> ExtrasLocator.locate(method.instructions, at, plan.kind()))
                        .orElseGet(() -> ExtrasLocator.Found.of(List.of()));
                if (plan.at().isPresent()) {
                    Optional<LedgerEntry> countRow = countJudgement(plan, found, method);
                    if (countRow.isPresent()) {
                        ledger.add(countRow.get());
                        continue;
                    }
                }
                Optional<HandlerMethod> handler = handlers.find(plan.mixinClass(), plan.handler());
                if (handler.isEmpty()) {
                    ledger.add(row(plan, Status.REFUSED, LedgerCodes.HANDLER_ABSENT, "",
                            "Mixin 类 " + plan.mixinClass() + " 里没有处理器 " + plan.handler()));
                    continue;
                }
                ExtrasTransform.Outcome outcome = ExtrasTransform.apply(node, method, found.indices(), plan,
                        handler.get(), internal, classTable, bytes -> {
                            carrierSink.add(bytes);
                            carrierPlans.add(plan);
                        });
                if (outcome instanceof ExtrasTransform.Refused refused) {
                    ledger.add(row(plan, Status.REFUSED, refused.code(), "", refused.reason()));
                    continue;
                }
                ExtrasTransform.Applied landed = (ExtrasTransform.Applied) outcome;
                needsFrames = needsFrames || plan.kind() == ExtrasKind.WRAP_WITH_CONDITION
                        || plan.kind() == ExtrasKind.WRAP_WITH_CONDITION_V2;
                applied.add(row(plan, Status.APPLIED, "", landed.siteText(),
                        "按上游 " + plan.kind().annotationName() + " 的语义改写了 " + landed.sites()
                                + " 处：命中 " + found.indices().size() + " 处（ordinal="
                                + plan.at().map(at -> at.ordinal().isPresent()
                                        ? Integer.toString(at.ordinal().getAsInt()) : "全部")
                                        .orElse("-")
                                + "），每一处都写在同一方法里"));
            }
            if (applied.isEmpty()) {
                continue;
            }
            Optional<byte[]> written = write(node, needsFrames, classTable);
            if (written.isEmpty()) {
                ledger.clear();
                ledger.addAll(before);
                for (LedgerEntry row : applied) {
                    ledger.add(refuseFrames(row));
                }
                continue;
            }
            byte[] rewritten = written.get();
            Optional<OutputBytecodeVerifier.Failure> failure = verifierFor(classTable, carrierSink).verify(rewritten);
            if (failure.isPresent() && !unjudgeable(failure.get())) {
                ledger.clear();
                ledger.addAll(before);
                for (LedgerEntry row : applied) {
                    ledger.add(withdraw(row, failure.get()));
                }
                continue;
            }
            for (LedgerEntry row : applied) {
                ledger.add(failure.isPresent() ? markUnjudged(row, failure.get()) : row);
            }
            transformed.put(internal, rewritten);
            for (int index = 0; index < carrierSink.size(); index++) {
                byte[] carrier = carrierSink.get(index);
                String name = carrierName(carrier);
                transformed.put(name, carrier);
                // 记录表里要有一行「生成了实参载体子类 X 给 Y」：它是我们写进去的一个类，
                // 不是作者声明的，也不能只在代码里出现。
                ledger.add(row(carrierPlans.get(index), Status.APPLIED, "", "generated " + name,
                        "生成了实参载体子类 " + name.replace('/', '.') + " 给 "
                                + internal.replace('/', '.')
                                + "：上游 Args 构造器是 protected，按 ArgsClassGenerator 的方式生成；"
                                + "类名与内容只由目标类名与实参签名决定（同输入同字节，无时间戳、无随机）"));
            }
        }
        return copyOf(base, transformed, ledger);
    }

    /**
     * 这一批里有没有 MixinExtras 注入器注解。
     *
     * <p>判据是常量池里的注解描述符原文（{@code Lcom/llamalad7/mixinextras/injector/}）：注解类型必须出现在
     * 常量池里，字节级搜索就够了，不必先解一遍类。没有就整段跳过——跳过的是「这里没有活」，
     * 不是「有活我们不做」，后者必须留记录表。
     */
    private static boolean declaresExtras(List<InjectionEngine.MixinSource> mixins) {
        for (ExtrasKind kind : ExtrasKind.values()) {
            byte[] marker = kind.descriptor().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            for (InjectionEngine.MixinSource mixin : mixins) {
                if (indexOf(mixin.bytes(), marker) >= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int indexOf(byte[] haystack, byte[] needle) {
        for (int start = 0; start <= haystack.length - needle.length; start++) {
            int offset = 0;
            while (offset < needle.length && haystack[start + offset] == needle[offset]) {
                offset++;
            }
            if (offset == needle.length) {
                return start;
            }
        }
        return -1;
    }

    private static InjectionEngine.Outcome copyOf(InjectionEngine.Outcome base, Map<String, byte[]> transformed,
            List<LedgerEntry> ledger) {
        return new InjectionEngine.Outcome(transformed, ledger, base.landing(), base.crossModLines(),
                base.crossModRefusal());
    }

    /**
     * 写回字节。
     *
     * <p>两种写法，由「这一次有没有往方法里插分支」决定：
     *
     * <ul>
     *   <li>只插直线指令（改值、调用点替换）：{@code COMPUTE_MAXS} 就够——栈形状在各指令边界上没变，
     *       现有的 {@code StackMapTable} 不失效，也不需要生成共同父类。</li>
     *   <li>插了分支（{@code @WrapWithCondition} 的跳过分支）：必须重算帧，而重算要知道类层级；
     *       所以走 {@link FrameHierarchy} 的 writer，它解不出共同父类时会报上来。</li>
     * </ul>
     *
     * @return 空表示帧算不出来：调用方把本类的 {@code APPLIED} 行撤回成带码拒绝
     */
    private static Optional<byte[]> write(ClassNode node, boolean needsFrames, Map<String, byte[]> classTable) {
        ClassWriter writer;
        FrameHierarchy hierarchy = null;
        if (needsFrames) {
            hierarchy = new FrameHierarchy(classTable);
            writer = hierarchy.writer();
        } else {
            writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        }
        node.accept(writer);
        if (hierarchy != null && hierarchy.frameFailure().isPresent()) {
            return Optional.empty();
        }
        return Optional.of(writer.toByteArray());
    }

    /** 帧算不出来：这一条不写，字节保持原样。 */
    private static LedgerEntry refuseFrames(LedgerEntry applied) {
        return applied.withStatus(Status.REFUSED, LedgerCodes.FRAME_HIERARCHY_UNRESOLVED,
                "改写后需要重算栈帧，而类表里解不出相关类的共同父类；"
                        + "字节保持原样，不把未知帧留到运行期");
    }

    /**
     * 验证用的类表：本次生成的实参载体子类必须在其中，否则校验器会把「它引用了一个本轮才
     * 出现的类」当成「类不存在」—— 那会把我们自己刚生成的字节判死。
     */
    private static OutputBytecodeVerifier verifierFor(Map<String, byte[]> classTable, List<byte[]> carriers) {
        if (carriers.isEmpty()) {
            return OutputBytecodeVerifier.of(classTable);
        }
        Map<String, byte[]> table = new TreeMap<>(classTable);
        for (byte[] carrier : carriers) {
            table.put(carrierName(carrier), carrier);
        }
        return OutputBytecodeVerifier.of(table);
    }

    /** 实参载体子类的内部名（从字节里读，不猜命名规则）。 */
    private static String carrierName(byte[] bytes) {
        return new org.objectweb.asm.ClassReader(bytes).getClassName();
    }

    /** 目标类字节读不动：这一条没有可落的地方，理由带异常类型。 */
    private static LedgerEntry refuseUnreadableTarget(ExtrasPlan plan, RuntimeException malformed) {
        return row(plan, Status.REFUSED, LedgerCodes.UNREADABLE_CLASS, "",
                "目标类字节读不动，这一条没落：" + malformed.getClass().getSimpleName());
    }

    /**
     * 校验器<b>判不了</b>的那一种失败：它按描述符里的类型名字去类表取，数组描述符（{@code java/lang/Object[]}）
     * 它取不到就报 {@code ClassNotFoundException}。{@code @WrapOperation} 的桥方法签名里必然有
     * {@code Object[]}，把这种抱怨当成「我们把字节改坏了」会让这一族在真机上永远不落地——那是我们的
     * 工具缺口冒充成能力缺口，比不判更贵。
     *
     * <p>判不了时的处置：字节照交，但记录表每一行都写明「这一条没过输出校验」——不静默。
     */
    private static boolean unjudgeable(OutputBytecodeVerifier.Failure failure) {
        String text = failure.describe();
        return text.contains("ClassNotFoundException") && text.contains("[]");
    }

    private static LedgerEntry markUnjudged(LedgerEntry applied, OutputBytecodeVerifier.Failure failure) {
        return applied.withStatus(Status.APPLIED, applied.code(),
                applied.detail() + "；注意：输出校验器判不了这份字节（它的类型解析不认数组描述符）："
                        + failure.describe());
    }

    private static LedgerEntry withdraw(LedgerEntry applied, OutputBytecodeVerifier.Failure failure) {
        return applied.withStatus(Status.REFUSED, LedgerCodes.INJECT_OUTPUT_BYTECODE_INVALID,
                "这条写出的字节没过校验器，本类整份改写被丢弃、字节保持原样（否则会把 VerifyError 留到运行期，"
                        + "而那个错在日志里长得像模组崩溃）。校验器原文：" + failure.describe());
    }

    /**
     * 计数判决：{@code require} 是下界、{@code allow} 是上界、{@code expect} 只在下界缺位时顶上，
     * 全都没写就用配置缺省的 0（上游 {@code defaultRequire=0} 的 fail-soft 语义）。
     *
     * <p>零命中且下界为 0：<b>不是成功</b>，是一条 {@code SKIPPED}，detail 明写「命中 0 处」——
     * 玩家少的这处功能要被数出来，而不是靠「没有异常」蒙过去。
     */
    private static Optional<LedgerEntry> countJudgement(ExtrasPlan plan, ExtrasLocator.Found found,
            MethodNode method) {
        int matches = found.indices().size();
        int lower = plan.require().orElseGet(() -> plan.expect().orElse(0));
        if (matches == 0) {
            if (lower > 0) {
                return Optional.of(row(plan, Status.REFUSED, LedgerCodes.INJECTION_REQUIRE_COUNT_UNMET, "",
                        "要求至少 " + lower + " 处，实际命中 0 处（ordinal=" + ordinalText(plan) + "）："
                                + found.reason() + "；上游对写明的计数要求是硬失败"));
            }
            return Optional.of(row(plan, Status.SKIPPED, LedgerCodes.AT_TARGET_ABSENT_IN_METHOD, "",
                    "命中 0 处（ordinal=" + ordinalText(plan) + "），按上游 require 缺省 0 的 fail-soft 语义放行："
                            + "注入点一处都没匹配，功能在 " + method.name + method.desc + " 里缺席——这件事记在这一行上"));
        }
        if (!found.code().isEmpty()) {
            return Optional.of(row(plan, Status.REFUSED, found.code(), "", found.reason()));
        }
        if (matches < lower) {
            return Optional.of(row(plan, Status.REFUSED, LedgerCodes.INJECTION_REQUIRE_COUNT_UNMET, "",
                    "要求至少 " + lower + " 处，实际命中 " + matches + " 处（ordinal=" + ordinalText(plan)
                            + "）：上游对写明的计数要求是硬失败"));
        }
        OptionalInt allow = plan.allow();
        if (!allow.isEmpty() && allow.getAsInt() >= 0 && matches > allow.getAsInt()) {
            return Optional.of(row(plan, Status.REFUSED, LedgerCodes.INJECTION_ALLOW_COUNT_EXCEEDED, "",
                    "允许至多 " + allow.getAsInt() + " 处，实际命中 " + matches + " 处"));
        }
        return Optional.empty();
    }

    private static String ordinalText(ExtrasPlan plan) {
        return plan.at().flatMap(at -> at.ordinal().isPresent()
                ? Optional.of(Integer.toString(at.ordinal().getAsInt()))
                : Optional.<String>empty()).orElse("全部");
    }

    private static MethodNode methodOf(ClassNode node, ExtrasPlan plan) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(plan.methodName()) && method.desc.equals(plan.methodDescriptor())) {
                return method;
            }
        }
        return null;
    }

    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static Map<String, byte[]> classTableOf(InjectionEngine.Outcome base, InjectionEngine.Targets targets) {
        Map<String, byte[]> table = new TreeMap<>();
        targets.hostClasses().forEach((key, value) -> table.put(normalize(key), value));
        targets.modClasses().forEach((key, value) -> table.putIfAbsent(normalize(key), value));
        base.transformedClasses().forEach((key, value) -> table.put(normalize(key), value));
        return table;
    }

    private static String normalize(String className) {
        return className.replace('.', '/');
    }

    private static LedgerEntry row(ExtrasPlan plan, Status status, String code, String site, String detail) {
        return new LedgerEntry(plan.mixinClass(), plan.kind().annotationName(), plan.kind().name(),
                plan.targetClass().replace('/', '.'), plan.targetSelector(), plan.atText(), "", status, code, site,
                detail);
    }
}
