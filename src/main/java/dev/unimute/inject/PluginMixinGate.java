package dev.unimute.inject;

import dev.unimute.host.ArtifactSources;
import dev.unimute.host.early.MixinPluginHost;
import dev.unimute.ir.UmIr;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * 插件对「这条 mixin 落不落到这个目标上」的回答，折成一张三档表：<b>放行</b>、<b>否决</b>、<b>判不了</b>。
 *
 * <h2>为什么要有这一层</h2>
 *
 * <p>此前预检的判据是「配置里写了 {@code plugin} ⇒ 静态判不了」，而同一份配置在装配期其实**已经被问过了**
 * （{@link MixinPluginHost} 逐 {@code (目标, mixin)} 调 {@code shouldApplyMixin}）。两处判据一个猜、一个问，
 * 于是同一批制品在静态计划里是「UNKNOWN / 按条件适用跳过」，在实际注入里是「已应用」——计划与台账比注入少几条，
 * 读报表的人无从分辨那是少做还是少记。
 *
 * <p>这里把判据换成**读插件的答案**：真正跑一遍 {@code onLoad} 与逐目标的 {@code shouldApplyMixin}，
 * 把结论连码带理由记下来。判据的位置与它依赖的那次求值同相（都发生在字节被改写之前），所以计划集合能等于注入集合。
 *
 * <h2>三档各自的下场</h2>
 *
 * <table>
 *   <caption>决策 → 计划 / 注入</caption>
 *   <tr><th>状态</th><th>含义</th><th>计划</th><th>注入</th><th>留痕</th></tr>
 *   <tr><td>{@link State#ALLOWED}</td><td>插件对全部目标返回 {@code true}</td><td>进</td><td>进</td>
 *       <td>一行 {@code state=ALLOWED}</td></tr>
 *   <tr><td>{@link State#VETOED}</td><td>插件否决了这条 mixin 的全部目标（含「只否决一部分目标」：
 *       我们的注入单位是整类，做不到按目标拆，整条不应用）</td><td>不进</td><td>不进</td>
 *       <td>一行 {@code state=VETOED} + 插件宿主给出的码</td></tr>
 *   <tr><td>{@link State#UNDECIDABLE}</td><td>插件类取不到 / 建不起来 / {@code onLoad} 或
 *       {@code shouldApplyMixin} 抛出</td><td>默认进（宽容），{@code --strict} 下不进</td><td>同上</td>
 *       <td>一行 {@code state=UNDECIDABLE} + 失败码</td></tr>
 * </table>
 *
 * <p>「判不了」默认宽容是上游语义（没有插件就没有门），但宽容不等于闭嘴：失败码与证据必须逐条落在
 * {@link Decision#evidenceLine()} 里，否则「插件把一半 mixin 关了」与「我们没执行插件」在日志里长得一样。
 *
 * <h2>与装配层的关系</h2>
 *
 * <p>这里只回答「插件怎么说」，不改任何字节、不写 {@link MixinPluginHost} 的静态台账
 * （那份台账属于装配期那一次调用，两处都写会让同一批行印两遍）。装配层照旧自己问一次并记录；
 * 两边问的是同一个宿主类、同一粒度 {@code (目标, mixin)}、同一份输入，所以答案一致——
 * 一致性的用例在 {@code PluginGateAlignmentTest} 里逐条比集合，不靠这段话保证。
 */
public final class PluginMixinGate {

    /** 一条 mixin 的结局。 */
    public enum State {
        /** 插件对全部目标说可以。 */
        ALLOWED,
        /** 插件否决（全部目标，或只否决了一部分而整条不应用）。 */
        VETOED,
        /** 插件不可用或抛出：判不了。 */
        UNDECIDABLE
    }

    /**
     * 一条 mixin 的答案。
     *
     * @param artifact    制品文件名（台账点名用）
     * @param configId    声明它的 mixin 配置
     * @param pluginClass 配置里 {@code plugin} 写的类名
     * @param mixinClass  mixin 的点分全限定名
     * @param state       三档结局
     * @param code        带码留痕：{@code VETOED} 的部分否决、{@code UNDECIDABLE} 的失败码；
     *                    普通否决与放行没有码（那不是缺陷，是插件的答案），记 {@code "-"}
     * @param reason      给人看的一行：谁、对哪些目标、为什么
     * @param targets     这一次真的问过的目标类（点分名）
     */
    public record Decision(
            String artifact,
            String configId,
            String pluginClass,
            String mixinClass,
            State state,
            String code,
            String reason,
            List<String> targets) {

        public Decision {
            requireText(artifact, "pluginDecision.artifact");
            requireText(configId, "pluginDecision.configId");
            requireText(pluginClass, "pluginDecision.pluginClass");
            requireText(mixinClass, "pluginDecision.mixinClass");
            Objects.requireNonNull(state, "pluginDecision.state");
            requireText(reason, "pluginDecision.reason");
            targets = List.copyOf(targets);
            code = code == null || code.isBlank() ? "-" : code;
        }

        /** 内部名写法：{@link MixinPluginHost#noteApplied} 与 IR 的类条目都用这一种。 */
        public String mixinInternalName() {
            return mixinClass.replace('.', '/');
        }

        /**
         * 台账那一行。**一行说全**：谁（mixin / 配置 / 插件 / 制品）、对哪些目标、结局、码、理由。
         *
         * <p>拆成两行（一条状态、一条理由）就会出现「状态与理由各说各话」的台账：读的人得自己把两行配上。
         */
        public String evidenceLine() {
            return "mixin-plugin-decision state=" + state
                    + " mixin=" + mixinClass
                    + " config=" + configId
                    + " plugin=" + pluginClass
                    + " artifact=" + artifact
                    + " targets=" + (targets.isEmpty() ? "-" : String.join(",", targets))
                    + " code=" + code
                    + " reason=" + reason;
        }
    }

    /**
     * 一次求值的全量答案。
     *
     * @param byMixin       内部名 → 答案
     * @param strict        玩家的 {@code --strict}：只影响「判不了」那一档进不进计划／注入，不改答案本身
     * @param evidenceLines 逐条记录行（顺序即求值顺序）
     */
    public record Verdicts(Map<String, Decision> byMixin, boolean strict, List<String> evidenceLines) {

        public Verdicts {
            byMixin = Map.copyOf(byMixin);
            evidenceLines = List.copyOf(evidenceLines);
        }

        /** 没有求值（这条路上拿不到制品路径）：任何 mixin 都没有答案，由调用方记成视野债。 */
        public static Verdicts none() {
            return new Verdicts(Map.of(), false, List.of());
        }

        /** 这条 mixin 有没有答案。点分与内部名两种写法都收：IR 与插件宿主各用一种。 */
        public Optional<Decision> of(String mixinClass) {
            return Optional.ofNullable(byMixin.get(mixinClass.replace('.', '/')));
        }

        /**
         * 这条 mixin 会不会被插件挡在注入之外。
         *
         * <p>「判不了」在 {@code --strict} 下也算挡住：上游此时是硬失败，我们默认宽容（继续加载、留码），
         * 玩家显式要严格时就必须与上游同一支。
         */
        public boolean excluded(String mixinClass) {
            return of(mixinClass)
                    .filter(decision -> decision.state() == State.VETOED
                            || (decision.state() == State.UNDECIDABLE && strict))
                    .isPresent();
        }

        /** 按求值顺序（制品 id → 配置 → mixin）列出全部答案。 */
        public List<Decision> ordered() {
            List<Decision> ordered = new ArrayList<>(byMixin.values());
            ordered.sort(Comparator.comparing(Decision::mixinClass)
                    .thenComparing(Decision::artifact)
                    .thenComparing(Decision::configId));
            return List.copyOf(ordered);
        }

        /** 某一档的答案条数。 */
        public int count(State state) {
            return (int) byMixin.values().stream().filter(decision -> decision.state() == state).count();
        }

        /** 某一档的答案（按确定顺序）。 */
        public List<Decision> ofState(State state) {
            return ordered().stream().filter(decision -> decision.state() == state).toList();
        }
    }

    private PluginMixinGate() {
    }

    /**
     * 真的跑一遍插件，把每份带 {@code plugin} 的配置里的每条 mixin 问出一个答案。
     *
     * <p>粒度与装配层逐字一致：**逐 {@code (目标, mixin)} 问一次**，目标取这条 mixin 声明里出现过的类
     * （去重、保序）。只问一次目标集合、或把多目标合成一次问，都会让「只否决了其中一个目标」的插件
     * 给出与装配层不同的答案。
     *
     * @param mods           本次放行的 UMIR
     * @param jarsByFileName 制品文件名 → 路径：插件类就在制品自己的 jar 里
     * @param strict         玩家的 {@code --strict}（只影响「判不了」那一档的结局）
     */
    public static Verdicts evaluate(List<UmIr.Mod> mods, Map<String, Path> jarsByFileName, boolean strict) {
        Objects.requireNonNull(mods, "mods");
        Objects.requireNonNull(jarsByFileName, "jarsByFileName");
        List<UmIr.Mod> ordered = new ArrayList<>(mods);
        ordered.sort(Comparator.comparing(mod -> mod.mod().id()));
        Map<String, Decision> byMixin = new LinkedHashMap<>();
        List<String> lines = new ArrayList<>();
        for (UmIr.Mod mod : ordered) {
            // 这一件的类集合（含嵌套 jar）按需算一次：插件可能住在嵌套 jar 里，只给顶层 jar URL 打不开；
            // 与装配期 InjectionWiring 用的是同一份 ArtifactSources.classesOf。
            Map<String, byte[]> artifactClasses = null;
            Map<String, byte[]> siblingClasses = Map.of();
            for (UmIr.MixinConfig config : mod.mixins()) {
                // 判据与装配层同相：装配层只在 config.pluginGated()（IR 的 plugin 字段）为真时才去问插件。
                // 拿更宽的判据（例如只看转换期的那条 ignoredKey）会得到「计划问了、注入没问」——
                // 两个判据分处两地时，多问一次和多问十次是一回事：集合从此对不上。
                if (!config.pluginGated()) {
                    continue;
                }
                if (artifactClasses == null) {
                    artifactClasses = ArtifactSources.classesOf(jarsByFileName, mod.artifact().fileName())
                            .orElse(Map.of());
                    // 同一外层 jar 里的兄弟嵌套 jar：只在插件装载期间可解析（JiJ 的各个内嵌模组共用一个
                    // 模组空间，插件基类常住在兄弟嵌套 jar 里——c2me 的 ModuleMixinPlugin）。
                    siblingClasses = ArtifactSources.outerJarClasses(jarsByFileName, mod.artifact().fileName());
                }
                evaluateConfig(mod, config, pluginClassOf(config), jarsByFileName, artifactClasses,
                        siblingClasses, byMixin, lines);
            }
        }
        return new Verdicts(byMixin, strict, lines);
    }

    private static void evaluateConfig(
            UmIr.Mod mod,
            UmIr.MixinConfig config,
            String pluginClass,
            Map<String, Path> jarsByFileName,
            Map<String, byte[]> artifactClasses,
            Map<String, byte[]> siblingClasses,
            Map<String, Decision> byMixin,
            List<String> lines) {
        String artifact = mod.artifact().fileName();
        // 制品路径缺席不是「没有插件」：那会让每个方法都长出一个静默分支。交给 openMissing，
        // 由它带码说出「插件类无从打开」，调用方按「判不了」处置。
        //
        // 路径用 {@link ArtifactSources#outerPath} 收敛复合名（{@code a.jar!/b.jar} → {@code a.jar}）：
        // 装配期（host/InjectionWiring）就是这么取的。此前这里直接 {@code Map.get(复合名)}，每一种合法
        // JiJ 的复合名都查不到路径，于是计划期判「插件无从打开」、装配期却打开了同一个插件——两边答案分叉。
        MixinPluginHost host = ArtifactSources.outerPath(jarsByFileName, artifact)
                .map(path -> MixinPluginHost.open(path, artifactClasses, siblingClasses, artifact, pluginClass))
                .orElseGet(() -> MixinPluginHost.openMissing(
                        artifact, pluginClass, "制品的顶层 jar 不在本次路径表里，插件类无从打开"));
        try {
            if (!host.available() || !host.onLoad(config.configId())) {
                record(byMixin, lines, mod, config, pluginClass, host.failureCode(), host.failureDetail(),
                        State.UNDECIDABLE);
                return;
            }
            for (UmIr.MixinClass mixin : config.mixins()) {
                record(byMixin, lines, mod, config, pluginClass, mixin, host);
            }
        } finally {
            host.close();
        }
    }

    /** 一条 mixin 的答案：逐目标问一遍，按上游语义折成三档。 */
    private static void record(
            Map<String, Decision> byMixin,
            List<String> lines,
            UmIr.Mod mod,
            UmIr.MixinConfig config,
            String pluginClass,
            UmIr.MixinClass mixin,
            MixinPluginHost host) {
        List<String> targets = targetsOf(mixin);
        List<String> vetoed = new ArrayList<>();
        for (String target : targets) {
            if (!host.shouldApplyMixin(target, mixin.className())) {
                vetoed.add(target);
            }
        }
        Decision decision;
        if (vetoed.isEmpty()) {
            decision = decision(mod, config, pluginClass, mixin.className(), State.ALLOWED, "-",
                    "插件对 " + targets.size() + " 个目标都返回 true，这条 mixin 应用", targets);
        } else if (vetoed.size() == targets.size()) {
            decision = decision(mod, config, pluginClass, mixin.className(), State.VETOED, "-",
                    "插件对全部 " + targets.size() + " 个目标返回 false：上游不应用这条 mixin，"
                            + "所以它既不进静态计划也不进注入", targets);
        } else {
            // 「只否决了一部分」在装配层同样是整条不应用：我们的注入单位是整类，做不到按目标拆。
            // 记 VETOED 而不是 ALLOWED，判据与装配层逐字一致——否则计划里留着一条注入、注入里没有它。
            decision = decision(mod, config, pluginClass, mixin.className(), State.VETOED,
                    MixinPluginHost.PARTIAL_TARGET_VETO,
                    "插件只否决了 " + vetoed.size() + "/" + targets.size() + " 个目标（" + String.join(",", vetoed)
                            + "）：注入单位是整类，做不到按目标拆，整条不应用（比上游少做，带码留痕）",
                    targets);
        }
        byMixin.put(decision.mixinInternalName(), decision);
        lines.add(decision.evidenceLine());
    }

    /** 「判不了」那一档：每条 mixin 一条记录，同一份配置共用一个失败码与证据。 */
    private static void record(
            Map<String, Decision> byMixin,
            List<String> lines,
            UmIr.Mod mod,
            UmIr.MixinConfig config,
            String pluginClass,
            String code,
            String detail,
            State state) {
        String reason = detail == null || detail.isBlank() ? "插件求值失败（宿主未给出证据）" : detail;
        for (UmIr.MixinClass mixin : config.mixins()) {
            Decision decision = decision(mod, config, pluginClass, mixin.className(), state,
                    code == null || code.isBlank() ? "-" : code,
                    "插件不可用或抛出，这条 mixin 判不了：默认宽容（应用）并留码，--strict 下不应用；证据：" + reason,
                    targetsOf(mixin));
            byMixin.put(decision.mixinInternalName(), decision);
            lines.add(decision.evidenceLine());
        }
    }

    private static Decision decision(
            UmIr.Mod mod,
            UmIr.MixinConfig config,
            String pluginClass,
            String mixinClass,
            State state,
            String code,
            String reason,
            List<String> targets) {
        return new Decision(
                mod.artifact().fileName(), config.configId(), pluginClass, mixinClass, state, code, reason, targets);
    }

    /**
     * 一份配置声明的插件类名；没声明返回 {@code null}。
     *
     * <p><b>两个来源、一条判据</b>：转换器把插件名同时写进 IR 字段（{@code UmIr.MixinConfig#plugin}）与一条
     * 转换期事实（{@code ignoredKeys} 里的 {@code mixinConfig.plugin (=类名) (条目)}）。字段优先，字段缺席时读
     * 那条事实——手工构造的 IR 与旧产物只有后一种。两处各写一份判据迟早会分叉，所以判据只有这一份：
     * 预检那边转发到这里，不另写。
     */
    public static String pluginClassOf(UmIr.MixinConfig config) {
        String declared = config.plugin();
        if (declared != null && !declared.isBlank()) {
            return declared;
        }
        for (String key : config.ignoredKeys()) {
            String prefix = "mixinConfig.plugin (=";
            if (key.startsWith(prefix)) {
                int end = key.indexOf(')', prefix.length());
                return end > prefix.length() ? key.substring(prefix.length(), end) : "";
            }
        }
        return null;
    }

    /** 这条 mixin 会落到哪几个目标类上：去重、保持声明顺序（与装配层同一份取法）。 */
    private static List<String> targetsOf(UmIr.MixinClass mixin) {
        List<String> targets = new ArrayList<>();
        for (UmIr.InjectionTarget target : mixin.injectionTargets()) {
            if (!targets.contains(target.targetClass())) {
                targets.add(target.targetClass());
            }
        }
        return List.copyOf(targets);
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " 不得为空：台账一行一条，缺字段就是静默少一行");
        }
    }
}
