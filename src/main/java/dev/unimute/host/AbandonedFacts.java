package dev.unimute.host;

import dev.unimute.ir.UmIr;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 「本次加载我们放弃了什么」的**唯一合成点**：把五路事实并成一批，并按制品分档。
 *
 * <h2>它解决的那个阻断（A1）</h2>
 *
 * <p>产品启动路径（{@code HostLauncher.assemble}）此前只把注入记录表、适配面缺口、落地缺口并进报告，
 * 而 {@link LoaderPipeline#unmappedDebts()} 与 {@link LoaderPipeline#abandonedInjections()} 这两路
 * ——正是「我们摘掉了一整块 mixin 配置继续加载」的那两路——在产品面**零读者**：唯一读者是 CLI
 * （{@code LoaderMain}）。于是玩家少一整块功能，而启动摘要、{@code unimute-report.json}、Mods 屏
 * 三处都说「没有放弃任何东西」。
 *
 * <h2>归不到制品的欠账不许让那一件判「完全生效」（B3）</h2>
 *
 * <p>本类原来只有三个桶：{@code carried}（并进制品行）、{@code refused}（归到被拒的制品）、
 * {@code absent}（归不到任何一件）。{@code absent} 桶只留一行打印，于是两类事实从报表上**整个消失**：
 *
 * <ol>
 *   <li>欠账写了模组 id，但按「制品文件名」归件失败（{@code LoaderPipeline#debtEntries()} 的
 *       {@code artifact} 是空的）——那一件的行照旧 {@code gaps=0}、照旧判 {@code FULLY_EFFECTIVE}，
 *       而它明明背着一条债；</li>
 *   <li>缺口写的模组标识不在本次进运行期的制品里（{@code scope=host} 的宿主级记账就是这样）——
 *       报表里没有任何一行接住它，三处出口一个字都没有。</li>
 * </ol>
 *
 * <p>现在的判据：**能证明涉及哪些件的，就钉到那些件的那一行上**（行的结论由明细推出，因此必然不再是
 * {@code FULLY_EFFECTIVE}），并在明细里写明「归不到唯一一件」的原因；**一条件都证明不出来的，改成带原因
 * 的组级行**（{@code abandoned-unattributed 归不到哪个制品：…}），不再无声消失。两档都**不许**用
 * 「全部降级」敷衍：钉哪几行由证据决定，不由「保险起见」决定。
 *
 * <h2>写入方断言：{@code declared == carried + refused + absent}</h2>
 *
 * <p>四个数在同一刻、由同一个方法算出来，任何一条事实落不进三个桶里（或落进两个），这里直接抛——
 * 抛比加一个给人看的布尔可靠：布尔忘了查就等于没查，而这条不变式正是「少东西却说他没少」的入口。
 *
 * <ul>
 *   <li>{@code carried}：归到**已进运行期**的制品上——并进那一行，三个出口读同一份 {@code LoadReport}；</li>
 *   <li>{@code refused}：归到**被拒**的制品上——那一行本身就是 {@code REFUSED}，这里只留一行原文；</li>
 *   <li>{@code absent}：一条制品都证明不出来（组级事实）或本来就没有制品（接口注入表缺席、仲裁拦截）。</li>
 * </ul>
 *
 * <p><b>为什么组级事实不进 {@code LoadReport}</b>：模型里只有「制品行」，没有「组级行」。
 * 为了让它进文件而编一行制品，等于让报表说出不存在的事实；本仓库既有做法（{@code bindingFailures}
 * 挂不上的那几条）就是「照打一行、计数、不塞」。这里沿用同一条，而断言保证「照打」的不是残渣而是全集。
 *
 * @param reportable  并进制品行的那部分（{@link HostRunner.Gap}，与注入/适配面缺口同一个槽）
 * @param groupLevel  归不到制品的那部分，逐行原文（调用方逐行打印）
 * @param accounting  四个数
 */
public record AbandonedFacts(List<HostRunner.Gap> reportable, List<String> groupLevel, Accounting accounting) {

    /**
     * 同一刻算出的四个数：{@code declared == carried + refused + absent}。
     *
     * <p>{@code carried} 数的是**事实条数**，不是写出去的行数：一条债钉到两行上（同一个制品文件里有两件
     * 模组、归不到唯一一件时会发生）仍然只算一条事实。行数由 {@link Classification#rowsWritten()} 单独看着，
     * 两者不许互相顶替——用行数当事实数会让「一条事实散成多行」变成记录上的数漂移。
     *
     * <p>构造即校验，没有「先建起来再检查」的中间态。
     */
    public record Accounting(int declared, int carried, int refused, int absent) {
        public Accounting {
            if (declared != carried + refused + absent) {
                throw new IllegalStateException("放弃清单对不上账：declared=" + declared + " != carried=" + carried
                        + " + refused=" + refused + " + absent=" + absent
                        + "——有一条事实落不进任何一档，这正是「少东西却说他没少」的入口");
            }
        }

        /** 启动摘要里那一行：四个数一起印，读者不必自己加。 */
        public String line() {
            return "abandoned-accounting declared=" + declared + " carried=" + carried
                    + " refused=" + refused + " absent=" + absent;
        }
    }

    public AbandonedFacts {
        reportable = List.copyOf(reportable);
        groupLevel = List.copyOf(groupLevel);
    }

    /**
     * 一条事实归到了哪儿：钉住的报表行（行名 = 模组 id）、要不要在明细里写「归不到唯一一件」的原因。
     *
     * @param rows 钉住的行名；空集合 = 一条件都证明不出来
     * @param why  为什么不是「唯一的、正常的」那一行；空串 = 正常归件（不需要额外解释）
     */
    private record Pin(List<String> rows, String why) {}

    /**
     * 一次分类的结果：钉住的行、被拒件的行、组级行，以及三个桶的条数。
     *
     * @param pinned       逐行的缺口（行名已保证是本次进运行期的模组 id）
     * @param refusedLines 归到被拒制品的原文
     * @param absentLines  一条件都归不到的组级原文（每行都写明「归不到哪个制品」与原因）
     * @param carried      归到已进运行期制品的**事实**条数（不是行数）
     * @param refused      归到被拒制品的事实条数
     * @param absent       归不到任何一件的事实条数
     */
    record Classification(
            List<HostRunner.Gap> pinned, List<String> refusedLines, List<String> absentLines,
            int carried, int refused, int absent) {

        Classification {
            pinned = List.copyOf(pinned);
            refusedLines = List.copyOf(refusedLines);
            absentLines = List.copyOf(absentLines);
        }

        /** 写进报表的行数：一条事实可能钉到多行（同一制品文件里两件模组）。 */
        int rowsWritten() {
            return pinned.size();
        }
    }

    /**
     * 合并五路事实。
     *
     * @param pipeline                 本次判决的管线（欠账与放弃注入的唯一产出方）
     * @param delivered                真的进了运行期的制品（{@code planned.mods()}）
     * @param hostGaps                 已并好的注入/适配面/能力/嵌套缺口（{@code HostLauncher} 那份 {@code combine} 的结果）
     * @param interfaceInjectionAbsent 接口注入表缺席时的原因；表在的时候为空
     * @param arbitrationBlocked       启动前仲裁拦下的条目，一条一行
     */
    public static AbandonedFacts of(
            LoaderPipeline pipeline,
            List<UmIr.Mod> delivered,
            List<HostRunner.Gap> hostGaps,
            Optional<String> interfaceInjectionAbsent,
            List<String> arbitrationBlocked) {
        Set<String> refusedArtifacts = new LinkedHashSet<>();
        for (LoaderPipeline.ArtifactOutcome outcome : pipeline.artifactOutcomes()) {
            if (outcome.refused()) {
                refusedArtifacts.add(outcome.artifact());
            }
        }
        Classification debts = classify(
                pipeline.debtEntries(), delivered, refusedArtifacts, pipeline.mixinsStrippedArtifacts());

        // 宿主缺口（注入/适配面/能力/嵌套那几路）走同一套判据：它们的 modId 同样可能不在本次的行集合里
        // （`scope=host` 的宿主级记账就是这一种）。此前它们被原样交出去，再由报表按 modId 找行——找不到就
        // 悄悄消失，于是「能力数据不落盘」这类事实在三处出口里一个字都没有。
        Map<String, String> deliveredIds = idsOf(delivered);
        List<HostRunner.Gap> pinned = new ArrayList<>();
        List<String> absentLines = new ArrayList<>(debts.absentLines());
        int carried = debts.carried();
        int absent = debts.absent();
        int hostCarried = 0;
        int hostAbsent = 0;
        for (HostRunner.Gap gap : hostGaps) {
            if (deliveredIds.containsKey(gap.modId())) {
                pinned.add(gap);
                hostCarried++;
                continue;
            }
            absentLines.add("归不到哪个制品：这条缺口写的是 mod=" + gap.modId()
                    + "，而本次进运行期的制品里没有这个标识（宿主级 scope=host 的记账、或逐件归属还没接进来）；"
                    + "它不挂任何一行，所以谁都不许因为它在账上就被算成「完全生效」 —— " + gap.line());
            hostAbsent++;
        }
        if (hostCarried + hostAbsent != hostGaps.size()) {
            throw new IllegalStateException("宿主缺口的分档与计数不符：进运行期 " + hostCarried + " 条 + 组级 "
                    + hostAbsent + " 条 != 交进来的 " + hostGaps.size() + " 条");
        }
        carried += hostCarried;
        absent += hostAbsent;
        List<HostRunner.Gap> reportable = new ArrayList<>(pinned);
        reportable.addAll(debts.pinned());
        // 钉住的行必须真的会落进某一行：报表按 modId 找行，找不到就等于这条事实蒸发。
        // 这条断言把「钉住」与「报表认不认」绑在一起——两处各算一遍才会出现「记录里有、行上无」。
        for (HostRunner.Gap each : reportable) {
            if (!deliveredIds.containsKey(each.modId())) {
                throw new IllegalStateException("这条缺口钉到的行不在本次进运行期的制品里: " + each.line()
                        + "；available=" + deliveredIds.keySet());
            }
        }

        interfaceInjectionAbsent.ifPresent(reason -> absentLines.add("归不到哪个制品：接口注入表缺席是装配面事实，"
                + "没有制品可指 —— " + reason));
        int absentWithInterface = absent + (interfaceInjectionAbsent.isPresent() ? 1 : 0);
        absentLines.addAll(arbitrationBlocked);
        int absentTotal = absentWithInterface + arbitrationBlocked.size();

        List<String> groupLevel = new ArrayList<>(debts.refusedLines());
        groupLevel.addAll(absentLines);
        // declared 是**交进来**的事实条数，由调用方那几批直接数出来，不是三个桶的和：
        // 用后者当 declared，这条断言就永远是恒等式，等于没查。
        int declared = hostGaps.size() + pipeline.debtEntries().size()
                + (interfaceInjectionAbsent.isPresent() ? 1 : 0) + arbitrationBlocked.size();
        Accounting accounting = new Accounting(declared, carried, debts.refused(), absentTotal);
        if (groupLevel.size() != debts.refused() + absentTotal) {
            throw new IllegalStateException(
                    "组级事实条数与 refused+absent 不符：" + groupLevel.size() + " vs " + (debts.refused() + absentTotal));
        }
        return new AbandonedFacts(reportable, groupLevel, accounting);
    }

    /**
     * 欠账逐条归件：**先按模组 id 钉行，再按制品文件名钉行，两样都钉不成才落组级**。
     *
     * <p>为什么次序是这个：报表的行名就是模组 id，所以「欠账自己写了模组 id」是比「按制品文件名反查」
     * 更直接、更不会错位的证据。此前的判据反过来——先要求制品文件名能落到一件**进运行期**的制品上，
     * 落不到就整条作废；而 {@code LoaderPipeline} 归件失败时给出的 {@code artifact} 恰恰是空串，
     * 于是「有模组 id、没有制品文件名」的那一类全部掉进 {@code absent}，它们所属的那一件照旧
     * {@code gaps=0} 并判 {@code FULLY_EFFECTIVE}——债在记录里，件在通过率里，两处互相不认。
     *
     * @param debts             本次欠账（{@link LoaderPipeline#debtEntries()}）
     * @param delivered         进运行期的制品（行名由它们的模组 id 定）
     * @param refusedArtifacts  被拒的制品文件名（只能记一行原文，不进制品行）
     * @param mixinsStripped    本次被「整批摘掉注入声明」动过的制品文件名（见 {@link LoaderPipeline#mixinsStrippedArtifacts()}）
     */
    static Classification classify(
            List<LoaderPipeline.Debt> debts,
            List<UmIr.Mod> delivered,
            Set<String> refusedArtifacts,
            List<String> mixinsStripped) {
        Map<String, String> deliveredIds = idsOf(delivered);
        Map<String, List<String>> idsByArtifact = new LinkedHashMap<>();
        for (UmIr.Mod mod : delivered) {
            List<String> ids = idsByArtifact.computeIfAbsent(mod.artifact().fileName(), unused -> new ArrayList<>());
            if (!ids.contains(mod.mod().id())) {
                ids.add(mod.mod().id());
            }
        }
        Set<String> strippedRows = new LinkedHashSet<>();
        for (String artifact : mixinsStripped) {
            strippedRows.addAll(idsByArtifact.getOrDefault(artifact, List.of()));
        }

        List<HostRunner.Gap> pinned = new ArrayList<>();
        List<String> refusedLines = new ArrayList<>();
        List<String> absentLines = new ArrayList<>();
        int carried = 0;
        int refused = 0;
        int absent = 0;
        for (LoaderPipeline.Debt debt : debts) {
            Pin pin = pinOf(debt, deliveredIds, idsByArtifact, strippedRows);
            if (!pin.rows().isEmpty()) {
                String declaration = pin.why().isEmpty() ? debt.line() : debt.line() + " ｜ " + pin.why();
                for (String row : pin.rows()) {
                    pinned.add(new HostRunner.Gap(debt.code(), row, declaration));
                }
                carried++;
                continue;
            }
            if (!debt.artifact().isBlank() && refusedArtifacts.contains(debt.artifact())) {
                refusedLines.add(debt.line() + " ｜ 这一件本次没进运行期，它的结论由它自己那一行 REFUSED 说");
                refused++;
                continue;
            }
            absentLines.add("归不到哪个制品：" + unattributableReason(debt, deliveredIds, mixinsStripped)
                    + " —— " + debt.line());
            absent++;
        }
        return new Classification(pinned, refusedLines, absentLines, carried, refused, absent);
    }

    /** 一条欠账能钉到哪些行；两样证据都没有就返回空的 {@link Pin}。 */
    private static Pin pinOf(
            LoaderPipeline.Debt debt,
            Map<String, String> deliveredIds,
            Map<String, List<String>> idsByArtifact,
            Set<String> strippedRows) {
        String modId = debt.modId();
        String artifact = debt.artifact();
        if (!modId.isBlank() && deliveredIds.containsKey(modId)) {
            if (!artifact.isBlank() && idsByArtifact.containsKey(artifact)) {
                // 正常形态：模组 id 与制品文件名都在，且 id 就在行集合里——不需要额外解释。
                return new Pin(List.of(modId), "");
            }
            return new Pin(List.of(modId), "本条欠账只写了模组 id=" + modId
                    + "、没写得出制品文件名（加载器归件那一步没能算出制品名），所以这条欠账按模组 id 钉到它自己那一行");
        }
        if (artifact.isBlank()) {
            if (!strippedRows.isEmpty()) {
                List<String> rows = new ArrayList<>(strippedRows);
                return new Pin(rows, "本条欠账既没写制品文件名、也没写模组 id（来源不明的能力缺口）；"
                        + "本次处置是把下面这些制品声明的注入整批摘掉，所以它们都受影响："
                        + String.join(",", mixinsStrippedOf(rows, idsByArtifact)));
            }
            return new Pin(List.of(), "");
        }
        List<String> ids = idsByArtifact.get(artifact);
        if (ids == null || ids.isEmpty()) {
            return new Pin(List.of(), "");
        }
        if (ids.size() == 1) {
            return new Pin(List.of(ids.get(0)), "本条欠账只写了制品文件名 " + artifact + "，按那一件里唯一的模组 id 钉行");
        }
        return new Pin(List.copyOf(ids), "制品 " + artifact + " 里有两件以上的模组（" + String.join(",", ids)
                + "），归不到唯一一件：同一条欠账同时记在它们各自那一行上，两行都不许再判「完全生效」");
    }

    /** 钉住的行名 → 它们所在的制品文件名（组级行的证据要能被人复核）。 */
    private static List<String> mixinsStrippedOf(List<String> rows, Map<String, List<String>> idsByArtifact) {
        List<String> artifacts = new ArrayList<>();
        for (Map.Entry<String, List<String>> each : idsByArtifact.entrySet()) {
            for (String id : each.getValue()) {
                if (rows.contains(id) && !artifacts.contains(each.getKey())) {
                    artifacts.add(each.getKey());
                }
            }
        }
        return artifacts;
    }

    /** 组级行的「为什么归不到」：必须说出我们手上有哪些证据、缺的是哪一条。 */
    private static String unattributableReason(
            LoaderPipeline.Debt debt, Map<String, String> deliveredIds, List<String> mixinsStripped) {
        if (!debt.artifact().isBlank()) {
            return "本条欠账写的制品 " + debt.artifact() + " 既不在本次进运行期的制品里、也不在被拒的制品里"
                    + "（模组 id=" + (debt.modId().isBlank() ? "（未写）" : debt.modId()) + "）";
        }
        if (!debt.modId().isBlank() && !deliveredIds.containsKey(debt.modId())) {
            return "本条欠账写的模组 id=" + debt.modId() + " 不在本次进运行期的制品里";
        }
        return "本条欠账既没写制品文件名、也没写模组 id"
                + (mixinsStripped.isEmpty()
                        ? "，而且本次没有「整批摘掉注入声明」的处置可供归件"
                        : "，本次摘过注入的制品也没有进运行期的");
    }

    /** 进运行期的制品 → 模组 id 集合（行名就是模组 id，这里是唯一一处把两样对起来的地方）。 */
    private static Map<String, String> idsOf(List<UmIr.Mod> delivered) {
        Map<String, String> ids = new LinkedHashMap<>();
        for (UmIr.Mod mod : delivered) {
            ids.put(mod.mod().id(), mod.artifact().fileName());
        }
        return ids;
    }
}
