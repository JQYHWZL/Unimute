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
 * <p>产品启动路径（{@code HostLauncher.assemble}）此前只把注入台账、适配面缺口、落地缺口并进报告，
 * 而 {@link LoaderPipeline#unmappedDebts()} 与 {@link LoaderPipeline#abandonedInjections()} 这两路
 * ——正是「我们摘掉了一整块 mixin 配置继续加载」的那两路——在产品面**零读者**：唯一读者是 CLI
 * （{@code LoaderMain}）。于是玩家少一整块功能，而启动摘要、{@code unimute-report.json}、Mods 屏
 * 三处都说「没有放弃任何东西」。
 *
 * <h2>写入方断言：{@code declared == carried + refused + absent}</h2>
 *
 * <p>四个数在同一刻、由同一个方法算出来，任何一条事实落不进三个桶里（或落进两个），这里直接抛——
 * 抛比加一个给人看的布尔可靠：布尔忘了查就等于没查，而这条不变式正是「少东西却说他没少」的入口。
 *
 * <ul>
 *   <li>{@code carried}：归到**已进运行期**的制品上——并进那一行，三个出口读同一份 {@code LoadReport}；</li>
 *   <li>{@code refused}：归到**被拒**的制品上——那一行本身就是 {@code REFUSED}，这里只留一行原文；</li>
 *   <li>{@code absent}：归不到任何一件（组级事实）或本来就没有制品（接口注入表缺席、仲裁拦截）。</li>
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
     * 合并五路事实。
     *
     * @param pipeline               本次判决的管线（欠账与放弃注入的唯一产出方）
     * @param delivered              真的进了运行期的制品（{@code planned.mods()}）
     * @param hostGaps               已并好的注入/适配面/能力/嵌套缺口（{@code HostLauncher} 那份 {@code combine} 的结果）
     * @param interfaceInjectionAbsent 接口注入表缺席时的原因；表在的时候为空
     * @param arbitrationBlocked     启动前仲裁拦下的条目，一条一行
     */
    public static AbandonedFacts of(
            LoaderPipeline pipeline,
            List<UmIr.Mod> delivered,
            List<HostRunner.Gap> hostGaps,
            Optional<String> interfaceInjectionAbsent,
            List<String> arbitrationBlocked) {
        Set<String> deliveredArtifacts = new LinkedHashSet<>();
        // 制品名 → 唯一 modId（两件制品声明同一个 id 时归不到唯一一件，取不到就记组级）。
        Map<String, String> modIdOfArtifact = new LinkedHashMap<>();
        for (UmIr.Mod mod : delivered) {
            String artifact = mod.artifact().fileName();
            deliveredArtifacts.add(artifact);
            modIdOfArtifact.merge(artifact, mod.mod().id(), (first, second) -> first.equals(second) ? first : "");
        }
        Set<String> refusedArtifacts = new LinkedHashSet<>();
        for (LoaderPipeline.ArtifactOutcome outcome : pipeline.artifactOutcomes()) {
            if (outcome.refused()) {
                refusedArtifacts.add(outcome.artifact());
            }
        }

        List<HostRunner.Gap> reportable = new ArrayList<>(hostGaps);
        int carried = hostGaps.size();
        List<String> refusedLines = new ArrayList<>();
        List<String> absentLines = new ArrayList<>();
        int refused = 0;
        int absent = 0;
        for (LoaderPipeline.Debt debt : pipeline.debtEntries()) {
            String artifact = debt.artifact();
            if (!artifact.isBlank() && deliveredArtifacts.contains(artifact)) {
                String modId = debt.modId().isBlank() ? modIdOfArtifact.getOrDefault(artifact, "") : debt.modId();
                if (modId.isBlank()) {
                    // 归得到制品、归不到唯一一个模组 id：报告按 modId 挂行，硬挂会让两行各说一遍同一条事实。
                    absentLines.add(debt.line());
                    absent++;
                    continue;
                }
                reportable.add(new HostRunner.Gap(debt.code(), modId, debt.line()));
                carried++;
                continue;
            }
            if (!artifact.isBlank() && refusedArtifacts.contains(artifact)) {
                refusedLines.add(debt.line());
                refused++;
                continue;
            }
            absentLines.add(debt.line());
            absent++;
        }
        interfaceInjectionAbsent.ifPresent(reason -> {
            // 这一路没有制品：它是我们自己的装配面（Forge 的 IForge* 家族一个都没补进原版类）。
            absentLines.add(reason);
        });
        int absentWithInterface = absent + (interfaceInjectionAbsent.isPresent() ? 1 : 0);
        absentLines.addAll(arbitrationBlocked);
        int absentTotal = absentWithInterface + arbitrationBlocked.size();

        List<String> groupLevel = new ArrayList<>(refusedLines);
        groupLevel.addAll(absentLines);
        // declared 是**交进来**的事实条数，由调用方那几批直接数出来，不是三个桶的和：
        // 用后者当 declared，这条断言就永远是恒等式，等于没查。
        int declared = hostGaps.size() + pipeline.debtEntries().size()
                + (interfaceInjectionAbsent.isPresent() ? 1 : 0) + arbitrationBlocked.size();
        Accounting accounting = new Accounting(declared, carried, refused, absentTotal);
        if (reportable.size() != carried) {
            throw new IllegalStateException(
                    "并进制品行的事实条数与 carried 档不符：" + reportable.size() + " vs " + carried);
        }
        if (groupLevel.size() != refused + absentTotal) {
            throw new IllegalStateException(
                    "组级事实条数与 refused+absent 不符：" + groupLevel.size() + " vs " + (refused + absentTotal));
        }
        return new AbandonedFacts(reportable, groupLevel, accounting);
    }
}
