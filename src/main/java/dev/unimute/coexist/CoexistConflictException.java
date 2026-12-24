package dev.unimute.coexist;

import java.util.Objects;

/**
 * 共存输出冲突：立刻停止游戏，携带结构化错误行（{@link CoexistStop#line()}）。
 *
 * <p>不是「先打印再继续」——抛出本身把停止点钉在冲突所在的那次闸门调用上。
 */
public final class CoexistConflictException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final CoexistStop stop;

    public CoexistConflictException(CoexistStop stop) {
        super(Objects.requireNonNull(stop, "stop").line());
        this.stop = stop;
    }

    public CoexistStop stop() {
        return stop;
    }

    /** 可机检的结构化错误行。 */
    public String line() {
        return stop.line();
    }
}
