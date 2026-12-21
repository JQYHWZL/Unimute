package dev.unimute.host;

import java.io.PrintStream;

/**
 * 判决与自证行的**专用写出口**：启动早期把真实的标准输出钉住，此后产品只从这里写。
 *
 * <h2>为什么必须有它</h2>
 *
 * <p>判决与自证行过去一律走 {@code HostJournal.out().println(...)}——而 {@code System.out} 是一个**可被任何人替换的
 * 静态字段**。模组在 {@code <clinit>} 里一句 {@code System.setOut(...)}，此后我们每一条 {@code refusal} /
 * {@code PASS} / 自证行都写进模组给的那条流：检测脚本读到零个判决行（记「没跑起来」），或者模组自己打一行
 * {@code PASS} 就把整次验收骗过去。这不是「格式问题」，是**判决可被被测对象劫持**。
 *
 * <h2>语义</h2>
 *
 * <ul>
 *   <li>{@link #seal(PrintStream)}：启动早期调一次（{@link LoaderMain#main} 与 {@code BootMain#main} 的第一句）。
 *       只认第一次——后来的调用一律忽略，否则「谁后调谁生效」还是同一个可劫持的洞。</li>
 *   <li>{@link #out()}：钉住之后返回那条钉住的流；**没钉住时退回 {@code System.out}**。
 *       退回这一档是给单测留的：用例常常 {@code System.setOut} 收输出，默认跟着它走才不会让每条
 *       「我写了什么」的断言失效。</li>
 * </ul>
 *
 * <p>所以保护的是**同一条进程里的产品路径**：{@code LoaderMain.main} 在第一句钉住真实流，那时还没有任何模组
 * 被加载；之后 {@code System.out} 被谁替换（模组、库、测试框架）都不影响判决与自证。
 * **这不是对模组的要求**：我们不要求任何模组不改全局输出，我们只要求自己的判决不挂在它上面。
 */
public final class HostJournal {

    /** 钉住的那条流；{@code null} 表示「还没钉住，跟着 {@code System.out} 走」。 */
    private static volatile PrintStream pinned;

    private HostJournal() {
    }

    /**
     * 钉住真实的标准输出（启动早期调一次；之后的调用忽略）。
     *
     * @param stream 启动时那一份 {@code System.out}
     */
    public static void seal(PrintStream stream) {
        if (stream == null) {
            throw new IllegalArgumentException("要钉住的流不得为空：空流会让此后每一条判决行都写进 /dev/null");
        }
        if (pinned == null) {
            pinned = stream;
        }
    }

    /** 判决与自证行的写出口。 */
    public static PrintStream out() {
        PrintStream sealed = pinned;
        return sealed != null ? sealed : System.out;
    }

    /** 只给用例用：撤掉钉住状态，让下一次 {@link #seal} 重新生效。 */
    static void unsealForTest() {
        pinned = null;
    }
}
