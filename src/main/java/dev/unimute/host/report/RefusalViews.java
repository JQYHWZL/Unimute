package dev.unimute.host.report;

import dev.unimute.failure.CodeLabels;
import java.util.List;
import java.util.Optional;

/**
 * 一份拒绝对象的<b>两种渲染</b>：给人看的三段、给开发者看的全部。
 *
 * <p>为什么要有这个类（用户原话：「我并没有看到给用户的操作，只看到了给开发者的这些信息」）：
 * 拒绝本身是对的，但台阶上只有码、首帧与类名——那是写给我们自己看的。同一个对象必须能同时回答
 * 「玩家要做什么」与「我去哪查」两个问题，而且两个答案必须同源：<b>两处各拼一份文案，
 * 迟早会出现「屏上说装 X、报告里说是 Y」</b>，那时谁都不知道该信哪一个。
 *
 * <p>同源靠构造保证，不靠自觉：两个视图都从<b>同一个</b> `code` 与 `subject` 出发，
 * 人话与指路取自 {@link CodeLabels}（全仓唯一的码 → 归属 / 人话 / 指路表），
 * 证据取自产出点。本类<b>不新增任何一句面向玩家的文案</b>；唯一的字面量是
 * {@link Owner#playerPhrase()} 那五句「这是谁的问题」——它由枚举决定，不是文案。
 *
 * <p>未登记的码（{@link CodeLabels#of} 为空）不给用户视图：那种情况下我们连一句人话都没有，
 * 编一句「未知错误」比不显示更糟（那正是 {@code CodeLabels} 明令禁止的词）。
 */
public final class RefusalViews {

    /** 内部类名形态：出现在玩家视图里就说明我们没把话说成人话。 */
    private static final java.util.regex.Pattern CLASS_NAME = java.util.regex.Pattern.compile("class_\\d+");

    /** 用户视图固定三段，顺序固定：原因 → 定位 → 动作。 */
    public record User(String reason, String where, String action) {

        /** 屏上逐行的原文；标签就是三段的名字，别的地方不再拼。 */
        public List<String> lines() {
            return List.of("原因：" + reason, "定位：" + where, "动作：" + action);
        }
    }

    /** 开发者视图：码、对象、归属、条款、明细、证据，外加一句修法建议。 */
    public record Developer(
            String code, String subject, String owner, String clause, String detail, String evidence,
            String suggestion, String templateNote) {

        public List<String> lines() {
            java.util.List<String> lines = new java.util.ArrayList<>();
            lines.add("code: " + code);
            lines.add("subject: " + subject);
            lines.add("owner: " + owner);
            lines.add("clause: " + clause);
            lines.add("detail: " + detail);
            lines.add("evidence: " + evidence);
            lines.add("suggestion: " + suggestion);
            // 模板哪一格没填上只写在开发者视图：玩家那段已退回通用句，这里要能看出退的原因。
            if (!templateNote.isBlank()) {
                lines.add(templateNote);
            }
            return List.copyOf(lines);
        }
    }

    /** 一次渲染的结果。{@code user} 为空表示这个码还没登记人话（开发者视图仍然给出）。 */
    public record Both(Optional<User> user, Developer developer) {}

    /**
     * 玩家看到的「定位」只能是人能认的东西（模组 id、界面名）。带 {@code #}（{@code 类#成员} 形态）或
     * {@code class_NNN} 的一律当「说不清」处理：**宁可不给对象，也不把内部名漏给玩家。**
     *
     * <p>为什么不是「过滤掉内部名、剩下照说」：那样会得到半句话（"在 里找不到"），比不说更糟。
     */
    private static String userSubject(String subject) {
        if (subject.isBlank()) {
            return "";
        }
        if (subject.contains("#") || CLASS_NAME.matcher(subject).find()) {
            return "";
        }
        return subject;
    }

    /** 「这是谁的问题」的五句：由 {@link CodeLabels.Owner} 决定，渲染器不按码名特判。 */
    private static String ownerPhrase(CodeLabels.Owner owner) {
        return switch (owner) {
            case LOADER_DEBT -> "加载器这边还没做到（模组作者不需要改）";
            case LOADER_DEFECT -> "加载器自身的问题（请把报告交给开发者）";
            case MOD_DEFECT -> "模组自己写得不对";
            case MOD_CONFLICT -> "两个模组的声明互相冲突";
            case ENVIRONMENT -> "这台机器上的环境不满足";
            case OBSERVATION -> "一条观察，不影响加载";
        };
    }

    /** 修法建议的形状也由归属决定：不同归属的人要做的不是同一件事。 */
    private static String suggestion(CodeLabels.Owner owner) {
        return switch (owner) {
            case LOADER_DEBT -> "这一条记在加载器账上：模组作者无需改动，等加载器修好后这一件会自动恢复。";
            case LOADER_DEFECT -> "把 crash-reports 里那一份与 unimute-report.json 一并提交给加载器项目；先看 detail 与 evidence 两段。";
            case MOD_DEFECT -> "按上面 fix 那一段改模组声明（描述符、入口类或依赖键），改完重新打包。";
            case MOD_CONFLICT -> "按上面 fix 那一段处理掉其中一方；冲突的最小见证在 evidence 段。";
            case ENVIRONMENT -> "按上面 fix 那一段装/升级/对齐对应的那一个东西。";
            case OBSERVATION -> "无需动作；这一条只进报告，不进拒绝。";
        };
    }

    /**
     * 直接吃一份结构化拒绝记录：字段与 {@link #of(String, String, String, String)} 一一对应，
     * 让调用方不必自己拆 {@code LoadRefusal}——拆一次就多一处「码从哪儿取」的分叉。
     */
    /** 码没登记时开发者视图里那一栏写什么（与「按定义算不出」分开：这是账没记全，不是归属算不出）。 */
    public static final String UNREGISTERED_OWNER = "UNREGISTERED";

