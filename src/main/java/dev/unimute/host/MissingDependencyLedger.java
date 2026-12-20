package dev.unimute.host;

import dev.unimute.depend.MissingDependencyPlan;
import java.util.List;

/**
 * 本次启动算出的「缺依赖照装清单」：一次装填、多处读取。
 *
 * <p>为什么是一个快照而不是给每个写报告的调用点都加一个参数：报告在这一次启动里会被写**多次**
 * （{@code phase=loaded} 落两份、{@code exited} / {@code shutdown} 各一份），五个调用点手里的东西各不相同，
 * 而清单只该在一个地方算出来——那个地方（{@code HostLauncher.assemble}）恰好不在任何一个写盘调用点上。
 * 逐个加参数 = 同一个清单有五个来源，其中四个是「忘了传就传空」。
 *
 * <p>与 {@code ClientDeclarationLedger#snapshot()} 同一个形态、同一个理由：合成点只有一个，写盘处只转发。
 *
 * <p>没装填过就是空表，**不是**「清单为空所以没有缺依赖」：两种情形在报告里的区别由
 * {@code missingDependencies} 这一栏是否出现承担——写盘处永远写这一栏（空数组 = 我们算过、确实没有），
 * 而这一节没跑过时调用方不会装填，缺的本就不该是「无缺失」那句话。
 */
public final class MissingDependencyLedger {

    private static volatile List<MissingDependencyPlan.Need> installed = List.of();

    private MissingDependencyLedger() {}

    /** 装填本次启动的清单；后一次落前一次（同一次启动内只该调一次）。 */
    static void install(List<MissingDependencyPlan.Need> needs) {
        installed = List.copyOf(needs);
    }

    /** 写报告时取用的快照；没装填过是空表。 */
    public static List<MissingDependencyPlan.Need> snapshot() {
        return List.copyOf(installed);
    }
}
