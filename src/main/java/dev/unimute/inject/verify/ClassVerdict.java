package dev.unimute.inject.verify;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * 一个类过完四类检查之后的结果：逐步的结果 + 第一处失败。
 *
 * <p>「第一处失败」按**步号**取，不按发现顺序：同一次改写可能让两处检查同时不过（例如删一条 {@code POP}
 * 既让栈不平、又让异常表的处理块落空），先报步号小的那一项，读日志的人顺着步号就能还原「第几步坏的」。
 */
public record ClassVerdict(String classInternal, List<VerifyStep> steps) {

    public ClassVerdict {
        Objects.requireNonNull(classInternal, "verdict.classInternal");
        steps = List.copyOf(steps);
    }

    /** 第一处失败（按步号）。 */
    public Optional<VerifyStep> failure() {
        return steps.stream().filter(VerifyStep::failed).findFirst();
    }

    /** 判不了的步：既不是通过也不是失败，必须计数、必须打印。 */
    public List<VerifyStep> unjudged() {
        return steps.stream().filter(VerifyStep::unjudged).toList();
    }

    public boolean failed() {
        return failure().isPresent();
    }

    /**
     * 失败行：{@code INJECTION_OUTPUT_INVALID step=<n> check=<…> class=<…> detail=<…>}。
     *
     * <p>步号、检查项、类、理由四样缺一样，这一行就等于没说：只知道「某个类没过校验」的人，
     * 下一步只能把改写前后两份字节都读出来人工比。
     */
    public Optional<String> failureLine() {
        return failure().map(step -> ByteVerifier.FAILURE_CODE + " " + step.describe()
                + " class=" + classInternal + " detail=" + step.detail());
    }

    /** 一行自证：{@code verified com/x/Y frames=PASS lvt=PASS …}。 */
    public String reportLine() {
        StringBuilder text = new StringBuilder("verified ").append(classInternal);
        for (VerifyStep step : steps) {
            text.append(' ').append(step.check().wire()).append('=').append(step.result());
        }
        return text.toString();
    }

    /** 某一项检查的结果；缺项时按 PASS 看（四类检查每次都跑满，缺项说明调用方漏了步骤）。 */
    public VerifyStep step(VerifyCheck check) {
        Map<VerifyCheck, VerifyStep> byCheck = steps.stream()
                .collect(java.util.stream.Collectors.toMap(VerifyStep::check, step -> step, (first, second) -> first));
        return byCheck.getOrDefault(check, VerifyStep.pass(check));
    }
}
