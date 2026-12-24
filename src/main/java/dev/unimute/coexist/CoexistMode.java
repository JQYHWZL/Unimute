package dev.unimute.coexist;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 「共存」模式的显式开关（实验功能，仅测试用，默认关闭）。
 *
 * <p>默认行为不变：一件制品由用户选择一种加载器。只有显式设置环境变量
 * {@value #ENV}=1（或 {@code true}）或传入参数 {@value #FLAG}，才允许
 * {@link CoexistRoom} 把同一制品的多个加载器变体放进同一间房。
 *
 * <p>这个类只回答「开关开没开」与「怎么开的」，不判断制品能否共存——后者由
 * {@link OutputGate} 用既有合并层的判据作答。
 */
public final class CoexistMode {

    /** 显式开关（环境变量）：{@code UNIMUTE_COEXIST=1} 或 {@code true}。 */
    public static final String ENV = "UNIMUTE_COEXIST";

    /** 显式开关（命令行参数）。 */
    public static final String FLAG = "--coexist";

    private final boolean byEnvironment;

    private final boolean byArgument;

    private CoexistMode(boolean byEnvironment, boolean byArgument) {
        this.byEnvironment = byEnvironment;
        this.byArgument = byArgument;
    }

    /**
     * 从给定的环境表与参数表判开关。
     *
     * @param environment 环境变量表（进程里传 {@code System.getenv()}）
     * @param arguments   命令行参数表
     */
    public static CoexistMode fromEnvironment(Map<String, String> environment, List<String> arguments) {
        Objects.requireNonNull(environment, "environment");
        Objects.requireNonNull(arguments, "arguments");
        String raw = environment.getOrDefault(ENV, "").trim();
        boolean byEnv = "1".equals(raw) || "true".equalsIgnoreCase(raw);
        boolean byArg = arguments.stream().anyMatch(FLAG::equals);
        return new CoexistMode(byEnv, byArg);
    }

    /** 从当前进程的环境变量与给定参数表判开关。 */
    public static CoexistMode fromProcess(List<String> arguments) {
        return fromEnvironment(System.getenv(), arguments);
    }

    public boolean enabled() {
        return byEnvironment || byArgument;
    }

    public boolean requestedByEnvironment() {
        return byEnvironment;
    }

    public boolean requestedByArgument() {
        return byArgument;
    }

    /** 这是实验功能：任何报告与摘要都必须带上这一句。 */
    public boolean experimental() {
        return true;
    }

    /** 启动摘要里的一行：开没开、怎么开的、是不是实验功能。 */
    public String summaryLine() {
        if (!enabled()) {
            return "coexist-mode: disabled via=none experimental=" + experimental()
                    + "（默认：由用户选择一种加载器）";
        }
        String via = byEnvironment && byArgument ? "env+arg" : (byEnvironment ? "env" : "arg");
        return "coexist-mode: enabled via=" + via + " experimental=" + experimental()
                + "（实验功能：同一制品的多个加载器变体同房）";
    }
}
