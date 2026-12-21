package dev.unimute.alias;

/**
 * 一次未命中，以及它必须留下的那一行：{@code alias-miss kind=<tag|class|member> name=<原文> reason=<原因>}。
 *
 * <p>行里四件东西缺一不可：
 * <ol>
 *   <li>{@code kind=} —— 哪一档语法。同一段文本在错的一档里查不到，读日志的人靠它发现「查错了档」；</li>
 *   <li>{@code name=} —— <b>原文</b>，不是归一化之后的形态。归一化会改掉点分/斜杠、会剥 {@code #}，
 *       而修问题的人手上只有原文；</li>
 *   <li>{@code reason=} —— 三档原因之一（{@link AliasMissReason#label()}）；</li>
 *   <li>{@code code=} —— 同一件事的机器码（{@link AliasMissReason#code()}），报表按它聚合。
 *       原因给人读，码给机器读，<b>两者都来自同一个枚举</b>，不是两处各写一份。</li>
 * </ol>
 *
 * <p>{@code scope=} 只在标签上出现：标签的身份是 (注册表, 写法)，只写 {@code c:wooden_barrels} 时
 * 读的人不知道是 {@code items} 还是 {@code blocks} 那一个。
 *
 * <p>{@code detail=} 在语法不合法与「没有对应写法」时出现：前者要能让人直接改对（「大写不是合法的标签写法」），
 * 后者要能指到那一行的依据，否则读者只看到「写法非法」而不知道非法在哪一格。
 *
 * <p>换行与制表符在 {@code name=} 里会被转义：一条未命中必须是一行，不许把一个换行拆成两条记录。
 */
public record AliasMiss(SemanticKind kind, String scope, String name, AliasMissReason reason, String detail) {

    public AliasMiss {
        if (kind == null) {
            throw new IllegalArgumentException("miss.kind 不许为 null");
        }
        if (scope == null) {
            throw new IllegalArgumentException("miss.scope 不许为 null（没有作用域时给空串）");
        }
        if (name == null) {
            throw new IllegalArgumentException("miss.name 不许为 null：未命中行必须带原文（原文是空串也要带）");
        }
        if (reason == null) {
            throw new IllegalArgumentException("miss.reason 不许为 null：没有原因的未命中与「没查」分不开");
        }
        if (detail == null) {
            throw new IllegalArgumentException("miss.detail 不许为 null（没有细节时给空串）");
        }
    }

    /** 那一行。 */
    public String line() {
        StringBuilder line = new StringBuilder("alias-miss kind=")
                .append(kind.id())
                .append(" name=")
                .append(escape(name))
                .append(" reason=")
                .append(reason.label())
                .append(" code=")
                .append(reason.code());
        if (!scope.isEmpty()) {
            line.append(" scope=").append(escape(scope));
        }
        if (!detail.isBlank()) {
            line.append(" detail=").append(escape(detail));
        }
        return line.toString();
    }

    /** 去重用键：同一个 (kind, 作用域, 原文, 原因) 只留一条记录，逐帧重复的查询不把记录表撑爆。 */
    String key() {
        return kind.id() + "\u0000" + scope + "\u0000" + name + "\u0000" + reason.name();
    }

    private static String escape(String text) {
        return text.replace("\r", "\\r").replace("\n", "\\n").replace("\t", "\\t");
    }
}
