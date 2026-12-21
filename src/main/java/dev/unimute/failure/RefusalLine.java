package dev.unimute.failure;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 把一条拒绝/缺口渲染成**四段齐全**的对外文本：归属、人话、证据、指路。
 *
 * <p>为什么要有这个类：今天同一件事有四个输出面（逐件判决行、启动摘要、模组屏、报告 JSON），
 * 每个面自己拼字符串，于是逐件判决行丢了 {@code clause}/{@code subject}、模组屏把码印在玩家脸前、
 * 报告里没有人话。**四段只在格式化器里拼一次**，四个面都调它，形状就不可能再分叉。
 *
 * <p>逐件判决行、记录行这类**机器字段行**同样只在这里拼：{@link #head} 出行头、{@link #fields()} 出字段，
 * 各处不再自己写 {@code "clause=" + …}，否则同一个字段在不同面上顺序不同，下游切串就静默读错栏。
 *
 * <p>人话与指路由 {@link CodeLabels} 提供，证据由产出点提供，<b>归属由产出点算出的
 * {@link FailureClassifier#ownerOf(Attribution)} 给出</b>——码表里那一栏只做交叉校验（见
 * {@link CodeLabels#require(String, Attribution)}），不许拿它当真：同一个码在两档之间落时，
 * 只有产出点知道是哪一档。
 * 缺任何一段都抛——与 {@link LoadRefusal} 构造即校验同一口径：<b>缺段不是降级，是记录错了</b>。
 *
 * <p>校验的不是措辞好坏，而是「读的人能不能据此行动」：
 *
 * <ul>
 *   <li>人话不许出现码、类名、{@code null} 或「未知」——那些词对玩家没有信息；</li>
 *   <li>证据必须带一处「我们查过什么」（索引 / sha / 覆盖 / 条目 / 查过），因为「没找到」
 *       本身不是证据，找过才是；</li>
 *   <li>指路按归属有固定形状：加载器自己的问题带台账编号且明说模组作者无需改动；模组缺陷必须点出要改的声明；
 *       冲突必须点出两边；环境必须点出装/升级/对齐哪一个。</li>
 * </ul>
 */
public final class RefusalLine {

    /** 证据的最小长度：与 {@link LoadRefusal} 的「理由不得空泛」同一口径（中文一字算一字）。 */
    public static final int MIN_EVIDENCE_LENGTH = 16;

    /** 证据里必须出现其一：证明我们这一侧真的去查了，而不是「没找到就算了」。 */
    private static final List<String> PROVENANCE_TOKENS =
            List.of("索引", "sha", "SHA", "provenance", "查过", "覆盖", "条目", "候选");

    private RefusalLine() {}

    /**
     * 一条要渲染的记录。字段与 {@link LoadRefusal} 对齐，外加两段由产出点负责的文本。
     *
     * @param machinePrefix 机器前缀，例如 {@code REFUSED create-1.20.1-0.5.1.f.jar}（脚本按它判）
     * @param code          稳定码名，必须已在 {@link CodeLabels} 登记
     * @param clause        条款号；环境类与事件类写 {@code "-"}
     * @param subject       受影响对象：{@code 类#成员} 或模组 id
     * @param evidence      证据原文：符号、查过的表、sha/覆盖、条数
     * @param fix          指路原文；形状由归属决定，见类注释
     */
    public record Record(
            String machinePrefix, String code, String clause, String subject, String evidence, String fix) {
        public Record {
            requireText(machinePrefix, "record.machinePrefix");
            requireText(code, "record.code");
            requireText(clause, "record.clause");
            requireText(subject, "record.subject");
            requireText(evidence, "record.evidence");
            requireText(fix, "record.fix");
        }
    }

    /**
     * 渲染四段文本（多行，一行一段）。
     *
     * <p>归属只来自 {@code attribution}：{@link CodeLabels#require(String, Attribution)} 取标签并核对
     * 表里那一栏（不一致直接抛），分区名与指路形状都按算出来的那一档走。
     *
     * @throws IllegalArgumentException 缺段、人话里带码、证据里没有「查过什么」、指路形状与归属不符、
     *                                  产出点漏传 attribution、码表归属与产出点不一致
     */
    public static String format(Record record, Attribution attribution) {
        CodeLabels.Label label = CodeLabels.require(record.code(), attribution);
        CodeLabels.Owner owner = FailureClassifier.ownerOf(attribution)
                .orElseThrow(() -> new IllegalStateException(
                        "码 " + record.code() + " 的归属折法自相矛盾：require 刚判过它算得出来"));
        CodeLabels.requireSpeakable(label.player(), record.code());
        requireEvidence(record.evidence(), record.code());
        requireFixShape(owner, record.fix(), record.code());

        StringBuilder text = new StringBuilder(record.machinePrefix());
        text.append(System.lineSeparator())
                .append("  code=")
                .append(owner.name())
                .append('/')
                .append(record.code())
                .append(" clause=")
                .append(record.clause())
                .append(" subject=")
                .append(record.subject())
                .append(System.lineSeparator())
                .append("  玩家: ")
                .append(label.player())
                .append(System.lineSeparator())
                .append("  证据: ")
                .append(record.evidence())
                .append(System.lineSeparator())
                .append("  指路: ")
                .append(record.fix());
        return text.toString();
    }

    /**
     * 一行机器字段的唯一拼装处：{@code code=… clause=… subject=… reason=… detail=…}。
     *
     * <p>逐条拒绝明细请走 {@link #refusal}（它把 {@code clause}/{@code reason} 按码填好）；本方法留给
     * 那些只借这一行形状的调用点（台账行、报告明细格）。
     *
     * <p>为什么是一个可链式构建的对象，而不是若干个重载：四个输出面手里的字段各不相同——逐件判决行只有码与理由、
     * 裁决观察行多一个 {@code reason}、报表摘要只要条款与对象。按组合数写重载会越写越多，而**字段顺序**一旦
     * 在每个调用点各写一次，下游按 {@code clause=} 切串的脚本就会静默拿到错的那一栏。这里把顺序定死，
     * 手里有哪段就印哪段，没有的不印。
     */
    public static Fields fields() {
        return new Fields();
    }

    /**
     * 按码取一份<b>已填好码属性</b>的字段行：{@code code=} 必在，{@code clause=} 与 {@code reason=} 跟着码走。
     *
     * <p>三格的关系写死在这里，是因为它们只有一个来源：{@link CodeLabels}。此前的形态是调用点各自去查
     * 码表，于是「宿主那一侧记得填、引导链那一侧忘了填」——同一条拒绝在两个面上一个有 {@code reason=}
     * 一个没有，而两处都以为自己是对的。
     *
     * <p>本方法只按码填 {@code clause=} 与 {@code reason=}；码不在 {@link CodeLabels} 里时两格都不填。
     * 逐条拒绝明细请走 {@link #refusal}：它会在缺条款时补 {@code clause=-}，并按契约 §3.1 把
     * {@code reason=} 留成「整格不出现」——{@code reason} 是码的属性，码没登记文案，加载器就说不出该对
     * 玩家说什么，此时唯一的诚实形状是「这一段没有」（不印空值、不编「未知」）。
     * 而「有产出点却没有文案」本身是缺陷：{@code CodeLabelCoverageTest} 会点名。
     *
     * @param code 稳定码名
     */
    public static Fields fieldsFor(String code) {
        Fields fields = new Fields().code(code);
        Optional<CodeLabels.Label> label = CodeLabels.of(code);
        if (label.isPresent()) {
            fields.clause(label.get().clause());
            fields.reason(label.get().player());
        }
        return fields;
    }

    /**
     * 行头：{@code 桶/码}。
     *
     * <p>桶名不许在这里推导——它由 {@link RefusalTally#bucketOf} 唯一决定（见 {@link LoadRefusal#toString}）。
     * 这里只负责形状。
     */
    public static String head(String bucketOrOwner, String code) {
        return requireText(bucketOrOwner, "head.owner") + "/" + requireText(code, "head.code");
    }

    /**
     * 一条逐条拒绝明细的**唯一**形态（契约 §3.1）：
     * {@code refusal <桶>/<码> code=<码> clause=<CLS-0NN|-> subject=… reason=<一句话> detail=<证据>}。
     *
     * <p>为什么要收成一个入口：此前这条行有三套形态——宿主面是 {@code 桶/码 clause subject detail}（没有
     * {@code code=}、没有 {@code reason=}）、{@code --strict} 是 {@code STRICT/码 subject detail}（没有
     * {@code clause=}）、{@code --plan-only} 又是 {@code code clause subject}。读的人按其中一套写解析，
     * 另外两套就静默读成空；而闸门把这三套各自钉成期望值，等于把「判据改成迎合代码」写进了用例。
     *
     * <p>{@code clause} 与 {@code reason} **不是**调用方的自由文本：它们是码的属性，只由
     * {@link CodeLabels} 给出（见 {@link #fieldsFor(String)}）。码没登记条款时这一格写 {@code -}
     * ——**缺席会被读成「这一行不是拒绝行」**，所以它不许消失；码没登记文案时 {@code reason} 整格不印。
     * 调用方在这里只需要知道三件事：这一行由谁打出、码是什么、受影响对象与证据是什么。
     *
     * @param owner   这一行由谁打出（统计桶名 {@code MOD_DEFECT} … 或 {@code BOOT}/{@code STRICT} 这类入口名）
     * @param code    稳定码名，必须与 {@link CodeLabels} 的键逐字一致
     * @param subject 受影响对象：{@code 类#成员}、模组 id 或加载器组件名
     * @param detail  证据原文：符号、查过的表、sha/覆盖、条数
     */
    public static String refusal(String owner, String code, String subject, String detail) {
        Fields fields = fieldsFor(code);
        if (CodeLabels.of(code).isEmpty()) {
            // 码没登记就没有条款可引，但这一格**不许缺席**：缺席的 clause= 会被下游读成「这一行不是拒绝行」。
            fields = fields.clause("-");
        }
        return "refusal " + head(owner, code) + " " + fields.subject(subject).detail(detail).render();
    }

    /** 见 {@link #fields()}。 */
    public static final class Fields {

        private Optional<String> code = Optional.empty();
        private Optional<String> clause = Optional.empty();
        private Optional<String> subject = Optional.empty();
        private Optional<String> family = Optional.empty();
        private Optional<String> reason = Optional.empty();
        private Optional<String> detail = Optional.empty();

        private Fields() {}

        public Fields code(String value) {
            this.code = Optional.of(requireText(value, "fields.code"));
            return this;
        }

        public Fields clause(String value) {
            this.clause = Optional.of(requireText(value, "fields.clause"));
            return this;
        }

        public Fields subject(String value) {
            this.subject = Optional.of(requireText(value, "fields.subject"));
            return this;
        }

        /**
         * 缺口族：这笔债归哪一栏修。只有能力缺口码有这一格，抄的不是码表里的另一份名单——
         * 值由 {@link CapabilityGapCodes#familyOf(String)} 给，产出点只管印。
         */
        public Fields family(String value) {
            this.family = Optional.of(requireText(value, "fields.family"));
            return this;
        }

        public Fields reason(String value) {
            this.reason = Optional.of(requireText(value, "fields.reason"));
            return this;
        }

        public Fields detail(String value) {
            this.detail = Optional.of(requireText(value, "fields.detail"));
            return this;
        }

        /** 按固定顺序拼成一行；一段都没有是记录错误（空行与「没有拒绝」在报表里长得一样）。 */
        public String render() {
            String joined = Stream.of(
                            code.map(value -> "code=" + value),
                            clause.map(value -> "clause=" + value),
                            subject.map(value -> "subject=" + value),
                            family.map(value -> "family=" + value),
                            reason.map(value -> "reason=" + value),
                            detail.map(value -> "detail=" + value))
                    .flatMap(Optional::stream)
                    .collect(Collectors.joining(" "));
            if (joined.isEmpty()) {
                throw new IllegalStateException("拒绝/台账行一段都没给：空行在报表里与「没有拒绝」长得一样");
            }
            return joined;
        }
    }

    /** 证据必须能让人独立复核：够长、带符号、带一处「我们查过什么」。 */
    private static void requireEvidence(String evidence, String code) {
        if (evidence.length() < MIN_EVIDENCE_LENGTH) {
            throw new IllegalArgumentException("证据过短，等于没有证据（需 ≥ " + MIN_EVIDENCE_LENGTH + " 字）: " + code);
        }
        boolean hasProvenance = PROVENANCE_TOKENS.stream().anyMatch(evidence::contains);
        if (!hasProvenance) {
            throw new IllegalArgumentException(
                    "证据里没有「加载器查过什么」（索引/sha/覆盖/条目/查过/候选）：「没找到」不是证据: " + code);
        }
    }

    /** 指路按归属有固定形状：写错归属的指路，读者会照着错的方向修。 */
    private static void requireFixShape(CodeLabels.Owner owner, String fix, String code) {
        switch (owner) {
            case LOADER_DEBT -> {
                requireContains(fix, "debt=", code, "加载器侧缺口的指路必须带台账编号");
                requireContains(fix, "无需改动", code, "加载器侧缺口必须明说模组作者无需改动");
            }
            case MOD_DEFECT -> requireAnyOf(fix, List.of("改", "删掉", "补一份", "换成"), code,
                    "模组缺陷必须点出作者要改哪一处");
            case MOD_CONFLICT -> requireAnyOf(fix, List.of("去掉", "换成", "保留"), code,
                    "冲突必须点出玩家该去掉或换成哪一个");
            case ENVIRONMENT -> requireAnyOf(fix, List.of("装", "升级", "对齐", "调大"), code,
                    "环境类必须点出装/升级/对齐哪一个");
            case LOADER_DEFECT -> {
                requireContains(fix, "无需改动", code, "加载器侧缺陷必须明说模组作者无需改动");
                requireContains(fix, "报告", code, "加载器侧缺陷必须告诉玩家把报告交给加载器");
            }
            case OBSERVATION -> requireContains(fix, "不需要", code, "观察类必须明说玩家不需要做什么");
        }
    }

    private static void requireContains(String fix, String token, String code, String message) {
        if (!fix.contains(token)) {
            throw new IllegalArgumentException(message + "（缺 \"" + token + "\"）: " + code);
        }
    }

    private static void requireAnyOf(String fix, List<String> tokens, String code, String message) {
        if (tokens.stream().noneMatch(fix::contains)) {
            throw new IllegalArgumentException(message + "（缺其中之一 " + tokens + "）: " + code);
        }
    }

    /** 空段不是降级：一行里缺一段，读的人就少一条行动依据。返回原值，供 {@link #head} 与 {@link Fields} 串联。 */
    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("四段式字段不得为空: " + field);
        }
        return value;
    }
}
