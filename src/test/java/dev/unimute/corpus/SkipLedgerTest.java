package dev.unimute.corpus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.contract.ClauseRegistry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 「输入没到就跳过」必须在册：{@code src/test} 里每一个 {@code assumeTrue}/{@code assumeFalse} 调用点，
 * 要么登记在这里，要么这条闸门红。
 *
 * <h2>为什么要有这道闸</h2>
 *
 * <p>2026-12-20 那条 T-01 是这么来的：七条真实宿主用例靠 {@code ~/.capy/work/host-jar/} 这个
 * <b>本机遗留目录</b>当输入，CI 从不创建它，于是 {@code assumeTrue} 恒假、永久 SKIPPED；
 * 而报表上只有一行 skipped ——「没跑」与「验过了」在计数里长得一模一样。同一形态在本仓历史上
 * 至少出现过三次（UNIM-204 G-1 的 23 条、G-2 的 15 条、T-01 的 7 条）。修一条、长三条的原因是
 * <b>跳过本身没有任何成本</b>：加一行 {@code assumeTrue} 就绿了，没人会注意到少的是一条判据。
 *
 * <p>所以这里给跳过定价，三条规矩：
 *
 * <ol>
 *   <li><b>登记制</b>：每个跳过点所在的文件必须在 {@link #REGISTERED} 里，写明它为什么可以跳过、
 *       以及跳过时打出的那一行痕迹。新增的跳过点没登记 → 红。</li>
 *   <li><b>可计数</b>：登记的那一行痕迹（{@link Site#marker()}）必须原样出现在该文件里。
 *       {@code grep -c} 得到的就是「这一轮没跑的条数」，不必下 artifact、不必读 XML。</li>
 *   <li><b>棘轮</b>：{@link Kind#MIGRATION} 是债——本该改成硬红或改读随仓输入的跳过。
 *       条数只许降不许升；降了要把 {@link #MIGRATION_MAX} 一起改下去，涨了必须写进报告。</li>
 * </ol>
 *
 * <p>这条闸门**不判断**登记的跳过对不对（那要看具体输入）。它保证的是：任何一次「这次没验」都能
 * 从构建日志里数出来，并且新加一个跳过必须有人签字。
 */
class SkipLedgerTest {

    private static final Path REPOSITORY = ClauseRegistry.resolveRepositoryRoot();

    private static final Path TEST_ROOT = REPOSITORY.resolve("src/test");

    /** 本类自己不参与扫描：它用正则描述这些调用，那几行不是跳过点。 */
    private static final String SELF = "src/test/java/dev/unimute/corpus/SkipLedgerTest.java";

    /** 跳过的三种身份。 */
    enum Kind {
        /**
         * 机器可 grep 的「这一轮没跑到」：输入缺席时跳过，但打一行固定的痕迹行。
         *
         * <p>只有 1.21.1 那族配得上它——CI 里确实没有该版本语料，拿 STRICT 去要求只会让红变成噪音。
         */
        DECLARED_ABSENT,
        /** 跳过机制本身（{@link RealCorpus#skipAbsent1211} 这类唯一入口），不是某个具体用例的缺席。 */
        MECHANISM,
        /** 债：本该硬红、或本该改读随仓输入。条数棘轮只许降不许升。 */
        MIGRATION
    }

    /**
     * 一个登记过的跳过点。
     *
     * @param path   相对仓根的路径（{@code src/test/java/…}）
     * @param marker 跳过消息里必须出现的那一段原文：让「没跑」在日志里可数
     * @param why    为什么它可以跳过 / 这笔债等谁还
     */
    record Site(String path, Kind kind, String marker, String why) {}

    /**
     * 在册清单。加一条之前先问一句：<b>这件输入真的不可能在 CI 里出现吗？</b>
     * 能出现就让它红（{@code RealHostInputs}/{@code RealCorpus.require*}），别登记。
     */
    private static final List<Site> REGISTERED = List.of(
            new Site(
                    "src/test/java/dev/unimute/corpus/RealCorpus.java",
                    Kind.MECHANISM,
                    "CORPUS_ABSENT",
                    "1.21.1 族的唯一缺席出口：打一行 CORPUS_ABSENT 再跳过，条数只许降不许升"),
            new Site(
                    "src/test/java/dev/unimute/convert/Corpus1201ProductionPathTest.java",
                    Kind.DECLARED_ABSENT,
                    "CORPUS_ABSENT",
                    "语料台账缺席时跳过，但痕迹行带 CORPUS_ABSENT，可从日志数出来"),
            new Site(
                    "src/test/java/dev/unimute/convert/DependenciesReconcileRealArtifactTest.java",
                    Kind.DECLARED_ABSENT,
                    "corpus-absent",
                    "候选制品一处都没有时跳过；痕迹行 corpus-absent 列出两个查找位置"),
            new Site(
                    "src/test/java/dev/unimute/convert/NestedModulesRecursiveTest.java",
                    Kind.MIGRATION,
                    "corpus-absent",
                    "读的是写死的 ~/.capy/work/corpus1201/<文件名>，该改成 RealCorpus.requireArtifact（缺件即红）"),
            new Site(
                    "src/test/java/dev/unimute/convert/TinyNamespaceGuardTest.java",
                    Kind.MIGRATION,
                    "SRG_TABLE_GUARD UNVERIFIED",
                    "srg→intermediary 表就在 libs/maps/srg-intermediary-a11f5271.tiny，该改成读随仓表 + 缺则红"),
            new Site(
                    "src/test/java/dev/unimute/host/builtin/CommandRegisterHookTest.java",
                    Kind.MIGRATION,
                    "迁移到 src/gameTest 后由 BootstrappedGameTest 提供环境再启用",
                    "assumeTrue(false)：这条用例永远不跑。归宿是 src/gameTest（注册表 <clinit> 规矩），迁不动就该删"),
            new Site(
                    "src/test/java/dev/unimute/host/HostNamespaceOwnershipTest.java",
                    Kind.MIGRATION,
                    "未验（不是通过）",
                    "库 jar 缺席时跳过；库根已统一到 RealHostInputs.libraries()，CI 的 build 作业一定先跑 fetch-mojang-inputs.sh，该改成红"),
            new Site(
                    "src/test/java/dev/unimute/boot/EntryGameDirectoryJudgementTest.java",
                    Kind.DECLARED_ABSENT,
                    "只有 Windows 有「非法路径字符」这一档",
                    "「路径写法非法」只在 Windows 上可构造（冒号等保留字符）；POSIX 上任何字节串都是合法文件名，这条判据在那个平台没有对应输入"),
            new Site(
                    "src/test/java/dev/unimute/boot/EntryChildProcessVerdictTest.java",
                    Kind.DECLARED_ABSENT,
                    "POSIX 命令行上没有可构造的非法路径字符",
                    "同上：子进程判决里「非法 --gameDir」这一档的输入只在 Windows 上存在"),
            new Site(
                    "src/test/java/dev/unimute/host/SignatureMappingTest.java",
                    Kind.DECLARED_ABSENT,
                    "真实 jar 里找不到",
                    "语料里确实没有带签名/点式内部类签名的样本，这是「料里没有」不是「环境没配」"),
            new Site(
                    "src/test/java/dev/unimute/preflight/version/FetchedTablesStayOutOfTheShippedDirectoryTest.java",
                    Kind.MIGRATION,
                    "本机没跑过 scripts/fetch-mojang-inputs.sh",
                    "CI 的 build 作业第一步就跑那个脚本，缺席只可能是环境坏了 ⇒ 该改成红"));

    /** 迁移债上限：只许降不许升。降了请把这个数一起改小，涨了要在报告里写明理由。 */
    private static final int MIGRATION_MAX = 5;

    /** 跳过点的调用形态。行首是 {@code *} / {@code //} / {@code /*} 的行是注释，不算。 */
    private static final Pattern CALL = Pattern.compile("\\b(assumeTrue|assumeFalse)\\s*\\(");

    @Test
    void everySkipSiteIsRegisteredWithACountableMarker() throws IOException {
        Set<String> unregistered = new TreeSet<>();
        List<String> missingMarkers = new ArrayList<>();
        for (Path file : javaSources()) {
            String relative = REPOSITORY.relativize(file).toString().replace('\\', '/');
            if (relative.equals(SELF)) {
                continue;
            }
            String source = Files.readString(file);
            if (!hasSkipCall(source)) {
                continue;
            }
            Site site = siteFor(relative);
            if (site == null) {
                unregistered.add(relative);
                continue;
            }
            if (!source.contains(site.marker())) {
                missingMarkers.add(relative + " 的跳过消息里没有痕迹行 \"" + site.marker() + "\"");
            }
        }
        assertEquals(Set.of(), unregistered, "这些文件里有 assumeTrue/assumeFalse 却没登记："
                + "跳过是「这次没验」，必须有人签字。两条合法出路：① 改成硬失败（缺输入就红，"
                + "失败信息里写清缺什么、怎么产，抄 RealHostInputs / RealCorpus.require1201）；"
                + "② 确实只能在某个环境里缺席时，登记到 SkipLedgerTest.REGISTERED 并让跳过消息带一段"
                + "可以被 grep 的痕迹行。不许第三种（静默跳过）。");
        assertEquals(List.of(), missingMarkers, "登记的跳过必须打得出那行痕迹："
                + "没有痕迹行，跳过在日志里就数与不出，等于没登记。实际 " + missingMarkers);
    }

    @Test
    void ledgerHasNoStaleEntry() throws IOException {
        Set<String> live = new LinkedHashSet<>();
        for (Path file : javaSources()) {
            String relative = REPOSITORY.relativize(file).toString().replace('\\', '/');
            if (relative.equals(SELF)) {
                continue;
            }
            if (hasSkipCall(Files.readString(file))) {
                live.add(relative);
            }
        }
        List<String> stale = new ArrayList<>();
        for (Site site : REGISTERED) {
            if (!Files.isRegularFile(REPOSITORY.resolve(site.path()))) {
                stale.add(site.path() + "（文件已不存在）");
            } else if (!live.contains(site.path())) {
                stale.add(site.path() + "（文件里已经没有跳过点了）");
            }
        }
        assertEquals(List.of(), stale, "在册但已无跳过点：登记表要与事实一致，否则它记的是一份历史"
                + "而不是现状。请把这几条从 REGISTERED 里删掉。实际 " + stale);
    }

    @Test
    void migrationDebtDoesNotGrow() {
        long debt = REGISTERED.stream().filter(site -> site.kind() == Kind.MIGRATION).count();
        assertTrue(
                debt <= MIGRATION_MAX,
                "跳过债涨了：" + debt + " > 上限 " + MIGRATION_MAX
                        + "。加一条 MIGRATION 等于承认「又多了一条这次不验的判据」，"
                        + "要么把它改成硬红，要么显式把 MIGRATION_MAX 调上去并在报告里写明为什么。");
        System.out.println("SKIP_LEDGER files=" + REGISTERED.size()
                + " mechanism=" + count(Kind.MECHANISM)
                + " declared-absent=" + count(Kind.DECLARED_ABSENT)
                + " migration=" + debt
                + " migration-max=" + MIGRATION_MAX);
    }

    private static long count(Kind kind) {
        return REGISTERED.stream().filter(site -> site.kind() == kind).count();
    }

    private static Site siteFor(String relative) {
        for (Site site : REGISTERED) {
            if (site.path().equals(relative)) {
                return site;
            }
        }
        return null;
    }

    /** 有没有真的调用（不是注释里提到 {@code assumeTrue}）。 */
    private static boolean hasSkipCall(String source) {
        for (String line : source.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("*") || trimmed.startsWith("//") || trimmed.startsWith("/*")) {
                continue;
            }
            Matcher matcher = CALL.matcher(line);
            if (matcher.find()) {
                return true;
            }
        }
        return false;
    }

    private static List<Path> javaSources() throws IOException {
        try (Stream<Path> walk = Files.walk(TEST_ROOT)) {
            return walk.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .sorted()
                    .toList();
        }
    }
}
