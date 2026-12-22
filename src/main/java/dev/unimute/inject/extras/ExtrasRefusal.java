package dev.unimute.inject.extras;

/**
 * 一条 MixinExtras 注入声明没落地成计划的原因：码 + 人话理由 + 指向哪条声明。
 *
 * <p>码取自中心记录表表（{@code dev.unimute.inject.LedgerCodes} 与它委派的
 * {@code dev.unimute.failure.LedgerCodes}）：本包不新造码。造一个新串在这里的后果是报表按码聚合时
 * 它落进「未登记码」那一桶，一条真实拒绝就这么从统计里消失。
 *
 * @param code        记录码
 * @param mixinClass  声明这条注入的 Mixin 类（点分名）
 * @param targetClass 目标类（点分名）；解析期就知道目标时给出
 * @param subject     指向哪条声明：{@code 处理器 name+descriptor} 或 {@code <class>}
 * @param reason      人可读的理由，主语是「加载器 / 模组」，不带第一人称
 * @param annotation  注解名（七族之一）；类级事实（{@code @Mixin} 缺失）时为空串
 * @param kind        记录表里那一栏「注入种类」（{@code ExtrasKind#name()}，例如 {@code WRAP_OPERATION}）；
 *                    类级事实时为空串。记录表按 kind 归族，缺它时这条拒绝在报表里没有族可归
 */
public record ExtrasRefusal(String code, String mixinClass, String targetClass, String subject, String reason,
        String annotation, String kind) {

    public ExtrasRefusal {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("extras.refusal.code 不得为空");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("extras.refusal.reason 不得为空");
        }
        mixinClass = mixinClass == null ? "" : mixinClass;
        targetClass = targetClass == null ? "" : targetClass;
        subject = subject == null ? "" : subject;
        annotation = annotation == null ? "" : annotation;
        kind = kind == null ? "" : kind;
    }

    /** 类级事实（不是某一家注解上的）用这个构造。 */
    public ExtrasRefusal(String code, String mixinClass, String targetClass, String subject, String reason) {
        this(code, mixinClass, targetClass, subject, reason, "", "");
    }

    /** 有注解名、没有种类（历史调用点）：种类由 {@link #withKind} 在归族时补上。 */
    public ExtrasRefusal(String code, String mixinClass, String targetClass, String subject, String reason,
            String annotation) {
        this(code, mixinClass, targetClass, subject, reason, annotation, "");
    }

    /** 补上注解名：同一条声明可能在两个注解上各拒一次，记录表要能分开数。 */
    public ExtrasRefusal annotated(String name) {
        return new ExtrasRefusal(code, mixinClass, targetClass, subject, reason, name, kind);
    }

    /** 补上注入种类：记录表那一栏按它归族，与改写期产出的行同一个值。 */
    public ExtrasRefusal withKind(String kindName) {
        return new ExtrasRefusal(code, mixinClass, targetClass, subject, reason, annotation, kindName);
    }
}
