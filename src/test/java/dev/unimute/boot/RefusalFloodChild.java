package dev.unimute.boot;

/**
 * 用例夹具：一个**拒绝明细多到超过末尾窗口**的子进程。
 *
 * <p>{@code BootMain} 判读子进程结局时，判决行只取第一次出现的那条；而这个夹具故意把 {@code REFUSED}
 * 放在最前面、后面跟 {@code REFUSALS} 条明细——旧实现只看 stdout 末尾 {@code DECISION_TAIL_LINES} 行，
 * 于是判决行必然被挤出窗口，一次真实拒绝被读成「没有判决」。
 *
 * <p>它不是产品代码，也不被测：由 {@code BootMainJudgementFaceTest} 用 {@code run} 子命令真的起一次。
 */
public final class RefusalFloodChild {

    /** 明细条数：比 {@code BootMain} 的末尾窗口大一个量级，判决行必被挤出。 */
    public static final int REFUSALS = BootMain.DECISION_TAIL_LINES * 3;

    private RefusalFloodChild() {}

    public static void main(String[] args) {
        System.out.println("CHILD_FLOOD_START refusals=" + REFUSALS);
        System.out.println("REFUSED sodium.jar");
        for (int index = 0; index < REFUSALS; index++) {
            System.out.println("refusal MOD_CONFLICT/REGISTRY_DUPLICATE clause=CLS-022 subject=item:" + index
                    + " reason=注册项重名 detail=两边都登记了 minecraft:item:" + index);
        }
        System.out.println("CHILD_FLOOD_END");
        System.out.flush();
        System.exit(1);
    }
}
