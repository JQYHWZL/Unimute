package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * 整张拒绝码表的两向守卫：<b>登记的每个码都有产出点</b>，<b>产出的每个码都已登记</b>。
 *
 * <p>与 {@link ArgRefusalCodeAlignmentGuardTest} 的关系：那一族的产出面是「翻译点里各有一条 case」
 * （{@code ArgRefusalCode} → 常量），是同族内的对齐；这里量的是<b>整张表</b>——{@code docs/refusal-codes.json}
 * 的登记、{@code Refusals} / {@code CapabilityGapCodes} 的常量、{@code src/main/java} 里的产出点三者对上。
 * 判据不在这里重写一份：它调的是 {@link CodeTableReconciliation#run(Path)}，也就是
 * {@code scripts/reconcile-code-tables.sh} 跑的那一个入口。**两处各写一套判据，迟早分叉。**
 *
 * <p>四标签的失败行，读的人一眼知道该补哪一头：
 *
 * <ul>
 *   <li>{@code GUARD registered-only declared=true produced=false}——登记了，产品从不抛；</li>
 *   <li>{@code GUARD unregistered produced=true declared=false}——产出点在抛一个表里没有的码；</li>
 *   <li>{@code GUARD bare-literal declared=true produced=裸串}——产出点写的是字面量，码串有了第二处定义；</li>
 *   <li>{@code GUARD table-violation}——两张表互相挤占（事件码/台账码混进拒绝码表）。</li>
 * </ul>
 *
 * <p><b>为什么还留一张钉住的清单</b>：两侧各有几条的产出点/登记面坐落在本笔路径禁改的泳道
 * （{@code host/**}、{@code preflight/host/**}、{@code convert/GapLedger}），或需要改既有冻结用例才能收口。
 * 把它们写进 {@link #OPEN} 而不是静默跳过，是为了让「差多少、归谁」在代码里可读；判据按<b>相等</b>断，
 * 所以清单既不能悄悄变长（新漂移）也不能悄悄变短（有人补上了却不来撤条目）。
 */
class RefusalTableAlignmentGuardTest {

    /**
     * 还没收口的两向差异：码 → 产出点/登记面归哪条泳道。**每撤一条都必须是因为它真的补上了**。
     *
     * <p>triage：{@code REGISTERED_ONLY} 是「登记了、产品从不抛」，{@code UNREGISTERED} 是
     * 「产品在抛、表里没有」。
     */
    private static final Map<String, String> OPEN = Map.ofEntries(
            Map.entry(
                    "CRITICAL_DEPENDENCY_CONFLICT | REGISTERED_ONLY",
                    "产出点是 L5 的领域账本（host/arbitration/DomainLedger）：两件制品各持一套权威实现时拒绝；"
                            + "本笔禁改 host/**"),
            Map.entry(
                    "CROSS_PLATFORM_API_CONFLICT | REGISTERED_ONLY",
                    "产出点是 L3 的跨平台扫描（preflight/host/DualApiScanMain）：同一制品内双开两族 API 时拒绝；"
                            + "本笔禁改该泳道"),
            Map.entry(
                    "MAPPING_NAMESPACE_COLUMN_ABSENT | REGISTERED_ONLY",
                    "产出点是 L5 的映射表读取（host/MappingNamespaces，代码里已留交接注释：码登记在 L1、产出在 L5）"),
            Map.entry(
                    "REGISTRY_IDENTIFIER_REDECLARED | REGISTERED_ONLY",
                    "产出点是 L5 的注册装配（同一制品内重复注册）；跨制品的同 id 撞名走 REGISTRY_DUPLICATE，"
                            + "两者不是同一个码"),
            Map.entry(
                    "MC_VERSION_UNDECLARED | REGISTERED_ONLY",
                    "它是观察，不是缺口：既有用例 TargetVersionGateTest 明令它不许进缺口栏，正确归宿是观测码表；"
                            + "迁移要改那条冻结用例，须冻结笔"),
            Map.entry(
                    "REGISTRY_NOT_BOOTSTRAPPED | UNREGISTERED",
                    "声明面在 host/HostFailure（L5）：产出点是入口点调注册表时注册表还没建起来"));

    /**
     * 已登记但产出点还写着字面量的 13 处：登记侧归本笔，**改引用归各自泳道**（host/**、convert/**、
     * preflight/ 不在本笔路径里）。钉在这里是为了让「差多少、归谁」在代码里可读：
     * 一处改完就必须从这里撤掉，多出来的即红。
     */
    private static final Map<String, String> PENDING_LITERAL_SWAP = Map.ofEntries(
            Map.entry("MOD_CLASS_LINK_FAILED @src/main/java/dev/unimute/host/HostFailure.java:31", "L5（host/**）"),
            Map.entry("MOD_CLASS_INIT_FAILED @src/main/java/dev/unimute/host/HostFailure.java:33", "L5（host/**）"),
            Map.entry("MOD_CLASS_BYTES_UNREADABLE @src/main/java/dev/unimute/host/HostFailure.java:41", "L5（host/**）"),
            Map.entry("ENTRYPOINT_UNEXPECTED_FAILURE @src/main/java/dev/unimute/host/HostFailure.java:48", "L5（host/**）"),
            Map.entry("HOOK_MEMBER_NOT_PUBLIC @src/main/java/dev/unimute/host/HostFailure.java:77", "L5（host/**）"),
            Map.entry("ENTRYPOINT_METHOD_ABSENT @src/main/java/dev/unimute/host/HostFailure.java:89", "L5（host/**）"),
            Map.entry("ENTRYPOINT_INVOCATION_FAILED @src/main/java/dev/unimute/host/HostFailure.java:95", "L5（host/**）"),
            Map.entry("ENTRYPOINT_DESCRIPTOR_MALFORMED @src/main/java/dev/unimute/host/HostFailure.java:97", "L5（host/**）"),
            Map.entry("REGISTRY_NOT_BOOTSTRAPPED @src/main/java/dev/unimute/host/HostFailure.java:128", "L5（host/**）"),
            Map.entry("ENTRYPOINT_ARGUMENT_SOURCE_MISSING @src/main/java/dev/unimute/host/HostFailure.java:134",
                    "L5（host/**）"),
            Map.entry("ENTRYPOINT_DESCRIPTOR_MALFORMED @src/main/java/dev/unimute/preflight/EntrypointArgumentPreflight.java:48", "preflight/（待定）"),
            Map.entry("PACKAGE_LOCK_MISMATCH @src/main/java/dev/unimute/convert/nativepackage/NativeCodes.java:15",
                    "L2（convert/**）"),
            Map.entry("DECLARE_SCHEMA_UNSUPPORTED @src/main/java/dev/unimute/convert/nativepackage/NativeCodes.java:18",
                    "L2（convert/**）"));

    @Test
    void everyDeclaredCodeHasAProductionPoint() throws IOException {
        CodeTableReconciliation.Report report = reconcile();

        Set<String> observed = new TreeSet<>();
        report.noProductionPoint.forEach(finding -> observed.add(finding.code() + " | REGISTERED_ONLY"));
        report.testOnly.forEach(finding -> observed.add(finding.code() + " | REGISTERED_ONLY"));

        Set<String> open = new TreeSet<>(OPEN.keySet());
        open.removeIf(key -> key.endsWith("| UNREGISTERED"));
        assertEquals(
                open,
                observed,
                () -> "GUARD registered-only declared=true produced=false —— 登记了但产品从不抛。"
                        + "多出来的要补产出点或（带理由地）删登记，钉住的条目补上了就撤掉它：observed="
                        + observed + " pinned=" + open);
    }

    @Test
    void everyProducedCodeIsRegistered() throws IOException {
        CodeTableReconciliation.Report report = reconcile();

        Set<String> observed = new TreeSet<>();
        report.unregisteredProduction.forEach(finding -> observed.add(finding.code() + " | UNREGISTERED"));

        Set<String> open = new TreeSet<>(OPEN.keySet());
        open.removeIf(key -> key.endsWith("| REGISTERED_ONLY"));
        assertEquals(
                open,
                observed,
                () -> "GUARD unregistered produced=true declared=false —— 产出点在抛一个表里没有的码，"
                        + "报表会把它算成未登记码，一条真实拒绝就这么消失在「其它」里：observed="
                        + observed + " pinned=" + open);
    }

    @Test
    void productionSitesReferenceConstantsNotBareStrings() throws IOException {
        CodeTableReconciliation.Report report = reconcile();

        Set<String> observed = new TreeSet<>(report.bareLiterals.stream()
                .map(finding -> finding.code() + " @" + finding.source())
                .toList());
        assertEquals(
                new TreeSet<>(PENDING_LITERAL_SWAP.keySet()),
                observed,
                () -> "GUARD bare-literal declared=true produced=裸串 —— 生产点把码写成了字面量，"
                        + "同一个码于是有了两处定义。多出来的要改成引用常量（Refusals.X），"
                        + "钉住的 13 处改完就撤掉它: observed=" + observed);
    }

    @Test
    void tablesDoNotBorrowEachOtherRegistrations() throws IOException {
        CodeTableReconciliation.Report report = reconcile();

        assertTrue(
                report.violations.isEmpty(),
                () -> "GUARD table-violation —— 两张表互相挤占：事件码/台账码进了拒绝码表会把通过率的分母判死，"
                        + "反过来拒绝码被当成台账码则不进统计: " + report.violations);
    }

    /**
     * 缺口族两向：每个族都有码（登记面），每个族都有至少一条<strong>有产出点</strong>的码（产出面）。
     *
     * <p>这一条是本笔的重点：{@code Family} 的 24 个常量此前只被登记进家族表，产品从不读它——
     * 于是「这笔债归哪一栏修」算出来却没到任何输出里。补了产出点（缺口行带 {@code family=}）之后，
     * 族与产出点之间才有了可核的关系。
     */
    @Test
    void everyGapFamilyIsBothRegisteredAndReachableFromAProductionPoint() throws IOException {
        CodeTableReconciliation.Report report = reconcile();
        Set<String> unproduced = new TreeSet<>();
        report.noProductionPoint.forEach(finding -> unproduced.add(finding.code()));
        report.testOnly.forEach(finding -> unproduced.add(finding.code()));

        List<String> empty = new java.util.ArrayList<>();
        List<String> unreachable = new java.util.ArrayList<>();
        for (CapabilityGapCodes.Family family : CapabilityGapCodes.Family.values()) {
            Set<String> codes = CapabilityGapCodes.codesOf(family);
            if (codes.isEmpty()) {
                empty.add(family.name());
                continue;
            }
            if (codes.stream().allMatch(unproduced::contains)) {
                unreachable.add(family.name() + "=" + codes);
            }
        }
        assertTrue(
                empty.isEmpty(),
                () -> "GUARD registered-only family=<" + empty + "> declared=true produced=false —— "
                        + "家族常量登记了，但它下面一个码都没有：空族是给「曾经有、现在没有」留的名字，"
                        + "撤掉它或者把码归回来");
        assertTrue(
                unreachable.isEmpty(),
                () -> "GUARD registered-only family=<" + unreachable + "> declared=true produced=false —— "
                        + "这一族里的每个码都没有产品产出点，等于这一族永远不会出现在任何拒绝行上");
    }

    /**
     * 族要真的到输出里：每个族取一条码，产一条缺口拒绝，读它打印出来的那一行。
     *
     * <p>这是「产出点」的第二个含义——上面那条验的是族里有码在真实路径上被抛，
     * 这条验的是被抛出来时族<b>跟着码一起出现</b>。缺了这一段，族表又只是登记。
     */
    @Test
    void gapLineCarriesItsFamily() {
        Map<String, String> missing = new TreeMap<>();
        for (CapabilityGapCodes.Family family : CapabilityGapCodes.Family.values()) {
            Set<String> codes = CapabilityGapCodes.codesOf(family);
            if (codes.isEmpty()) {
                continue;
            }
            String code = codes.iterator().next();
            // 直接造记录而不是走 Refusals.capabilityGap：那条路在视野不全时会把码降级成对手码，
            // 于是这条用例验的就不是「族跟不跟着码走」，而是降级表。判据要只留一个变量。
            LoadRefusal refusal = new LoadRefusal(
                    code,
                    "article.jar",
                    "CLS-005",
                    "守卫用例造的一条缺口记录，用来核对缺口行里的 family 分量（查过：familyOf 按码表查）",
                    new Attribution.LoaderInternal("refusal-table-guard", "每一条缺口行都要说清这笔债归哪一栏修", true),
                    false);
            String line = refusal.toString();
            if (!line.contains("family=" + family.name() + ":" + CapabilityGapCodes.laneOf(family))) {
                missing.put(family.name(), line);
            }
        }
        assertTrue(
                missing.isEmpty(),
                () -> "GUARD family-unproduced —— 缺口行的 family 分量没印出来，族表就还只是登记: " + missing);
    }

    private static CodeTableReconciliation.Report reconcile() throws IOException {
        CodeTableReconciliation.Report report = CodeTableReconciliation.run(repositoryRoot());
        assertFalse(report.mainFiles == 0, "一个源文件都没扫到：零差异是假绿");
        return report;
    }

    private static Path repositoryRoot() throws IOException {
        Path candidate = Path.of("").toAbsolutePath().normalize();
        while (candidate != null) {
            if (Files.isRegularFile(candidate.resolve("docs/refusal-codes.json"))) {
                return candidate;
            }
            candidate = candidate.getParent();
        }
        throw new IllegalStateException(
                "从 " + Path.of("").toAbsolutePath() + " 往上找不到仓库根（docs/refusal-codes.json）");
    }
}
