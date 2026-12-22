package dev.unimute.host;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * 启动摘要里「本次加载放弃了什么」的三节：<b>修饰符差异</b>、<b>按条件适用跳过的注入</b>、<b>注册表默认键</b>。
 *
 * <h2>为什么要一个对象</h2>
 *
 * <p>这三件此前各自算得出来、各自没人看：修饰符例外只在闸门的 TSV 里、plugin-gated 只在预检计划的
 * 一个计数里、默认键在 {@code RegistryBuilder} 里被存下来又被丢掉。三处各写一段渲染，就会出现
 * 「摘要说 11 条、报告说 9 条」这种谁都想不到的错配，所以这里是<b>唯一</b>的合成点：
 * {@link #lines()} 是这三节唯一的渲染，{@code HostLauncher.reportAbandoned} 只把它逐行转发。
 *
 * <h2>三条不变式</h2>
 *
 * <ol>
 *   <li><b>不聚合</b>：一条例外、一条被跳过的注入、一张表各占一行。合成「3 条」读者就不知道少了哪个；</li>
 *   <li><b>0 条也有一行</b>：plugin-gated 为 0 时印一行说清为什么是 0——「没有跳过」与「没打印」
 *       在日志里长得一样，而下一步要做的事完全不同；</li>
 *   <li><b>玩家视图里不许出现码形态与 {@code class_123} 这种内部名</b>：这三节进的是启动摘要，
 *       读的人是玩家。码与内部名留在报告文件与证据行里（{@code StartupGaveUpSectionsTest} 把这条钉住）。</li>
 * </ol>
 *
 * @param modifierExceptions   与上游的修饰符差异（数据来自 {@link ModifierExceptions}）
 * @param pluginGated          按条件适用（{@code @Pseudo} / 配置 plugin）跳过、因而不进静态计划的注入
 * @param registrationDefaults 注册表默认键：谁答得出、答的是什么
 */
public record StartupGaveUp(
        List<ModifierExceptions.Entry> modifierExceptions,
        List<PluginGated> pluginGated,
        List<RegistrationDefaults.Entry> registrationDefaults) {

    public StartupGaveUp {
        modifierExceptions = List.copyOf(Objects.requireNonNull(modifierExceptions, "modifierExceptions"));
        pluginGated = List.copyOf(Objects.requireNonNull(pluginGated, "pluginGated"));
        registrationDefaults = List.copyOf(Objects.requireNonNull(registrationDefaults, "registrationDefaults"));
    }

    /**
     * 一条因「条件适用」而不进静态计划的注入。
     *
     * @param modId 声明它的模组（预检记的 {@code declaredBy}）
     * @param mixin 这条注入所在的 mixin 类，取<b>简单名</b>：全限定名里的包路径对玩家没有信息量，
     *              而目标类名常常是 {@code class_123} 这种内部名，不许出现在摘要里
     * @param target 目标（{@code 类#成员}）；只进数据、不进摘要正文，理由同上
     */
    public record PluginGated(String modId, String mixin, String target) {
        public PluginGated {
            requireText(modId, "pluginGated.modId");
            requireText(mixin, "pluginGated.mixin");
            requireText(target, "pluginGated.target");
        }
    }

    /**
     * 从这一次加载的静态计划取三节数据。
     *
     * @param plan 预检计划；被拒的那一路一件都没放行，没有计划可报，此时传 {@link Optional#empty()}
     */
    public static StartupGaveUp of(Optional<dev.unimute.preflight.MixinPreflight.Plan> plan) {
        return new StartupGaveUp(
                ModifierExceptions.entries(),
                pluginGated(plan),
                RegistrationDefaults.entries());
    }

    /**
     * 条件适用被跳过的那些注入，按 (模组, mixin, 目标) 去重排序。
     *
     * <p>判据只认预检自己写在 {@code reason} 里的那一枚标记，不在这里按「配置里有没有 plugin」再猜一次：
     * 猜测的第二份判据迟早与预检分叉，而分叉的症状是「预检说跳过了 3 条、摘要说 2 条」。
     */
    static List<PluginGated> pluginGated(Optional<dev.unimute.preflight.MixinPreflight.Plan> plan) {
        List<PluginGated> ordered = new ArrayList<>(
                plan.map(StartupGaveUp::collectPluginGated).orElseGet(List::of));
        ordered.sort(java.util.Comparator.comparing(PluginGated::modId)
                .thenComparing(PluginGated::mixin)
                .thenComparing(PluginGated::target));
        return List.copyOf(ordered);
    }

    private static List<PluginGated> collectPluginGated(dev.unimute.preflight.MixinPreflight.Plan plan) {
        Map<String, PluginGated> unique = new LinkedHashMap<>();
        // 装配期真的问了插件的那些 mixin：插件说可以、于是进了注入的，不许在这里再写成「跳过」。
        // 判据与做决定的是同一处（{@code MixinPluginHost#noteApplied}），不在这里按配置里有没有 plugin 再猜一次。
        java.util.Set<String> appliedByPlugin = dev.unimute.host.early.MixinPluginHost.appliedMixins();
        // 被判成软依赖探测的那些 (模组, 目标)：跳过记录照留在计划里（可数），但不进「放弃了什么」——
        // 模组探的是一个没装的外部模组，对应功能本来就不存在，没有东西被放弃。
        java.util.Set<String> probed = new java.util.TreeSet<>();
        for (dev.unimute.failure.SoftProbe probe : plan.softProbes()) {
            probed.add(probe.modId() + '\u0000' + probe.target());
        }
        for (dev.unimute.preflight.MixinPreflight.OptionalMixinInapplicable item : plan.optionalInapplicable()) {
            if (!item.reason().contains(dev.unimute.preflight.MixinPreflight.Plan.CONDITIONAL_SKIP_MARKER)) {
                continue;
            }
            if (appliedByPlugin.contains(item.mixinClass())) {
                continue;
            }
            if (probed.contains(item.declaredBy() + '\u0000' + item.target())) {
                continue;
            }
            PluginGated entry = new PluginGated(item.declaredBy(), simpleName(item.mixinClass()), item.target());
            unique.putIfAbsent(entry.modId() + '\u0000' + entry.mixin() + '\u0000' + entry.target(), entry);
        }
        return List.copyOf(unique.values());
    }

    private static String simpleName(String internalOrDotted) {
        String trimmed = internalOrDotted == null ? "" : internalOrDotted.trim();
        int slash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('.'));
        String simple = slash >= 0 ? trimmed.substring(slash + 1) : trimmed;
        return simple.isBlank() ? "未命名 mixin" : simple;
    }

    /**
     * 三节的正文，顺序固定：修饰符差异 → 按条件跳过 → 注册表默认键。
     *
     * @return 逐行；每节自带标题行与条数，0 条时也有说明行
     */
    public List<String> lines() {
        List<String> lines = new ArrayList<>();
        long debts = modifierExceptions.stream().filter(ModifierExceptions.Entry::owes).count();
        lines.add("=== 本次加载与上游的修饰符差异（" + modifierExceptions.size() + " 条："
                + debts + " 条加载器没做到、" + (modifierExceptions.size() - debts) + " 条放在别处实现）===");
        for (ModifierExceptions.Entry entry : modifierExceptions) {
            lines.add("modifier-exception " + ModifierExceptions.line(entry));
        }
        lines.add("=== 本次加载按条件适用跳过的注入（" + pluginGated.size() + " 条）===");
        if (pluginGated.isEmpty()) {
            lines.add("plugin-gated 0 条：本次没有条件适用的目标缺席"
                    + "（制品里没有带插件配置或 @Pseudo 的 mixin，或者有、且它们的目标都解析到了）");
        } else {
            for (PluginGated skip : pluginGated) {
                lines.add("plugin-gated 模组 " + skip.modId() + " 的 " + skip.mixin()
                        + "：这条注入按条件适用被跳过（@Pseudo 的目标可以不在，"
                        + "或由配置里的插件在运行期决定用不用），静态计划里不做它");
            }
        }
        // 软依赖探测不列在本节：模组只是探了一下「那个外部模组装没装」，对应功能本来就不存在，
        // 这里没有放弃任何东西。它另有出口（运行日志的探测观察行与报告里的探测计数列）。
        // 这一行是玩家文案：不许出现码形态、内部名与命名空间路径（StartupGaveUpSectionsTest 逐句扫）。
        lines.add("（模组只是探了一下别的模组装没装、对应功能本来就不存在的情况不计入本节："
                + "那些条目不构成「放弃了什么」，逐条见运行日志的探测观察行与报告里的探测计数列）");
        long declared = registrationDefaults.stream().filter(RegistrationDefaults.Entry::declared).count();
        lines.add("=== 注册表默认键（" + registrationDefaults.size() + " 张表，其中 " + declared
                + " 张答得出默认项）===");
        if (registrationDefaults.isEmpty()) {
            lines.add("registration-default 0 张：本次没有建过表，也没有可答的默认项");
        } else {
            for (RegistrationDefaults.Entry entry : registrationDefaults) {
                lines.add("registration-default " + entry.line());
            }
        }
        return List.copyOf(lines);
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " 不得为空：摘要里一行一条，缺字段就是静默少一行");
        }
    }
}
