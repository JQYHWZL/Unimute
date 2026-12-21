package dev.unimute.host;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.preflight.host.HostClassView;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 投影后的字节引用了一个宿主命名空间里的类，而**我们的索引里没有它** —— 产出
 * {@link CapabilityGapCodes.Code#HOST_INDEX_TARGET_ABSENT}。
 *
 * <p>为什么这一档必须与「模组点名的目标找不到」分开：那一族（{@code MIXIN_REQUIRED_TARGET_*}）回答的是
 * 「模组写了一个不存在的名字」，归模组；这一档回答的是**我们自己的改写结果**引用了索引里没有的东西，
 * 模组连那个名字都没写过。混成一个码，报表就再也分不清「我们视野没覆盖」与「模组写错了」——
 * 而那是这个项目最贵的一类误判。
 *
 * <p>结局按缺口口径：**记账 + 继续加载**，{@code --strict} 下才拒。它通常意味着「索引这一版没覆盖到这个类」
 * （我们没做到），而不是「这个模组不能装」。
 *
 * <p><b>归属判定只看 {@code net/minecraft/**}</b>：只有这一族由宿主索引回答「有没有」。
 * {@code com/mojang/**} 取决于 overlay 有没有补进来，{@code net/minecraftforge/**} 这类上游包名是我们自己的
 * 垫片面（垫片清单与类索引是两件事）——把它们算进来会造出成片的假缺口，而假缺口比真缺口更贵。
 *
 * <p><b>三态照原样分流</b>（{@link HostClassView.Lookup}）：{@code Hit} 放行；{@code Absent} 记这条码——
 * 那是索引给出的**正面否定**（{@code verdict=absent}，「索引在，这个名字不在」）；{@code Uncovered}
 * （我们答不了）**不记**这条码：把「查不到」写成「不存在」正是这个项目最贵的一类误判，它只体现在
 * {@link #evidence()} 那一行的「索引装没装」上，不冒充逐条结论。
 *
 * <p><b>索引视图与投影表同寿命</b>：换投影上下文（{@code installStartupMappings} /
 * {@code installTablesForTest}）就作废旧视图。留着上一轮的视图、拿它判这一轮的字节，会用两份事实
 * 拼出缺口来，而那缺口会记在模组与垫片头上。
 */
final class ProjectedTargetCoverage {

    /** 宿主侧索引负责回答的命名空间前缀（内部名形态）。 */
    private static final List<String> HOST_NAMESPACES = List.of("net/minecraft/");

    /** 本档的码：常量引用，不写裸串（码表与产出点分处两地时，报表会把裸串算成「未登记码」）。 */
    static final String CODE = CapabilityGapCodes.Code.HOST_INDEX_TARGET_ABSENT.code();

    /** 本次启动在用的那份宿主索引视图；启动装配时装一次（{@code LoaderMain} 与 {@code HostLauncher} 两处）。 */
    private static volatile HostClassView view;

    /** 已记过的目标类：同一个类被几十个模组类引用也只记一行，记录表不该被同一件事刷满。 */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private ProjectedTargetCoverage() {}

    /** 装上本次启动真正在用的那份索引视图（与 {@code ModByteProjection.installStartupMappings} 同一个时机）。 */
    static void install(HostClassView installed) {
        view = installed;
    }

    /**
     * 投影上下文换代时作废视图：{@code installStartupMappings} 与 {@code installTablesForTest} 各调一次。
     *
     * <p>「索引视图」与「投影表」必须是同一次的产物：视图留着上一轮、表换成本轮的，
     * 判出来的就是拿两份事实拼的缺口——而缺口的结论会被记在模组与垫片头上。
     */
    static void forgetView() {
        view = null;
    }

    /** 两向用例各自从干净状态起跑：视图与去重集都是进程内状态。 */
    static void clearForTest() {
        view = null;
        REPORTED.clear();
    }

    /**
     * 自证行：{@code projected-target-index=present} 或 {@code …=absent}。
     *
     * <p>没装视图时**不出判定**，但这必须可见：答不了「索引里有没有」时，沉默会让读者以为
     * 「一条都没缺」。所以这条自证行随启动摘要一起打，{@code absent} 本身就是一条结论。
     */
    static String evidence() {
        return optionalView().map(present -> "projected-target-index=present").orElse("projected-target-index=absent");
    }

    /**
     * 产品路径：检查一段**投影后**的字节，把索引确认不了的宿主类逐条记进缺口记录表。
     *
     * <p>没装视图时这条什么也不记——但 {@link #evidence()} 已经把「没装」说出去了，
     * 不会被读成「一条都没缺」。
     */
    static void check(byte[] projected, String binaryName, String modId) {
        optionalView()
                .map(present -> gaps(projected, binaryName, modId, present))
                .orElseGet(Map::of)
                .forEach((target, line) -> {
                    if (REPORTED.add(modId + "|" + target)) {
                        ModByteProjection.recordHostGap(line);
                    }
                });
    }

    /** 纯函数形态：给定字节与视图，答「哪些宿主类索引确认不了」——{@code 目标类 → 一行台账}。 */
    static Map<String, String> gaps(byte[] projected, String binaryName, String modId, HostClassView view) {
        String referrer = binaryName.replace('.', '/');
        Map<String, String> gaps = new LinkedHashMap<>();
        ClassReferenceScan.of(referrer, projected).stream()
                .filter(reference -> HOST_NAMESPACES.stream().anyMatch(reference.target()::startsWith))
                .map(reference -> Map.entry(reference, view.resolve(reference.target())))
                // **只认 Absent**：那是索引给出的正面否定（「索引在，这个名字不在」）。
                // Uncovered 是「我们答不了」——把它也记成这个码，等于把「查不到」写成「不存在」，
                // 而这条码的正文说的正是「索引里没有它」。两种事实分开：Uncovered 只体现在
                // {@link #evidence()} 那一行（索引装没装），不冒充逐条结论。
                .filter(judged -> judged.getValue() instanceof HostClassView.Lookup.Absent)
                .forEach(judged -> {
                    ClassReferenceScan.Reference reference = judged.getKey();
                    gaps.putIfAbsent(reference.target(),
                            "host-gap code=" + CODE
                                    + " mod=" + modId
                                    + " target=" + reference.target()
                                    + " referrer=" + referrer
                                    + " where=" + reference.where()
                                    + " queried=" + HOST_NAMESPACES
                                    + " verdict=absent"
                                    + " detail=投影后的字节引用了这个宿主类，而索引里查不到它（查询键就是内部名 "
                                    + reference.target() + "）；索引在、这个名字不在，"
                                    + "结局是记账并继续，--strict 下拒");
                });
        return gaps;
    }

    private static Optional<HostClassView> optionalView() {
        return Optional.ofNullable(view);
    }
}