    /** 归属按定义算不出时开发者视图里那一栏写什么（**不是一个 Owner**，不参与任何分档）。 */
    static final String UNRESOLVED_OWNER = "UNRESOLVED";

    /** 归属算不出时给玩家的「找谁」一句：不替产出点认领归属。 */
    static final String UNRESOLVED_OWNER_PHRASE = "这一条按定义算不出归属（由产出点按证据判定）";

    /** 归属算不出时开发者看到的下一步。 */
    static final String UNRESOLVED_OWNER_SUGGESTION =
            "看产出点的 attribution：这条码的归属只能由 FailureClassifier.ownerOf 判，码表里那一栏是有意留空的。";

    public static Both of(dev.unimute.failure.LoadRefusal refusal, String evidence) {
        return of(refusal.code(), refusal.subject(), refusal.detail(), evidence);
    }

    /** 同上，外加模板占位符的具体值（缺口记录表里已经知道的那个依赖 / 那个类名）。 */
    public static Both of(
            dev.unimute.failure.LoadRefusal refusal, String evidence, java.util.Map<String, String> facts) {
        return of(refusal.code(), refusal.subject(), refusal.detail(), evidence, facts);
    }

    /**
     * 渲染一份拒绝。
     *
     * @param code     稳定码名（与产出点引用的一致）
     * @param subject  受影响对象（模组 id 或 {@code 类#成员}）
     * @param detail   产出点给的明细原文
     * @param evidence 证据原文（我们查过什么）；空串表示产出点没给
     */
    public static Both of(String code, String subject, String detail, String evidence) {
        return of(code, subject, detail, evidence, java.util.Map.of());
    }

    /**
     * 同上，外加模板占位符的具体值。
     *
     * @param facts 模板里 {@code {dependency}} 这类记号对应的值；缺哪一个，那一段就退到通用句
     *              （见 {@link RefusalTemplate}），并且只有开发者视图会写明哪个记号没填上
     */
    public static Both of(
            String code, String subject, String detail, String evidence, java.util.Map<String, String> facts) {
        return CodeLabels.of(code)
                .map(label -> of(label, subject, detail, evidence, facts))
                .orElseGet(() -> of(null, subject, detail, evidence, facts, code));
    }

    /**
     * 直接吃一份标签：**唯一**的渲染实现，也是「161 换数据源」与「用例喂带占位符的模板」的入口。
     *
     * <p>{@code label} 为空表示这个码还没登记人话：开发者视图照给，用户视图缺席（不编）。
     *
     * @param label 码表里那一行；只有这里会读它的 {@code player}/{@code fix}/{@code owner}/{@code clause}
     */
    public static Both of(
            CodeLabels.Label label, String subject, String detail, String evidence,
            java.util.Map<String, String> facts) {
        String code = label == null ? "" : label.code();
        return of(label, subject, detail, evidence, facts, code);
    }

    private static Both of(
            CodeLabels.Label label, String subject, String detail, String evidence,
            java.util.Map<String, String> facts, String code) {
        String evidenceText = evidence.isBlank() ? "（产出点未附证据）" : evidence;
        // 码根本不在标签表里：这是「账没记全」，不是「按定义算不出归属」。两种都合法，但**处置不同**——
        // 前者我们手里没有任何玩家文案可用（`label.player()/fix()` 都是空的），编一句出来等于替没登记
        // 的码发言。所以这里只给开发者视图，并点名这一条缺的是什么；玩家视图缺席（不编）。
        if (label == null) {
            Developer unregistered = new Developer(
                    code,
                    subject,
                    UNREGISTERED_OWNER,
                    "-",
                    detail,
                    evidenceText,
                    "这条码没有登记人话：先在 CodeLabels 给它一行（码 / 归属 / 人话 / 指路 / 条款），"
                            + "再让它走到玩家可见路径上；在那之前这里按「未登记」呈现，不编文案。",
                    "code-unregistered");
            return new Both(Optional.empty(), unregistered);
        }
        // 归属：码表那一栏是 Optional——empty 表示这个码**按定义**算不出归属，真归属只由产出点的
        // FailureClassifier.ownerOf(Attribution) 给（CodeLabels 的注释就是这么写的）。这个入口拿不到
        // attribution，所以 empty 时**不折一个默认归属**：开发者视图写 UNRESOLVED，玩家那一栏退到中性句。
        java.util.Optional<CodeLabels.Owner> ownerSlot = label.owner();
        RefusalTemplate.Filled filled = ownerSlot
                .map(owner -> RefusalTemplate.fill(label.player(), label.fix(), facts, owner))
                .orElseGet(() -> RefusalTemplate.fill(label.player(), label.fix(), facts));
        String ownerName = ownerSlot.map(CodeLabels.Owner::name).orElse(UNRESOLVED_OWNER);
        String suggestionText = ownerSlot.map(RefusalViews::suggestion).orElse(UNRESOLVED_OWNER_SUGGESTION);
        Developer developer = new Developer(
                code,
                subject,
                ownerName,
                label == null ? "-" : label.clause(),
                detail,
                evidenceText,
                suggestionText,
                filled.templateNote().orElse(""));
        String where = userSubject(subject).isEmpty()
                ? ownerSlot.map(RefusalViews::ownerPhrase).orElse(UNRESOLVED_OWNER_PHRASE)
                : ownerSlot.map(RefusalViews::ownerPhrase).orElse(UNRESOLVED_OWNER_PHRASE)
                        + "：" + userSubject(subject);
        Optional<User> user = label == null
                ? Optional.empty()
                : Optional.of(new User(filled.reason(), where, filled.action()));
        return new Both(user, developer);
    }
}
