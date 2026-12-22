package dev.unimute.inject.widen;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 宿主字节上**唯一**的放宽应用点：AT 与 AW 两半合成一份计划，类加载器只问这里一句。
 *
 * <h2>为什么要有这一层</h2>
 *
 * <p>两个格式的规则来自不同地方、装在不同时刻（AT 在原版类定义前装配、AW 在依赖判决之后装配），
 * 但它们改的是同一批字节。分成两次 {@code apply} 也能跑，代价是「同一目标上 AT 和 AW 各要一个档位」
 * 这件事变成**调用次序的副作用**：谁后调谁赢，而这件事没有任何一行日志。合并成一份计划后，
 * 「取最宽」是 {@link WideningPlan#merge} 的定义，不是顺序巧合。
 *
 * <h2>两半都可以迟到</h2>
 *
 * <p>AT 的名字投影故意推迟到「第一次真的要用规则时」（真机 r25 的装配段曾经卡在投影上），所以这里存的是
 * {@link Supplier} 而不是现成的计划：谁先装、谁后装都不影响第一次 {@link #apply} 看到的那份合并结果。
 *
 * <h2>记录回送按前端分流</h2>
 *
 * <p>计划里的每条规则都带 {@link WideningRule.Frontend}，命中事实按它回送给产它的那一侧：
 * AW 记「第几条声明改了几个位」，AT 打逐条的 {@code access-transform …} 自证行。核心本身不认格式。
 */
public final class WideningChain {

    /** 一路前端：计划（可迟到）+ 按类取记录回送口。 */
    private record Half(Supplier<WideningPlan> plan, Function<String, WideningListener> listener) {}

    private static final Map<WideningRule.Frontend, Half> HALVES =
            new EnumMap<>(WideningRule.Frontend.class);

    private static volatile WideningPlan merged;

    private WideningChain() {}

    /**
     * 装一路前端。
     *
     * @param plan     这份计划（允许在第一次真正用到时才算出内容）
     * @param listener 按类名取记录回送口：AT 的自证行要带类名，故按类给
     */
    public static synchronized void install(
            WideningRule.Frontend frontend, Supplier<WideningPlan> plan, Function<String, WideningListener> listener) {
        Objects.requireNonNull(frontend, "frontend");
        HALVES.put(frontend, new Half(Objects.requireNonNull(plan, "plan"), Objects.requireNonNull(listener, "listener")));
        merged = null;
    }

    /** 两半合成的计划（合并结果缓存到下一次 install）。 */
    public static WideningPlan plan() {
        WideningPlan current = merged;
        if (current != null) {
            return current;
        }
        return rebuild();
    }

    private static synchronized WideningPlan rebuild() {
        WideningPlan current = merged;
        if (current != null) {
            return current;
        }
        WideningPlan combined = WideningPlan.empty();
        for (WideningRule.Frontend frontend : WideningRule.Frontend.values()) {
            // 写成 Optional 链：`这一路前端还没装` 是合法形态（AT 在定义期之前就可能还没投影完），
            // 不是需要拒绝的缺陷；但「装了却给出空计划」会让读数看起来像「一条规则都没有」，所以
            // 「有没有这一半」只由 HALVES 决定，不在这里再判一次 null。
            Optional<WideningPlan> part = Optional.ofNullable(HALVES.get(frontend))
                    .map(Half::plan)
                    .map(Supplier::get);
            if (part.isPresent()) {
                combined = combined.merge(part.get());
            }
        }
        merged = combined;
        return combined;
    }

    /** 计划里点名了哪些宿主类（装配期按它提前把放宽落到宿主类视图上）。 */
    public static Set<String> plannedClasses() {
        return plan().classes();
    }

    public static boolean covers(String internalName) {
        return plan().covers(internalName);
    }

    public static boolean needsTransform(String internalName, byte[] bytes) {
        return plan().needsTransform(internalName, bytes);
    }

    /**
     * 宿主类定义前的最后一步：按合并后的计划改这份字节的访问位。
     *
     * <p>没有任何规则命中时返回<b>同一个数组</b>——调用方据此区分「改了」与「没改」。
     */
    public static byte[] apply(String internalName, byte[] bytes) {
        WideningPlan current = plan();
        if (current.classCount() == 0 || !current.needsTransform(internalName, bytes)) {
            return bytes;
        }
        return current.apply(internalName, bytes, dispatch(internalName)).bytes();
    }

    /** 清空两半（用例之间必须回到干净状态，否则上一件的放宽会漏到下一件）。 */
    public static synchronized void reset() {
        HALVES.clear();
        merged = null;
    }

    /** 按前端分流的事实回送口。 */
    private static WideningListener dispatch(String internalName) {
        List<Map.Entry<WideningRule.Frontend, WideningListener>> sinks = new ArrayList<>();
        for (WideningRule.Frontend frontend : WideningRule.Frontend.values()) {
            Half half = HALVES.get(frontend);
            if (half != null) {
                sinks.add(Map.entry(frontend, half.listener().apply(internalName)));
            }
        }
        if (sinks.isEmpty()) {
            return WideningListener.NONE;
        }
        return new WideningListener() {
            @Override
            public void started(String name) {
                sinks.forEach(sink -> sink.getValue().started(name));
            }

            @Override
            public void matched(WideningRule rule, String member, int before, int after, boolean innerEntry) {
                sinkOf(rule).matched(rule, member, before, after, innerEntry);
            }

            @Override
            public void skipped(WideningRule rule, String member, int actual, boolean innerEntry) {
                sinkOf(rule).skipped(rule, member, actual, innerEntry);
            }

            @Override
            public void unmatched(WideningRule rule) {
                sinkOf(rule).unmatched(rule);
            }

            @Override
            public void ambiguous(WideningRule rule, List<String> members) {
                sinkOf(rule).ambiguous(rule, members);
            }

            @Override
            public void descriptorDrifted(WideningRule rule, List<String> members) {
                sinkOf(rule).descriptorDrifted(rule, members);
            }

            private WideningListener sinkOf(WideningRule rule) {
                for (Map.Entry<WideningRule.Frontend, WideningListener> sink : sinks) {
                    if (sink.getKey() == rule.frontend()) {
                        return sink.getValue();
                    }
                }
                return WideningListener.NONE;
            }
        };
    }
}
