package dev.unimute.adapt.client;

import java.util.Objects;

/**
 * 一条无法映射的客户端声明。刻意保留规则编号、字段名与原始形态：调用方据此生成拒绝记录，
 * 审查者据此复现，而不是只拿到一句「不支持」。
 *
 * <p>{@linkplain #disposition() 处置}分两档：{@link ClientDisposition#OPEN_GAP}（认不出的形态，折成
 * {@code CLIENT_UNMAPPED} 开放缺口）与 {@link ClientDisposition#HEADLESS_NOT_TRIGGERED}（面认得、
 * 书面依据在——按上游语义无头宿主下不触发，逐条留痕但按依据核销，不计入开放缺口）。记录本身两档都产出，
 * 「核销」不等于「静默丢掉」。
 *
 * @param rule 命中的规则编号
 * @param field 出问题的字段（一般与 {@link ClientRule#field()} 相同）
 * @param shape 出问题的源码 / JSON 形态，压缩空白后截断
 * @param reason 为什么该形态不在能力白名单内（核销档写出依据编号与依据原文）
 * @param sourceRef 来源引用，形如 {@code ExampleClient.java:12} 或 {@code assets/example/models/item/ruby.json}
 * @param disposition 处置：开放缺口，或按书面依据核销（无头不触发）
 */
public record UnmappedClientDeclaration(
        ClientRule rule,
        String field,
        String shape,
        String reason,
        String sourceRef,
        ClientDisposition disposition) {

    public UnmappedClientDeclaration {
        Objects.requireNonNull(rule, "unmapped.rule");
        requireText(field, "unmapped.field");
        requireText(shape, "unmapped.shape");
        requireText(reason, "unmapped.reason");
        requireText(sourceRef, "unmapped.sourceRef");
        Objects.requireNonNull(disposition, "unmapped.disposition");
    }

    /** 开放缺口那一档（认不出的声明形态）：五参构造，处置固定为 {@link ClientDisposition#OPEN_GAP}。 */
    public UnmappedClientDeclaration(ClientRule rule, String field, String shape, String reason, String sourceRef) {
        this(rule, field, shape, reason, sourceRef, ClientDisposition.OPEN_GAP);
    }

    /** 是否已按书面依据核销（{@code true} 时不再是 {@code CLIENT_UNMAPPED} 开放缺口）。 */
    public boolean settled() {
        return disposition.settled();
    }

    /** 一行可读消息：规则编号、字段、形态、理由与位置。 */
    public String message() {
        return rule.id() + " " + field + " [" + shape + "] " + reason + " @" + sourceRef;
    }

    private static void requireText(String value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " 不能为空白");
        }
    }
}
