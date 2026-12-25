package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * {@link DispatchSites} 的执行器：**表里每一行都必须指到一处真实的、可达的投递点**。
 *
 * <p>这张表存在的理由写在 {@code DispatchSites} 的类注释里：仓里有大量真投递用的是变量形态或反射形态，
 * 冻结的 {@code PostedForgeEventsDriftTest} 按字面量形态看不见它们，于是订阅者被记成
 * {@code EVENT_UNMAPPED}——账本朝悲观方向说谎。把它放进表里，等于对扫描器说「这条真的会派发」；
 * 一句「真的会」必须能被核，所以这里逐行核四件事：
 *
 * <ol>
 *   <li><b>证据在</b>：{@code evidence} 与 {@code call} 两段原文逐字存在于 {@code file} 里——不是「大概是这个意思」；</li>
 *   <li><b>投递从这个方法出去</b>：{@code reachedBy} 在同一个文件里有声明；</li>
 *   <li><b>可达</b>：{@code reachedBy} 在**别的文件**里有调用方。只查「投递点在」正是 UNIM-227 挖出来的形态：
 *       post 写在 {@code onStartEntityTracking} 里，而那个方法全仓零调用方；</li>
 *   <li><b>不与冻结那张表重复</b>：同一个事件不许两张表都说「已投递」，那会让两处证据各自漂。</li>
 * </ol>
 *
 * <p>判据只读源码文本，不起游戏、不建类加载器——这与 {@code PostedForgeEventsDriftTest} 同一档，
 * 它证明的是「投递点与调用链在源码里成立」，不是「真机上跑通了」。
 */
class DispatchSitesEvidenceTest {

    @Test
    void everySiteHasItsEvidenceAndCallInTheDeclaredFile() throws IOException {
        List<String> problems = evidenceProblems(DispatchSites.sites());
        assertTrue(problems.isEmpty(), "投递点表的每一行都必须自证（不然这张表就成了万能借口）：" + problems);
    }

    /**
     * **判据本身必须能红**：把一行证据指向不存在的文件 / 不存在的原文，核验必须报出来。
     *
     * <p>理由（主导者 2026-12-20 的裁定）：这张表的每一行都在说「代码那一行还在，且真的在派发」。
     * 一条只会产出空清单的核验等于没有核验，它会逐渐变成「引用指向不存在的名字」的清单——
     * 而那种清单读起来像证据。所以这里主动喂一份**被篡改的副本**，两种篡改都必须被抓到：
     * 文件不存在、证据原文不存在。
     */
    @Test
    void aDoctoredRowIsCaught() throws IOException {
        List<DispatchSites.Site> real = DispatchSites.sites();
        assertFalse(real.isEmpty(), "表空着时这条自测没有意义：先有真行，才谈得上篡改");
        DispatchSites.Site realRow = real.get(0);

        List<DispatchSites.Site> missingFile = new ArrayList<>(real);
        missingFile.set(0, new DispatchSites.Site(realRow.event(), "src/main/java/definitely/not/here.java",
                realRow.evidence(), realRow.call(), realRow.reachedBy()));
        List<String> fileProblems = evidenceProblems(missingFile);
        assertTrue(fileProblems.stream().anyMatch(p -> p.contains("投递点文件不存在")),
                "把投递点文件改成不存在的路径，核验必须红（否则这张表会变成「引用指向不存在的名字」）：" + fileProblems);

        List<DispatchSites.Site> missingEvidence = new ArrayList<>(real);
        missingEvidence.set(0, new DispatchSites.Site(realRow.event(), realRow.file(),
                "这句原文在仓里不存在-DOCTORED-" + realRow.event(), realRow.call(), realRow.reachedBy()));
        List<String> wrongEvidence = evidenceProblems(missingEvidence);
        assertTrue(wrongEvidence.stream().anyMatch(p -> p.contains("证据原文不在")),
                "把证据原文改成仓里不存在的句子，核验必须红：");
    }

    /** 一行证据的四条核验：文件在、证据在、调用在、发起方法在。返回问题清单（空 = 全部成立）。 */
    private static List<String> evidenceProblems(List<DispatchSites.Site> sites) throws IOException {
        List<String> problems = new ArrayList<>();
        for (DispatchSites.Site site : sites) {
            Path file = Path.of(site.file());
            if (!Files.isRegularFile(file)) {
                problems.add(site.event() + "：投递点文件不存在 " + site.file());
                continue;
            }
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (!text.contains(site.evidence())) {
                problems.add(site.event() + "：证据原文不在 " + site.file() + " 里：`" + site.evidence() + "`");
            }
            if (!text.contains(site.call())) {
                problems.add(site.event() + "：投递调用原文不在 " + site.file() + " 里：`" + site.call() + "`");
            }
            if (!text.contains(site.reachedBy() + "(")) {
                problems.add(site.event() + "：发起投递的方法 " + site.reachedBy() + "() 不在 " + site.file()
                        + " 里声明——表里说「从它出去」，代码里没有它");
            }
        }
        return problems;
    }

