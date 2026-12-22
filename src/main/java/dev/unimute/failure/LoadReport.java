package dev.unimute.failure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.time.Instant;

/**
 * 一次加载的**单一数据源**：加载了什么、哪一步没生效、为什么。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>注入的明细在注入层、注册与订阅的明细在宿主记录表、能力缺口在转换层——三处各算一份。
 * 于是「这个模组少了个功能」这件事，只有把三份报表对起来才看得见，而玩家不会去对。
 * 本类把它们收成一件制品一行，并统一从三个地方出口：启动摘要里的一节、游戏目录里的
 * {@code unimute-report.json}、Mods 屏（读同一份数据，不许自己再数一遍）。
 *
 * <h2>三条写死的判据</h2>
 *
 * <ol>
 *   <li><b>不聚合</b>：摘要逐条列，一条注入/一个注册项/一条缺口各占一行。合并成「3 条注入失败」
 *       读者就没法知道少了哪个功能。</li>
 *   <li><b>算不出来就写 UNKNOWN</b>：某个字段在某条路径上拿不到时，显式记 {@link StepStatus#UNKNOWN}
 *       并在 {@code detail} 里写为什么算不出来。**省略等于隐藏**，玩家会以为一切正常。</li>
 *   <li><b>没有观察到不等于生效</b>：一条记录都没有时结论是 {@link Verdict#UNKNOWN}，不是「完全生效」。
 *       这一点是真实的坑：计划模式不产出注入记录表，若把「零条记录」判成生效，报表会替我们撒谎。</li>
 * </ol>
 *
 * <p>本类刻意不 import 注入层、宿主层、转换层的类型：数据形状归 L1 定义，谁的明细由谁装配成
 * {@link Detail}。这样三个出口读的是同一个对象，而依赖方向不倒挂。
 */
