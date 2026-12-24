package dev.unimute.coexist;

import java.util.Objects;
import java.util.Optional;

/**
 * 游戏侧弹窗接缝：共存输出冲突时，房间把结构化错误行交给它显示。
 *
 * <p>宿主面（无头也跑）与界面面各自编译；界面侧在启动早期 {@link #install} 一份实现。
 * 没装界面时不许「替玩家挑一个」，也不许只 print 了事——调用方仍会抛
 * {@link CoexistConflictException} 把结构化错误行带出去（可由无头判定脚本读取）。
 */
public interface CoexistAlert {

    /** 显示一行结构化错误（{@code COEXIST_CONFLICT …}）。 */
    void show(String errorLine);

    static void install(CoexistAlert alert) {
        Installed.alert = Objects.requireNonNull(alert, "alert");
    }

    static Optional<CoexistAlert> installed() {
        return Optional.ofNullable(Installed.alert);
    }

    /** 无界面环境：不弹窗；结构化错误行仍由 {@link CoexistConflictException} 携带，不是静默继续。 */
    static CoexistAlert noDisplay() {
        return errorLine -> { };
    }

    /** 接口字段是 {@code static final}，可变状态放这里。 */
    final class Installed {

        static volatile CoexistAlert alert;

        private Installed() {}
    }
}