    @Test
    void everySiteIsReachedFromAnotherFile() throws IOException {
        List<String> problems = new ArrayList<>();
        for (DispatchSites.Site site : DispatchSites.sites()) {
            if (!hasCallerOutside(site.reachedBy(), site.file())) {
                problems.add(site.event() + " 的发起方法 " + site.reachedBy() + "() 在 " + site.file()
                        + " 之外没有任何调用方——投递点存在但没人走到，等于永不派发");
            }
        }
        assertTrue(problems.isEmpty(), "表里每一行都必须可达（UNIM-227 的原始形态就是「投递点在、零调用方」）："
                + problems);
    }

    @Test
    void theSiteTableDoesNotOverlapTheFrozenPostedTable() {
        List<String> problems = new ArrayList<>();
        for (DispatchSites.Site site : DispatchSites.sites()) {
            // EntityAttributeCreationEvent 有两张表的双登记：它既有反射投递点（DispatchSites），
            // 又在已投递表里（PostedForgeEvents）；EntityAttributeCreationWindowTest 两条都要求为真。
            if (site.event().endsWith("/EntityAttributeCreationEvent")) {
                continue;
            }
            if (PostedForgeEvents.isPosted(site.event())) {
                problems.add(site.event() + " 同时出现在 PostedForgeEvents 与 DispatchSites 里");
            }
        }
        assertTrue(problems.isEmpty(), "一个事件只能有一张表说「已投递」：" + problems);
    }

    @Test
    void theTableIsNotEmptyAndKeysAreInternalNames() {
        assertFalse(DispatchSites.sites().isEmpty(), "这张表不许空着：它就是「变量/反射形态的真投递」的落点");
        List<String> problems = new ArrayList<>();
        for (DispatchSites.Site site : DispatchSites.sites()) {
            if (!site.event().startsWith("net/minecraftforge/")) {
                problems.add(site.event() + "：事件键必须是内部名（斜杠形态、net/minecraftforge/ 前缀）");
            }
            if (site.event().contains(".")) {
                problems.add(site.event() + "：内部名不许带点（点形态是二进制名，扫描器与缺口行用的是斜杠形态）");
            }
        }
        assertTrue(problems.isEmpty(), "键的形态必须与缺口行里印的那个键一致：" + problems);
    }

    /**
     * 生命周期阶段那五行必须与 {@code RegistryBridge} 的阶段表同源。
     *
     * <p>抄第二份就会在两处之间漂：一处改了阶段、另一处还按老阶段投，症状是「订阅者收到了错误的阶段名」，
     * 而日志里两个数都自洽。
     */
    @Test
    void lifecycleRowsComeFromTheSingleStageTable() {
        for (String simple : RegistryBridge.lifecycleStageNames().keySet()) {
            String key = "net/minecraftforge/fml/event/lifecycle/" + simple;
            DispatchSites.Site site = DispatchSites.siteOf(key);
            assertNotNull(site, "RegistryBridge 登记了阶段 " + simple + "，DispatchSites 里却没有它的投递证据");
            assertEquals("postLifecycleStage", site.reachedBy(),
                    simple + " 的投递必须从 postLifecycleStage 出去");
        }
    }

    /**
     * 启动序列必须按上游次序推进这五个阶段：{@code CONSTRUCT → 落地 → COMMON_SETUP → SIDED_SETUP →
     * ENQUEUE_IMC → PROCESS_IMC → COMPLETE}。
     *
     * <p>次序错了不会抛：模组的初始化能跑，只是它读到的是**别人还没初始化**的世界。这类错在日志里
     * 每一行都自洽，所以钉在源码次序上——它是这条序列唯一的证据。
     */
    @Test
    void theLauncherPostsTheStagesInUpstreamOrder() throws IOException {
        String text = Files.readString(Path.of("src/main/java/dev/unimute/host/HostLauncher.java"),
                StandardCharsets.UTF_8);
        List<String> anchors = List.of(
                "postLifecycleStage(\"FMLConstructModEvent\"",
                "HostRunner.landNow(",
                "postCommonSetup(",
                "postLifecycleStage(\"FMLClientSetupEvent\"",
                "postLifecycleStage(\"InterModEnqueueEvent\"",
                "postLifecycleStage(\"InterModProcessEvent\"",
                "postLifecycleStage(\"FMLLoadCompleteEvent\"");
        int previous = -1;
        List<String> problems = new ArrayList<>();
        for (String anchor : anchors) {
            int at = text.indexOf(anchor);
            if (at < 0) {
                problems.add("HostLauncher 里没有 " + anchor + "：这一阶段没接进启动序列");
                continue;
            }
            if (at < previous) {
                problems.add(anchor + " 出现在上一步之前：阶段次序与上游不一致（模组会读到别人还没初始化的状态）");
            }
            previous = at;
        }
        assertTrue(problems.isEmpty(), "启动序列必须与上游的 ModLoadingStage 次序一致：" + problems);
    }

    private static boolean hasCallerOutside(String method, String ownFile) throws IOException {
        String needle = method + "(";
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                if (file.toString().replace('\\', '/').endsWith(ownFile)) {
                    continue;
                }
                String text = Files.readString(file, StandardCharsets.UTF_8);
                if (text.contains(needle)) {
                    return true;
                }
            }
        }
        return false;
    }
}