public record LoadReport(
        List<Artifact> artifacts, Optional<NothingAssembled> nothingAssembled, List<Bundled> bundled) {

    /**
     * 一份只读的启动计数（给界面/启动器渲染用）：三个数的**唯一合成点**就是这里。
     *
     * @param loaded 进了运行期的件数 = {@code FULLY_EFFECTIVE} + {@code PARTIALLY_EFFECTIVE}
     * @param total  本次识别的全部件数（= {@code artifacts.size()}）
     * @param gaps   有缺口的件数 = {@code PARTIALLY_EFFECTIVE} 的件数
     */
    public record Summary(int loaded, int total, int gaps) {}

    /**
     * 三个数的只读取值。<b>{@code REFUSED} 不计入 {@code loaded}</b>——它没进运行期，
     * 把它算成「已加载」会让界面上的 {@code loaded/total} 与真实情况对不上，而那是玩家唯一能看见的一行。
     *
     * <p>为什么它必须在这里：`host/**` 只允许转发，不允许二次计算；三个数的合成点放在两处，
     * 迟早出现「界面数与报告数不一致」，而那时没人知道该信哪一个。
     */
    public Summary summary() {
        int full = 0;
        int partial = 0;
        for (Artifact artifact : artifacts) {
            Verdict verdict = artifact.verdict();
            if (verdict == Verdict.FULLY_EFFECTIVE) {
                full++;
            } else if (verdict == Verdict.PARTIALLY_EFFECTIVE) {
                partial++;
            }
        }
        return new Summary(full + partial, artifacts.size(), partial);
    }


    /**
     * 一次**没有装配出任何制品**的加载：不是「每一件都被拒」，而是「没有一件被交给加载器」。
     *
     * <p>为什么要单独一个状态、而不是拿空制品表表示：空制品表在报表里与「这次一件模组都没装」长得一模一样，
     * 而这两种结局的责任完全不同——前者要玩家看我们的错误码，后者是玩家自己没放模组。真实事故：
     * 一次死在 {@code HOST_LOADER_UNRESOLVED} 的启动，整批拒绝那一路给每一件都盖了
     * {@code Verdict.REFUSED}，于是「没跑起来」在报告里读成「每一件都被拒了」——项目明令禁止的那条。
     *
     * @param code   触发它的码（{@code HOST_LOADER_UNRESOLVED} 这类），不许为空
     * @param detail 人话原因：这一刻我们手上确定的事实
     */
    public record NothingAssembled(String code, String detail) {
        public NothingAssembled {
            if (code == null || code.isBlank()) {
                throw new IllegalArgumentException("没装配出制品也要写清触发它的码: code");
            }
            if (detail == null || detail.isBlank()) {
                throw new IllegalArgumentException("没装配出制品也要写清原因: detail");
            }
        }
    }

    public LoadReport {
        Objects.requireNonNull(nothingAssembled, "nothingAssembled");
        List<Artifact> sorted = new ArrayList<>(List.copyOf(Objects.requireNonNull(artifacts, "report.artifacts")));
        sorted.sort(Comparator.comparing(Artifact::name));
        Set<String> names = new LinkedHashSet<>();
        for (Artifact artifact : sorted) {
            if (!names.add(artifact.name())) {
                // 一行 = 一件**装载单元**（外层制品）。嵌套模块是随包依赖，必须折进夹带它的那一行
                // （{@code Kind.BUNDLED}）——「同一个嵌套库被两件外层各带一份」是玩家常态，不是冲突。
                throw new IllegalArgumentException("同一件制品在一份报表里只能出现一次: " + artifact.name()
                        + "（行名重复说明有装配点把「随包依赖」当成了独立制品行；"
                        + "两件外层夹带同一份嵌套模块时，它必须折进各自外层那一行并在这里写明来源）");
            }
        }
        artifacts = List.copyOf(sorted);
        List<Bundled> sortedBundled =
                new ArrayList<>(List.copyOf(Objects.requireNonNull(bundled, "report.bundled")));
        sortedBundled.sort(Comparator.comparing(Bundled::moduleId)
                .thenComparing(Bundled::version)
                .thenComparing(entry -> entry.carriers().get(0).origin()));
        for (Bundled entry : sortedBundled) {
            for (Bundled.Carrier carrier : entry.carriers()) {
                if (!names.contains(carrier.row())) {
                    throw new IllegalArgumentException("随包依赖挂在了一行不存在的制品上: " + entry.moduleId()
                            + "@" + entry.version() + " → " + carrier.row()
                            + "（report.bundled 的每一处来源都必须折进一件真实的外层制品行）");
                }
            }
        }
        bundled = List.copyOf(sortedBundled);
        if (nothingAssembled.isPresent() && !artifacts.isEmpty()) {
            // 「一件都没装配出来」与「有制品行」不可能同时成立：同时成立说明有调用点又把空集合摊成了每件一行。
            throw new IllegalArgumentException(
                    "报表自相矛盾：既说一件都没装配出来，又有 " + artifacts.size() + " 个制品行");
        }
    }

    /** 有制品行的报表、没有随包依赖来源（绝大多数出口与既有调用点）。 */
    public LoadReport(List<Artifact> artifacts) {
        this(artifacts, Optional.empty(), List.of());
    }

    /** 有制品行与随包依赖来源的报表。 */
    public LoadReport(List<Artifact> artifacts, Optional<NothingAssembled> nothingAssembled) {
        this(artifacts, nothingAssembled, List.of());
    }

    /** 本次有没有装配出任何制品：false 时 {@link #nothingAssembled()} 必须有原因，读的人不必猜。 */
    public boolean assembled() {
        return nothingAssembled.isEmpty();
    }

    /** 制品级结论：模组到底生效了多少。 */
    public enum Verdict {
        /** 声明的注入、注册、订阅全部生效，且没有缺口。 */
        FULLY_EFFECTIVE,
        /** 一部分生效、一部分没生效（带码拒绝或缺口）。**必须逐条列出差在哪**。 */
        PARTIALLY_EFFECTIVE,
        /** 一件都没生效：制品被拒绝加载，或声明的每一项都被拒绝。 */
        REFUSED,
        /** 没观察到任何记录，或记录不足以判定。不许当成生效。 */
        UNKNOWN
    }

    /**
     * 制品的来源加载器。**按来源格式作答**，不按运行时主导——Fabric 料答 Fabric，Forge 料答 Forge。
     */
    public enum Loader {
        FABRIC,
        FORGE,
        NEOFORGE,
        UNKNOWN
    }

    /** 明细的四种来源。 */
    public enum Kind {
        INJECTION,
        /**
         * 入口点这一维：模组声明的 {@code ModInitializer#onInitialize} 这类入口有没有真的被执行。
         *
         * <p>加它之前，一件「入口点跑成功、没有声明 mixin」的制品在报表里等于「算不清」——
         * 因为唯一的那一维（注入）是 {@link StepStatus#NOT_APPLICABLE}，聚合拿不到任何正例。
         * **把跑成功的一维漏出模型，就是在报表上抹掉自己的成绩，并把读者引向一个不存在的缺口。**
         */
        ENTRYPOINT,
        REGISTRATION,
        SUBSCRIPTION,
        GAP,
        /** 制品级的一条结论（如整体被拒绝的原因）。 */
        ARTIFACT,
        /**
         * 随包依赖（嵌套模块）的来源说明：这一行不是「制品」，只是「本制品夹带了它」。
         *
         * <p>存在的理由是实测踩出来的：两件 jar 各夹带同一份 {@code night-config} 时，装配层把它们
         * 当成两件制品各开一行、行名都是那个嵌套模块的 id，{@link LoadReport} 的不变式当场抛
         * {@code IllegalArgumentException}，整批 20 件一件都没出报表。玩家看到的是「加载器崩了」，
         * 而真相是我们把「随包依赖」当成了「制品」。**行 = 外层制品；它夹带的库是本行的来源说明。**
         */
        BUNDLED
    }

    /**
     * 单条明细的状态。
     *
     * <p>{@code APPLIED}/{@code REGISTERED}/{@code DISPATCHED} 是正例；{@code LOCATED} 表示解析到了目标
     * 却没落在字节码上（这正是玩家会少功能的状态）；{@code REFUSED}/{@code NOT_REGISTERED}/
     * {@code NOT_DISPATCHED}/{@code GAP} 是负例；{@code SKIPPED} 是有意跳过（目标由平台提供等），
     * 也必须留痕；{@code UNKNOWN} 是算不出来，理由写进 {@code detail}。
     */
    public enum StepStatus {
        APPLIED,
        LOCATED,
        REFUSED,
        SKIPPED,
        REGISTERED,
        NOT_REGISTERED,
        DISPATCHED,
        NOT_DISPATCHED,
        GAP,
        /**
         * 本来做了、后来被后续步骤覆盖：既不是拒绝，也不是缺口。
         *
         * <p>存在的理由是一个真实形态：同一方法上 A 的 {@code @Overwrite} 会把 B 已插入的回调整块换掉，
         * 而两条记录各记 {@code APPLIED}——不崩、静默少功能、记录表全绿。这一档必须是**独立值**：
         * 并进 {@code APPLIED} 就是替那份被覆盖的注入撒谎，并进拒绝又不是真的拒绝了。
         */
        SUPERSEDED,
        /**
         * 这件制品压根没有这一维：没有声明任何 mixin 配置的制品，注入那一栏就是「不适用」。
         *
         * <p>存在的理由是实测踩出来的：cloth_config 没有声明 mixin，记录表自然是空的，而空记录表原来只会落
         * {@link #UNKNOWN}——于是报表说「算不清」，真相是「这一维不存在」。**「没有」是正面事实，
         * 「算不清」是我们的视野问题**，两者混一个值，读报表的人就该去查一个根本不存在的缺口。
         */
        NOT_APPLICABLE,
        /**
         * 作为随包依赖随外层一起装进来了：<b>只说明来源，不参与「生效」判定</b>。
         *
         * <p>刻意<b>不是</b>正例：一件只夹带了两个库、自己没有 mixin/入口点的外层制品，若这一条算正例，
         * 结论会被推成 {@code FULLY_EFFECTIVE}——那是在没有观察到任何效果的情况下宣称「完全生效」，
         * 与「没有观察到不等于生效」正好相反。它也不是负例：随包装载本身不是缺口。
         */
        CARRIED,
        /**
         * 软依赖探测（UNIM-385）：模组只是问「某个外部东西在不在」，而它自己声明了可以不在。
         *
         * <p>既不是正例也不是负例：{@code @Pseudo} 指向没装的模组、{@code require=0} 零匹配被上游容许，
         * 这些情形<b>上游同样什么也不做</b>——我们没有放弃任何东西。把它算进 {@link #notEffective()}，
         * 一件只是探了一下别的模组的制品会被判「部分生效」（= 我方债），而它一切正常。
         * 「同一件制品里确实少了一处功能」那一档仍走 {@link #SKIPPED}。
         */
        SOFT_PROBE,
        UNKNOWN;

        public boolean positive() {
            return this == APPLIED || this == REGISTERED || this == DISPATCHED;
        }

        public boolean negative() {
            return this == REFUSED || this == NOT_REGISTERED || this == NOT_DISPATCHED || this == GAP;
        }

        /**
         * 这一处功能<b>没有落地</b>：{@code negative()} 之外还要算上「按上游宽容放行、但确实没生效」。
         *
         * <p>{@code SKIPPED} 单独成一支，因为它既不是拒绝（上游明说可以缺席）也不是生效：
         * 「零匹配但 `require=0` 不报错」的注入点，玩家少的是功能。把它漏在计数之外，就会出现
         * 「一条 APPLIED + 一条 SKIPPED」推出 `FULLY_EFFECTIVE`——启动摘要同时列着「我们放弃了这一处」，
         * 结论却说「全部生效」。那是把缺口算成 PASS，本仓库明确禁止的并轨。
         */
        public boolean notEffective() {
            return negative() || this == SKIPPED || this == SUPERSEDED;
        }
    }

    /**
     * 一条明细。
     *
     * @param kind    明细来源
     * @param subject 具体是哪个注入/哪个注册项/哪条缺口（人读得懂的写法）
     * @param status  状态；{@code UNKNOWN} 时必须由 {@code detail} 说明为什么算不出来
     * @param code    拒绝码或缺口码；正例与 {@code UNKNOWN} 时为 null
     * @param detail  人话理由；正例可以为 null，负例与 {@code UNKNOWN} 不许为 null
     */
    /**
     * 一件制品的身份三样：模组 id、版本、作者。
     *
     * <p><b>来源只有一个</b>：转换结果（UMIR 里已经有 id 与版本）。模组屏只读报告，不许自己再去 jar 里
     * 解析一遍——两处解析必然漂移，而且玩家看到的是屏幕，不是日志。
     *
     * <p>三种结局在数据里是三个值，不靠文字区分：
     * <ul>
     *   <li>解析成功：{@code modId} 来自制品声明；</li>
     *   <li><b>没有声明</b>：{@code authors} 为空列表（这是合法的「没写」），{@code modVersion} 为空串；</li>
     *   <li><b>声明了但读不懂</b>：写 {@code UNKNOWN}，并由 {@link #code()} 带出我们的码，不许静默当没有。</li>
     * </ul>
     */
    public record Identity(String modId, String modVersion, List<String> authors, String code) {

        /** 身份未知时模组屏显示的占位值：是一个明确的值，不是空白。 */
        public static final String UNKNOWN = "UNKNOWN";

        public Identity {
            Objects.requireNonNull(modId, "identity.modId");
            Objects.requireNonNull(modVersion, "identity.modVersion");
            authors = List.copyOf(Objects.requireNonNull(authors, "identity.authors"));
        }

        /** 还没接上身份的产出点用它：三样都标未知，并带上码，屏幕上不会看起来像「没有作者」。 */
        public static Identity unknown() {
            return new Identity(UNKNOWN, UNKNOWN, List.of(), CapabilityGapCodes.Code.MOD_IDENTITY_UNKNOWN.code());
        }

        /** 转换结果给的三样；作者可以为空（制品没写），id 与版本不许为空串——那说明调用方传错了。 */
        public static Identity of(String modId, String modVersion, List<String> authors) {
            requireText(modId, "identity.modId");
            Objects.requireNonNull(modVersion, "identity.modVersion");
            return new Identity(modId, modVersion, authors == null ? List.of() : authors, null);
        }

        /** 一行写法，供模组屏与验收脚本共用：{@code id=… version=… authors=a,b}。 */
        public String describe() {
            return "id=" + modId + " version=" + modVersion + " authors="
                    + (authors.isEmpty() ? "-" : String.join(",", authors));
        }
    }

    public record Detail(Kind kind, String subject, StepStatus status, String code, String detail) {

        /** 报表里「这条没有归因」的写法：是一个明确的值，不是空白、也不是猜一个。 */
        public static final String ATTRIBUTION_NONE = "none";

        public Detail {
            Objects.requireNonNull(kind, "detail.kind");
            requireText(subject, "detail.subject");
            Objects.requireNonNull(status, "detail.status");
            if (status.negative() || status == StepStatus.LOCATED || status == StepStatus.UNKNOWN) {
                requireText(detail, "detail.detail（" + status + " 必须写出理由，否则这一条无法解释给玩家）");
            }
            if (status.negative() && kind != Kind.GAP) {
                requireText(code, "detail.code（负例必须带码，否则报表按码聚合时它会落进「其它」）");
            }
        }

        /**
         * 这条明细**算谁的债**：与拒绝行、桶统计读的是同一张 {@link AttributionTable}。
         *
         * <p><b>为什么是算出来的、不是存下来的第二个字段</b>：归因已经在产出点由
         * {@link Refusals#capabilityGap} 按视野证据判过一次（视野不全时还会换成对侧码）。报表这里只需要
         * 把**同一个答案**印出来——存一份副本就有两个答案，而两份不一致时读报表的人无从知道该信谁。
         * {@link #toJson()} 印的就是这个方法的值，{@link #fromJson(String)} 再用它核对文件里那一格。
         *
         * <p>空只出现在两种诚实的情形上：码为 null（正例、{@code NOT_APPLICABLE}），或码没登记在归因表里
         * （记录表/事件码——它们不进债务统计）。这两种都印 {@code none}，不替它猜一档。
         */
        public Optional<AttributionTable.Debt> attribution() {
            return code == null ? Optional.empty() : AttributionTable.debtOfCode(code);
        }

        /** 报表与界面上印的那一格：{@code our_debt} / {@code mod_defect} / {@code mod_conflict} / {@code loader_defect}；没有归因时 {@code none}。 */
        public String attributionLabel() {
            return attribution().map(debt -> debt.name().toLowerCase(java.util.Locale.ROOT)).orElse(ATTRIBUTION_NONE);
        }
    }

    /**
     * 一件制品的一行。
     *
     * @param name         展示行名（默认是 mod id，撞名时附外层文件名；不要拿它当文件名解析）
     * @param loader       来源格式；判不出来时是 {@link Loader#UNKNOWN}，不许猜
     * @param verdict      制品级结论
     * @param details      逐条明细，按 {@code kind → subject → status → code} 固定排序
     * @param identity     模组 id / 版本 / 作者身份三栏
     * @param artifactFile 外层输入 jar 文件名（机器按文件聚合用；未知/未归属的旧调用为空串，绝不从 name 反推）
     */
    public record Artifact(String name, Loader loader, Verdict verdict, List<Detail> details, Identity identity,
                           String artifactFile) {

        /**
         * 老形态（没有身份三样与外层文件名）：身份与外层文件均记为未知。
         */
        public Artifact(String name, Loader loader, Verdict verdict, List<Detail> details) {
            this(name, loader, verdict, details, Identity.unknown(), "");
        }

        /** 老形态（只有身份三样）：外层输入文件未知，机器消费方必须按「未知文件」处理，不能拿 name 顶替。 */
        public Artifact(String name, Loader loader, Verdict verdict, List<Detail> details, Identity identity) {
            this(name, loader, verdict, details, identity, "");
        }

        private static final Comparator<Detail> ORDER = Comparator.comparing((Detail item) -> item.kind().name())
                .thenComparing(Detail::subject)
                .thenComparing(item -> item.status().name())
                .thenComparing(item -> item.code() == null ? "" : item.code());

        public Artifact {
            requireText(name, "artifact.name");
            Objects.requireNonNull(loader, "artifact.loader");
            Objects.requireNonNull(verdict, "artifact.verdict");
            Objects.requireNonNull(identity, "artifact.identity");
            artifactFile = artifactFile == null ? "" : artifactFile.strip();
            List<Detail> sorted = new ArrayList<>(List.copyOf(Objects.requireNonNull(details, "artifact.details")));
            sorted.sort(ORDER);
            details = List.copyOf(sorted);
            if (verdict == Verdict.UNKNOWN && details.stream().noneMatch(item -> item.status() == StepStatus.UNKNOWN)) {
                throw new IllegalArgumentException(
                        "artifact.verdict=UNKNOWN 必须在明细里写出为什么判定不了（" + name + "）：结论是算出来的，不是填的；"
                                + "该补的是一条 StepStatus.UNKNOWN 明细——产出侧见 host/LoadReportWriter 的装配点，"
                                + "那里才知道这一步为什么判不了");
            }
            if (verdict == Verdict.PARTIALLY_EFFECTIVE
                    && details.stream().noneMatch(item -> item.status().notEffective())
                    && details.stream().noneMatch(item -> item.status() == StepStatus.LOCATED)) {
                throw new IllegalArgumentException(
                        "artifact.verdict=PARTIALLY_EFFECTIVE 但没有一条没生效的明细（" + name + "）：部分生效必须能指出差在哪");
            }
            // 「完全生效」是最容易被换词绕过的那一格：把一条缺口明细改成 NOT_APPLICABLE，任何一件都能走到这里。
            // 所以它必须有构造要求：至少一条正例（观察到了生效），且没有任何负例/缺口/未知。
            if (verdict == Verdict.FULLY_EFFECTIVE) {
                long positive = details.stream().filter(item -> item.status().positive()).count();
                boolean anyNegative = details.stream()
                        .anyMatch(item -> item.status().notEffective() || item.status() == StepStatus.LOCATED
                                || item.status() == StepStatus.UNKNOWN);
                if (positive == 0 || anyNegative) {
                    throw new IllegalArgumentException("artifact.verdict=FULLY_EFFECTIVE 的构造条件不成立（" + name
                            + "）：必须至少有一条正例，且没有任何负例/缺口/未知（正例 " + positive
                            + "、存在负例或未知 " + anyNegative + "）；"
                            + "「一条都没观察到」或「带着缺口」都不是完全生效");
                }
            }
        }

        /**
         * 由明细推出结论。**全类只有这一个推导函数**，{@link #deriveDelivered} 也委托到这里。
         *
         * <p>判据（两条轴分开，缺一个就会把「压根没有这一维」写成「被拒绝」）：
         *
         * <ul>
         *   <li>没有明细 → {@code UNKNOWN}（我们什么都没观察到）；</li>
         *   <li>没有正例、也没有负例（明细只有 {@code NOT_APPLICABLE}/{@code CARRIED} 这类）→ {@code UNKNOWN}。
         *       **不许**推成 {@code REFUSED}：{@code REFUSED} 的含义是「没进运行期」，而一件只夹带库、
         *       或者压根没有 mixin 的件是**装进去了**的，它只是没有这一维可观察；</li>
         *   <li>{@code REFUSED} **必须有至少一条负例**（有反证才下拒绝）；</li>
         *   <li>有正例且有负例/未知 → {@code PARTIALLY_EFFECTIVE}；全正 → {@code FULLY_EFFECTIVE}。</li>
         * </ul>
         */
        public static Verdict deriveVerdict(List<Detail> details) {
            return derive(details, false);
        }

        /**
         * 唯一的推导实现。
         *
         * @param delivered 这一件是否已经交给运行期：**已交付的永不为 {@code REFUSED}**
         *                  （没进运行期才可能被拒；交出去了却没一条生效，那是「带着缺口在里面跑」）
         */
        private static Verdict derive(List<Detail> details, boolean delivered) {
            if (details.isEmpty()) {
                return Verdict.UNKNOWN;
            }
            long positive = details.stream().filter(item -> item.status().positive()).count();
            long negative = details.stream()
                    .filter(item -> item.status().notEffective() || item.status() == StepStatus.LOCATED)
                    .count();
            long unknown = details.stream().filter(item -> item.status() == StepStatus.UNKNOWN).count();
            if (positive == 0 && negative == 0) {
                // 只有「不适用」「随包装载」「未知」这几种：没有正例也没有反证 ⇒ 算不清，不是拒绝。
                return Verdict.UNKNOWN;
            }
            if (positive == 0) {
                return delivered ? Verdict.PARTIALLY_EFFECTIVE : Verdict.REFUSED;
            }
            if (negative > 0 || unknown > 0) {
                return Verdict.PARTIALLY_EFFECTIVE;
            }
            return Verdict.FULLY_EFFECTIVE;
        }

        /**
         * <b>已经进运行期</b>的制品的结论：这里不可能出现 {@link Verdict#REFUSED}。
         *
         * <p>与 {@link #deriveVerdict} 的分工是「这一件有没有交给加载器」这个事实：没交出去的才可能
         * 是 {@code REFUSED}；交给了加载器的，一条都没生效只能说明「带着缺口在里面跑」——
         * 按两条轴的口径那是 {@link Verdict#PARTIALLY_EFFECTIVE}（进了运行期、有缺口），不是
         * {@code UNKNOWN}。原先这里由调用方把 {@code REFUSED} 折成 {@code UNKNOWN}，代价是实测里
         * cloth_config 那种「入口点因缺垫片失败、游戏继续」被报表说成「算不清」——**它算得清，是我们记错轴了**。
         */
        public static Verdict deriveDelivered(List<Detail> details) {
            return derive(details, true);
        }

        /** 用一条 UNKNOWN 明细交代「为什么这一件没有结论」。 */
        public static Artifact unknown(String name, Loader loader, String why) {
            return new Artifact(
                    name,
                    loader,
                    Verdict.UNKNOWN,
                    List.of(new Detail(Kind.ARTIFACT, name, StepStatus.UNKNOWN, null, why)));
        }
    }

    /**
     * 一件**随包依赖**（嵌套模块）的来源说明：它由哪几件外层制品夹带、折进了哪一行。
     *
     * <h2>为什么它是一等数据，而不是塞进某条明细的正文</h2>
     *
     * <p>玩家排查时要回答的问题只有一个：「这两件 jar 是不是都带了同一个库」。
     * 若只把这句话写进某一行的 {@code detail} 字符串，它就只能靠人肉读文字去找，报表的读者
     * （Mods 屏、验收脚本）拿不到它。所以来源单独成一栏，键是 (modId, 版本)，值是一组载体：
     * 每件载体写明外层制品文件名、容器内路径、以及折进了哪一行。
     *
     * <p><b>按 (id, 版本) 归组</b>：同一个库被两件外层夹带时版本可能不同（3.6.4 与 3.6.6），
     * 那是两条不同的来源事实，并成一条会让读者以为「它们带的是同一份」。
     * 同一组的载体数 {@code >1} 才叫「同一份被多件夹带」，{@link #shared()} 就是这个判断。
     *
     * @param moduleId 嵌套模块自己声明的 mod id
     * @param version  嵌套模块自己声明的版本
     * @param carriers 夹带它的外层来源，按 {@code origin} 定序
     */
    public record Bundled(String moduleId, String version, List<Carrier> carriers) {

        /**
         * 一处夹带来源。
         *
         * @param artifact 外层制品文件名（不是行名：行名是模组 id）
         * @param origin   容器内位置，{@code 外层制品!/一层!/二层}
         * @param row      这份载荷折进的报表行（外层制品那一行的 {@code name}）
         */
        public record Carrier(String artifact, String origin, String row) {

            public Carrier {
                requireText(artifact, "bundled.carrier.artifact");
                requireText(origin, "bundled.carrier.origin");
                requireText(row, "bundled.carrier.row");
            }
        }

        public Bundled {
            requireText(moduleId, "bundled.moduleId");
            Objects.requireNonNull(version, "bundled.version");
            List<Carrier> sorted = new ArrayList<>(List.copyOf(Objects.requireNonNull(carriers, "bundled.carriers")));
            sorted.sort(Comparator.comparing(Carrier::origin));
            if (sorted.isEmpty()) {
                throw new IllegalArgumentException(
                        "随包依赖必须写出它由哪件外层夹带: " + moduleId + "（没有来源就不该出现在这一栏）");
            }
            carriers = List.copyOf(sorted);
        }

        /** 同一份（id 与版本都相同）被两件以上外层夹带：这正是玩家排查时要看见的那条信息。 */
        public boolean shared() {
            return carriers.size() > 1;
        }

        /** 一行写法，供启动摘要与验收脚本：{@code night-config@3.6.6 ← a.jar!/x.jar, b.jar!/y.jar}。 */
        public String line() {
            List<String> origins = new ArrayList<>();
            for (Carrier carrier : carriers) {
                origins.add(carrier.origin());
            }
            return moduleId + "@" + version + " ← " + String.join(", ", origins);
        }
    }

    public static LoadReport empty() {
        return new LoadReport(List.of());
    }

    public boolean isEmpty() {
        return artifacts.isEmpty();
    }

    /**
     * 出口一：启动摘要里「本次加载我们放弃了什么」那一节。
     *
     * <p>逐行不聚合，且**只列没生效的**——把生效的也列出来会把真正要看的东西埋掉。
     * 一件制品哪怕全部生效，也仍然占一行结论行：玩家要知道它被算了进去，而不是被静默跳过。
     */
    public List<String> abandonedLines() {
        List<String> lines = new ArrayList<>();
        for (Artifact artifact : artifacts) {
            List<Detail> losses = artifact.details().stream()
                    .filter(item -> item.status().negative()
                            || item.status() == StepStatus.LOCATED
                            || item.status() == StepStatus.SKIPPED
                            || item.status() == StepStatus.SUPERSEDED
                            || item.status() == StepStatus.UNKNOWN)
                    .toList();
            if (losses.isEmpty()) {
                lines.add(artifact.name() + "（" + artifact.loader() + "）：全部生效，没有放弃任何东西");
                continue;
            }
            for (Detail loss : losses) {
                StringBuilder line = new StringBuilder();
                line.append(artifact.name())
                        .append("（")
                        .append(artifact.loader())
                        .append("）：")
                        .append(kindLabel(loss.kind()))
                        .append(' ')
                        .append(loss.subject())
                        .append(" → ")
                        .append(statusLabel(loss.status()));
                if (loss.code() != null) {
                    line.append(" [").append(loss.code()).append(']');
                }
                if (loss.detail() != null) {
                    line.append("：").append(loss.detail());
                }
                lines.add(line.toString());
            }
        }
        return List.copyOf(lines);
    }

    private static String kindLabel(Kind kind) {
        return switch (kind) {
            case INJECTION -> "注入";
            case ENTRYPOINT -> "入口点";
            case REGISTRATION -> "注册";
            case SUBSCRIPTION -> "订阅";
            case GAP -> "能力缺口";
            case ARTIFACT -> "制品";
            case BUNDLED -> "随包依赖";
        };
    }

    private static String statusLabel(StepStatus status) {
        return switch (status) {
            case APPLIED -> "已生效";
            case LOCATED -> "定位到但没落到字节码";
            case REFUSED -> "被拒绝";
            case SKIPPED -> "有意跳过";
            case REGISTERED -> "已进注册表";
            case NOT_REGISTERED -> "没进注册表";
            case DISPATCHED -> "已派发";
            case NOT_DISPATCHED -> "没派发";
            case GAP -> "缺口";
            case SUPERSEDED -> "被后续步骤覆盖（本来做了，没留下效果）";
            case NOT_APPLICABLE -> "不适用（这件制品没有这一维）";
            case CARRIED -> "随包依赖（不单独占制品行）";
            case SOFT_PROBE -> "软依赖探测（探不到，什么都没放弃）";
            case UNKNOWN -> "算不出来";
        };
    }

    /** 各结论的件数，供摘要表头与 Mods 屏顶部使用；键按枚举顺序固定。 */
    public Map<Verdict, Integer> verdictCounts() {
        Map<Verdict, Integer> counts = new LinkedHashMap<>();
        for (Verdict verdict : Verdict.values()) {
            counts.put(verdict, 0);
        }
        for (Artifact artifact : artifacts) {
            counts.merge(artifact.verdict(), 1, Integer::sum);
        }
        return counts;
    }

    /**
     * 一个**身份**（模组 id、外层制品文件名、行名）能落到哪几行。
     *
     * <p>存在的理由：报表的行是外层制品，而拒绝记录、缺口、绑定失败点名的都是模组 id——包括那些
     * 折进外层行的随包依赖。没有这张索引，一条针对嵌套模块的拒绝会在报表上找不到行，
     * 然后被记成「未归属」，等于把这条事实丢在日志里。一处身份可能落到多行（同一份库被两件外层夹带），
     * 所以值是一组行名，不是一个：只挂一行等于替另一件夹带者隐去责任。
     *
     * <p>行名本身也在这张表里（值为它自己），调用方不必分两套查法。
     */
    public Map<String, List<String>> rowsByIdentity() {
        Map<String, List<String>> index = new LinkedHashMap<>();
        for (Artifact artifact : artifacts) {
            add(index, artifact.name(), artifact.name());
        }
        for (Bundled entry : bundled) {
            for (Bundled.Carrier carrier : entry.carriers()) {
                add(index, entry.moduleId(), carrier.row());
                add(index, carrier.artifact(), carrier.row());
            }
        }
        Map<String, List<String>> frozen = new LinkedHashMap<>();
        index.forEach((identity, rows) -> frozen.put(identity, List.copyOf(rows)));
        return Map.copyOf(frozen);
    }

    private static void add(Map<String, List<String>> index, String identity, String row) {
        List<String> rows = index.computeIfAbsent(identity, unused -> new ArrayList<>());
        if (!rows.contains(row)) {
            rows.add(row);
        }
    }

    /** 逐码计数，供「缺口是债」那一栏：键按字典序固定。 */
    public Map<String, Integer> codeCounts() {
        Map<String, Integer> counts = new TreeMap<>();
        for (Artifact artifact : artifacts) {
            for (Detail detail : artifact.details()) {
                if (detail.code() != null) {
                    counts.merge(detail.code(), 1, Integer::sum);
                }
            }
        }
        return counts;
    }

    /**
     * 报告里「这一次运行」的标识：{@code run.pid} + {@code run.jvmStartedAtMillis}。
     *
     * <p><b>为什么不用文件的修改时间。</b>「盘上这份报告是不是本次写的」曾经按 {@code mtime >= 启动时刻} 判，
     * 实测四次启动里三次读到上一轮的逐件状态——只要有任何一步在本次启动之后碰过那个文件（复制夹具、
     * 打包脚本、同步盘），判据就翻成「本轮」。那是「文件存在就当本轮」的变体：**它答的是「文件新不新」，
     * 而问题问的是「谁写的」**。写方与读方同在一个启动进程里，所以进程身份（pid + JVM 启动时刻）
     * 是这个问题唯一确切的答案，且不需要两边约定任何东西。
     *
     * <p>pid 会被系统复用，所以两个字段一起比：同一个 pid 还要同一次 JVM 启动。
     */
    public static void putRunIdentity(ObjectNode root) {
        ObjectNode run = root.putObject("run");
        run.put("pid", ProcessHandle.current().pid());
        run.put("jvmStartedAtMillis", jvmStartedAtMillis());
    }

    /** 这份报告的 {@code run} 是不是当前这个进程写的；没有 {@code run} 字段一律不是。 */
    public static boolean writtenByThisRun(com.fasterxml.jackson.databind.JsonNode root) {
        var run = root.path("run");
        return run.path("pid").asLong(-1L) == ProcessHandle.current().pid()
                && run.path("jvmStartedAtMillis").asLong(-1L) == jvmStartedAtMillis();
    }

    private static long jvmStartedAtMillis() {
        return ProcessHandle.current().info().startInstant().map(Instant::toEpochMilli).orElse(-1L);
    }

    /** 出口二的数据形状：{@code unimute-report.json} 的内容。 */
    public ObjectNode toJson() {
        ObjectMapper mapper = new ObjectMapper();
        ObjectNode root = mapper.createObjectNode();
        root.put("reportVersion", 1);
        putRunIdentity(root);
        nothingAssembled.ifPresent(state -> {
            ObjectNode node = root.putObject("nothingAssembled");
            node.put("code", state.code());
            node.put("detail", state.detail());
        });
        ObjectNode counts = root.putObject("verdictCounts");
        verdictCounts().forEach((verdict, count) -> counts.put(verdict.name(), count));
        ObjectNode codes = root.putObject("codeCounts");
        codeCounts().forEach(codes::put);
        ArrayNode array = root.putArray("artifacts");
        for (Artifact artifact : artifacts) {
            ObjectNode node = array.addObject();
            node.put("name", artifact.name());
            node.put("loader", artifact.loader().name());
            node.put("verdict", artifact.verdict().name());
            node.put("modId", artifact.identity().modId());
            node.put("modVersion", artifact.identity().modVersion());
            ArrayNode authors = node.putArray("authors");
            artifact.identity().authors().forEach(authors::add);
            putOptional(node, "identityCode", artifact.identity().code());
            ArrayNode details = node.putArray("details");
            for (Detail detail : artifact.details()) {
                ObjectNode item = details.addObject();
                item.put("kind", detail.kind().name());
                item.put("subject", detail.subject());
                item.put("status", detail.status().name());
                putOptional(item, "code", detail.code());
                // 归因是**可见字段**：读报表的人不必回查归因表就能知道这条算谁的债，
                // 而「视野不全时不许判模组」这条判据的后果也就在这一格上现形（同一码换成对侧码 ⇒ our_debt）。
                item.put("attribution", detail.attributionLabel());
                putOptional(item, "detail", detail.detail());
            }
        }
        // 随包依赖单独一栏：这是「哪几件外层夹带了同一份嵌套模块」唯一可查的地方。
        // 空数组 = 本次没有任何夹带；整栏缺席 = 这份报表不是本版写的。两者必须分得开。
        ArrayNode bundledNode = root.putArray("bundled");
        for (Bundled entry : bundled) {
            ObjectNode node = bundledNode.addObject();
            node.put("moduleId", entry.moduleId());
            node.put("version", entry.version());
            node.put("shared", entry.shared());
            ArrayNode carriers = node.putArray("carriers");
            for (Bundled.Carrier carrier : entry.carriers()) {
                ObjectNode item = carriers.addObject();
                item.put("artifact", carrier.artifact());
                item.put("origin", carrier.origin());
                item.put("row", carrier.row());
            }
        }
        return root;
    }

    /**
     * 回读时核对文件里那一格归因与我们**现在**算出来的是同一份。
     *
     * <p>为什么回读要核而不是照抄：照抄等于让文件自己给自己作证，而「盘上这份是谁写的、按哪张表算的」
     * 正是上一次启动可能留下的东西。核过之后，两份不一致只有两种来路——归因表改过、或这不是本版写的报表
     * ——两种都必须当场说清，不许挑一个继续渲染。
     *
     * <p>老报表没有这一格时按现在算的那份呈现（不发明值、也不补一档）。
     */
    private static void verifyAttribution(com.fasterxml.jackson.databind.JsonNode item, Detail detail) {
        com.fasterxml.jackson.databind.JsonNode recorded = item.path("attribution");
        if (!recorded.isTextual()) {
            return;
        }
        String computed = detail.attributionLabel();
        if (!recorded.asText().equals(computed)) {
            throw new IllegalStateException("报表里的归因与归因表算出来的不是同一份：文件写 "
                    + recorded.asText() + "，现在算 " + computed + "（码 " + detail.code()
                    + "）。两份答案并存时读报表的人不知道该信谁——要么归因表改过，要么这份报表不是本版写的");
        }
    }

    private static void putOptional(ObjectNode node, String field, String value) {
        if (value == null) {
            node.putNull(field);
        } else {
            node.put(field, value);
        }
    }

    /** 把一份 JSON 解析回模型，供 Mods 屏与验收脚本共用同一套读法。 */
    public static LoadReport fromJson(String json) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        var root = mapper.readTree(json);
        List<Artifact> artifacts = new ArrayList<>();
        for (var node : root.path("artifacts")) {
            List<Detail> details = new ArrayList<>();
            for (var item : node.path("details")) {
                Detail detail = new Detail(
                        Kind.valueOf(item.path("kind").asText()),
                        item.path("subject").asText(),
                        StepStatus.valueOf(item.path("status").asText()),
                        item.path("code").isNull() || item.path("code").isMissingNode()
                                ? null
                                : item.path("code").asText(),
                        item.path("detail").isNull() ? null : item.path("detail").asText());
                verifyAttribution(item, detail);
                details.add(detail);
            }
            List<String> authors = new ArrayList<>();
            for (var author : node.path("authors")) {
                authors.add(author.asText());
            }
            artifacts.add(new Artifact(
                    node.path("name").asText(),
                    Loader.valueOf(node.path("loader").asText()),
                    Verdict.valueOf(node.path("verdict").asText()),
                    details,
                    new Identity(
                            node.path("modId").asText(Identity.UNKNOWN),
                            node.path("modVersion").asText(Identity.UNKNOWN),
                            authors,
                            node.path("identityCode").isNull() || node.path("identityCode").isMissingNode()
                                    ? null
                                    : node.path("identityCode").asText())));
        }
        List<Bundled> bundled = new ArrayList<>();
        for (var node : root.path("bundled")) {
            List<Bundled.Carrier> carriers = new ArrayList<>();
            for (var carrier : node.path("carriers")) {
                carriers.add(new Bundled.Carrier(
                        carrier.path("artifact").asText(),
                        carrier.path("origin").asText(),
                        carrier.path("row").asText()));
            }
            bundled.add(new Bundled(
                    node.path("moduleId").asText(), node.path("version").asText(), carriers));
        }
        var state = root.path("nothingAssembled");
        java.util.Optional<NothingAssembled> nothing = state.isObject()
                ? java.util.Optional.of(new NothingAssembled(
                        state.path("code").asText(), state.path("detail").asText()))
                : java.util.Optional.empty();
        return new LoadReport(artifacts, nothing, bundled);
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " 不能为空：报表里省掉的字段等于隐藏");
        }
    }
}
