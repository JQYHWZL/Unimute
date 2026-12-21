package dev.unimute.inject.verify;

import java.util.Objects;

/**
 * 一次检查的步名与结果。
 *
 * <p>三态而不是布尔：{@link Result#UNJUDGED} 表示「判不了」——类表里没有那个类型的字节，我们无法断定
 * 对错。判不了既不是通过也不是失败：记成通过是撒谎，记成失败是把我们自己的视野缺口算成改写写坏了。
 * 它必须被计数、被打印，所以它不是「默认值」，而是第三种结局。
 *
 * @param check  哪一类检查（步号写在它上面，见 {@link VerifyCheck#step()}）
 * @param name   步名，人话；缺省取 {@link VerifyCheck#label()}
 * @param result 结局
 * @param detail 失败或判不了的人话理由；通过与失败之外的第三条路都不许是空串
 */
public record VerifyStep(VerifyCheck check, String name, Result result, String detail) {

    /** 一次检查的结局。 */
    public enum Result {
        PASS,
        FAIL,
        UNJUDGED
    }

    public VerifyStep {
        Objects.requireNonNull(check, "step.check");
        Objects.requireNonNull(result, "step.result");
        name = name == null || name.isEmpty() ? check.label() : name;
        detail = detail == null ? "" : detail;
    }

    public static VerifyStep pass(VerifyCheck check) {
        return new VerifyStep(check, check.label(), Result.PASS, "");
    }

    public static VerifyStep pass(VerifyCheck check, String detail) {
        return new VerifyStep(check, check.label(), Result.PASS, detail);
    }

    public static VerifyStep fail(VerifyCheck check, String detail) {
        return new VerifyStep(check, check.label(), Result.FAIL, Objects.requireNonNull(detail, "detail"));
    }

    public static VerifyStep unjudged(VerifyCheck check, String detail) {
        return new VerifyStep(check, check.label(), Result.UNJUDGED, Objects.requireNonNull(detail, "detail"));
    }

    public boolean failed() {
        return result == Result.FAIL;
    }

    public boolean unjudged() {
        return result == Result.UNJUDGED;
    }

    /** 记录表与失败行里的短描述：{@code step=2 check=lvt 局部变量表}。 */
    public String describe() {
        return "step=" + check.step() + " check=" + check.wire() + " " + name;
    }
}
