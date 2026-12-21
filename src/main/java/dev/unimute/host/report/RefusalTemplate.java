package dev.unimute.host.report;

import dev.unimute.failure.CodeLabels;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 码表模板的占位符填充：{@code {dependency}} 这类记号由渲染器填，模板本身归码表。
 *
 * <p>为什么需要一层兜底（而不是「填不满就不显示」）：占位符填不满时若让整段用户视图退场，
 * 玩家又回到「只看到给开发者的信息」——那正是这一整条线要收的记录。所以填不满时**退到通用句**：
 * 原因退到 {@link #NEUTRAL_CAUSE}，动作退到按归属分的两句之一；具体哪个占位符没填上，
 * 只写进开发者视图（{@code template-unfilled: {dependency}}）。
 *
 * <p>同一条硬判据贯穿两个方向：<b>{@code {} 里的记号绝不许出现在玩家读到的那三段里</b>。
 * 填得满时它变成具体的东西（"把 touhou_little_maid 装上"），填不满时整段换成不含记号的人话。
 */
public final class RefusalTemplate {

    /** 原因段的兜底句：不含任何记号，也不承诺具体是哪一件——那种精度归模板。 */
    public static final String NEUTRAL_CAUSE = "这件内容这次没有加载进游戏。";

    /** 加载器自己的问题/我方缺陷的动作兜底：玩家确实不需要做任何事。 */
    public static final String ACTION_NO_OP = "无需操作，已记录。";

    /** 其余归属的动作兜底：玩家能做的是把证据交出去。 */
    public static final String ACTION_SEND_EVIDENCE = "先把证据段发给整合包作者。";

    /**
     * 归属**按定义算不出**时的动作兜底句。
     *
     * <p>为什么单独一条而不是复用上面两条：{@code ACTION_NO_OP} 说的是「玩家不必做任何事」，
     * {@code ACTION_SEND_EVIDENCE} 说的是「把证据发给整合包作者」——前者把一条本该由产出点按
     * attribution 判的码悄悄写死在加载器头上，后者把责任推给整合包作者。两种都不对：
     * 算不出归属时，玩家能做的只有把报告交出来，由我们判定它归谁。
     */
    public static final String ACTION_UNRESOLVED_OWNER =
            "先把报告交给开发者：这一条按定义算不出归属，由他们按证据判定它归谁。";

    /** 记号形态：{@code {dependency}}、{@code {mod_id}}。只认字母数字与下划线/点/连字符。 */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z0-9_.-]+)}");

    /** 一次填充的结果。{@code unfilled} 为空表示模板被填满（用户视图可以照模板说）。 */
    public record Filled(String reason, String action, Set<String> unfilled) {

        public Optional<String> templateNote() {
            return unfilled.isEmpty() ? Optional.empty() : Optional.of("template-unfilled: " + String.join(" ", tokens()));
        }

        private java.util.List<String> tokens() {
            java.util.List<String> tokens = new java.util.ArrayList<>();
            for (String name : unfilled) {
                tokens.add("{" + name + "}");
            }
            return tokens;
        }
    }

    private RefusalTemplate() {}

    /**
     * 填充两段模板。
     *
     * @param playerTemplate 码表里给玩家的原因句（可能带记号）
     * @param actionTemplate 码表里给玩家的动作句（可能带记号）
     * @param facts          已知的具体值；缺失的记号按「填不满」处理
     * @param owner          归属，决定动作兜底句是哪一句
     */
    public static Filled fill(
            String playerTemplate, String actionTemplate, Map<String, String> facts, CodeLabels.Owner owner) {
        Set<String> unfilled = new LinkedHashSet<>();
        String reason = substitute(playerTemplate, facts, unfilled);
        String action = substitute(actionTemplate, facts, unfilled);
        if (unfilled.isEmpty()) {
            return new Filled(reason, action, Set.of());
        }
        return new Filled(NEUTRAL_CAUSE, fallbackAction(owner), Set.copyOf(unfilled));
    }

    /**
     * 归属**按定义算不出**时的填充（码表那一栏是 {@code Optional#empty()}）。
     *
     * <p>与上一个重载的区别只有动作兜底句：这里不折一个默认归属，而是明说「算不出」——
     * 折成 {@code LOADER_DEFECT} 会把一条本来该由产出点按 attribution 判的码写死在加载器头上。
     */
    public static Filled fill(String playerTemplate, String actionTemplate, Map<String, String> facts) {
        Set<String> unfilled = new LinkedHashSet<>();
        String reason = substitute(playerTemplate, facts, unfilled);
        String action = substitute(actionTemplate, facts, unfilled);
        if (unfilled.isEmpty()) {
            return new Filled(reason, action, Set.of());
        }
        return new Filled(NEUTRAL_CAUSE, ACTION_UNRESOLVED_OWNER, Set.copyOf(unfilled));
    }

    /** 把 {@code {name}} 换成 facts 里的值；没有对应值就原样留着，由调用方统计成「填不满」。 */
    private static String substitute(String template, Map<String, String> facts, Set<String> unfilled) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder text = new StringBuilder();
        int start = 0;
        while (matcher.find()) {
            String name = matcher.group(1);
            String value = facts.get(name);
            text.append(template, start, matcher.start());
            if (value == null || value.isBlank()) {
                unfilled.add(name);
                text.append(matcher.group());
            } else {
                text.append(value);
            }
            start = matcher.end();
        }
        return text.append(template.substring(start)).toString();
    }

    private static String fallbackAction(CodeLabels.Owner owner) {
        return switch (owner) {
            case LOADER_DEBT, LOADER_DEFECT -> ACTION_NO_OP;
            default -> ACTION_SEND_EVIDENCE;
        };
    }
}
