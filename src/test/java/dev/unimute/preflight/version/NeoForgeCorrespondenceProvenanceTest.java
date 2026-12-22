package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * NeoForge 对照表：**不可达就记不可达，且不许有来源不明的数字**。
 *
 * <p>这张表是「加载器编号 → Minecraft 版本」的唯一对照（{@code [21.1,)} 这类依赖区间要拿一个 MC 版本去比）。
 * 它只能从官方发布物来，而官方 maven 在我们这台机器上取不到。此前的处理是「不填数字」，但「不填」这件事只写在
 * 几段文字里，没有人能复算——于是同一形状的坑反复出现：档案里有一批数字，没人说得出它们从哪来。
 *
 * <p>这条用例把三件事钉成判据（依据 {@code libs/version-tables/reachability/neoforge.json}）：
 *
 * <ol>
 *   <li><b>台账存在且自洽</b>：探过哪几条通道、每条回了什么、什么时候探的。{@code verdict} 必须能从
 *       {@code channels} 逐条重算出来——两边不一致说明有人改了一边；</li>
 *   <li><b>档案里的每一行 neoforge 编号都在台账里有一格</b>，且反方向也成立（台账里不许有档案中不存在的行）。
 *       加了数字却不重跑探测，这条就红；</li>
 *   <li><b>只有真探通的通道才配当来源</b>：{@code sourced:} 只能指向本次 {@code result=reachable} 的通道。
 *       反过来，{@code verdict} 不是 {@code reachable} 时，{@code loader-versions.json} 里一条 neoforge 行都不许有。</li>
 * </ol>
 *
 * <p>为什么这三条不是「文档要求」而是用例：数字是人写进去的，而人会为了方便补一个「看起来对」的值。
 * 唯一的防线是让那件事**有成本**——补一个数字就必须同时给出通道与它当时的回应。
 */
class NeoForgeCorrespondenceProvenanceTest {

    private static final Path ROOT = Path.of(System.getProperty("unimute.repoRoot", "."));
    private static final Path LEDGER = ROOT.resolve("libs/version-tables/reachability/neoforge.json");
    private static final ObjectMapper JSON = new ObjectMapper();

    /** 版本档案可能住在两处：随 jar 发布的那份，与数据目录里的那份。两处都要查，否则改一份藏一份。 */
    private static final List<String> PROFILE_DIRS = List.of(
            "src/main/resources/dev/unimute/version/profiles",
            "libs/version-tables/profiles");

    private static final Set<String> RESULTS =
            Set.of("reachable", "reachable-but-empty", "unreachable", "not-probed");

    private JsonNode ledger() throws IOException {
        assertTrue(Files.isRegularFile(LEDGER), () -> "取不到可达性台账: " + LEDGER.toAbsolutePath()
                + "（它由 python tools/version-table/probe-neoforge.py 生成，不许手写）");
        JsonNode root = JSON.readTree(Files.readString(LEDGER, StandardCharsets.UTF_8));
        assertTrue(root.isObject(), "台账必须是一个 JSON 对象");
        return root;
    }

    @Test
    void theLedgerRecordsWhichChannelsWereProbedAndWhatTheyAnswered() throws IOException {
        JsonNode root = ledger();

        assertEquals(1, root.path("formatVersion").asInt(), "台账格式版本必须是 1（读不懂就拒绝，不猜）");
        assertEquals("neoforge", root.path("loader").asText(), "这份台账只讲 neoforge 那一档");

        JsonNode probe = root.path("probe");
        assertFalse(probe.path("at").asText().isBlank(), "台账必须写清什么时候探的");
        assertFalse(probe.path("os").asText().isBlank(), "台账必须写清在哪类机器上探的（结果与网络有关）");

        JsonNode channels = root.path("channels");
        assertTrue(channels.isArray() && !channels.isEmpty(), "channels 不许为空：一条通道都没探就不叫台账");

        Set<String> ids = new TreeSet<>();
        Set<String> usable = new TreeSet<>();
        Set<String> authoritative = new TreeSet<>();
        for (JsonNode channel : channels) {
            String id = channel.path("id").asText();
            assertTrue(ids.add(id), "通道 id 重复：" + id);
            for (String field : List.of("url", "expect", "role", "result", "at")) {
                assertFalse(channel.path(field).asText().isBlank(), "通道 " + id + " 缺 " + field);
            }
            String result = channel.path("result").asText();
            assertTrue(RESULTS.contains(result), "通道 " + id + " 的 result 不认识：" + result);
            if (channel.path("role").asText().startsWith("authoritative")) {
                authoritative.add(id);
            }
            if (result.equals("unreachable")) {
                assertFalse(channel.path("error").asText().isBlank(),
                        "通道 " + id + " 记了不可达却没说是什么错：读的人无从判断是超时还是 404");
            }
            if (result.equals("reachable")) {
                assertEquals(200, channel.path("http.status").asInt(),
                        "通道 " + id + " 记了可达却没给 HTTP 状态");
                assertEquals(64, channel.path("sha256").asText().length(),
                        "通道 " + id + " 记了可达却没给正文的 sha256（「取到什么」要能复算）");
                usable.add(id);
            }
            if (result.equals("reachable-but-empty")) {
                assertFalse(channel.path("content.check").asText().isBlank(),
                        "通道 " + id + " 是 200 但正文里没有可用行，必须说清是哪条内容判据没满足");
            }
        }
        assertFalse(authoritative.isEmpty(), "至少要有一条官方通道被探过");

        String verdict = root.path("verdict").asText();
        assertTrue(Set.of("reachable", "partial", "unreachable").contains(verdict),
                "verdict 不认识：" + verdict);
        String recomputed = usable.isEmpty() ? "unreachable"
                : usable.size() == authoritative.size() ? "reachable" : "partial";
        assertEquals(recomputed, verdict,
                "verdict 必须能从 channels 重算出来（本次可达的官方通道=" + usable
                        + "，官方通道=" + authoritative + "）——两边不一致说明有人只改了一边");
        assertFalse(root.path("verdict.basis").asText().isBlank(),
                "verdict 必须给一句依据：说「不可达」要说清是哪几条通道、以及对照通道说了什么");

        // 生成台账的那份脚本的指纹：手改台账、或改了脚本忘了重跑，都会在这里红。
        Path tool = ROOT.resolve("tools/version-table/probe-neoforge.py");
        assertTrue(Files.isRegularFile(tool), () -> "取不到探针脚本: " + tool);
        assertEquals(sha256(Files.readAllBytes(tool)), probe.path("tool.sha256").asText(),
                "台账不是当前这版探针生成的：重跑 python tools/version-table/probe-neoforge.py，"
                        + "否则读的人拿到的是一份与脚本对不上的证据");

        for (String field : List.of("file.name", "before.read")) {
            assertFalse(root.path("selfProof").path(field).asText().isBlank(),
                    "selfProof." + field + " 必须写清：补表的人要知道表长什么样、读前核什么");
        }
        assertTrue(root.path("selfProof").path("manifest").isArray()
                        && !root.path("selfProof").path("manifest").isEmpty(),
                "selfProof.manifest 必须列出必填字段（sha256 / source.url / 取件时间……）");
    }

    @Test
    void everyAProfileNeoForgeLineIsAccountedForInTheLedger() throws IOException {
        JsonNode root = ledger();
        Set<String> declared = new TreeSet<>();
        for (String row : profileNeoForgeLines()) {
            declared.add(row);
        }
        Set<String> carried = new TreeSet<>();
        for (JsonNode row : root.path("carried")) {
            carried.add(row.path("source").asText() + "|" + row.path("line").asText()
                    + "|" + row.path("minecraftVersion").asText());
        }

        Set<String> missing = new TreeSet<>(declared);
        missing.removeAll(carried);
        assertTrue(missing.isEmpty(), () -> "档案里有这些 neoforge 行，台账里没有： " + missing
                + "——补了数字就必须重跑 python tools/version-table/probe-neoforge.py，"
                + "让每一行都有一格（要么指出通道，要么写明「无来源」）");

        Set<String> stale = new TreeSet<>(carried);
        stale.removeAll(declared);
        assertTrue(stale.isEmpty(), () -> "台账里有这些行，档案里已经没有了： " + stale
                + "——台账是从档案现数的，反方向不一致说明有人只改了一边");
    }

    @Test
    void aRowMayOnlyCiteASourceThatWasActuallyReached() throws IOException {
        JsonNode root = ledger();
        Set<String> reached = new TreeSet<>();
        for (JsonNode channel : root.path("channels")) {
            if (channel.path("result").asText().equals("reachable")) {
                reached.add(channel.path("url").asText());
            }
        }
        for (JsonNode row : root.path("carried")) {
            String basis = row.path("basis").asText();
            String where = row.path("source").asText() + " 的 " + row.path("line").asText();
            assertFalse(basis.isBlank(), where + " 没有 basis");
            if (basis.startsWith("sourced:")) {
                String source = basis.substring("sourced:".length());
                int hash = source.indexOf("#sha256=");
                String url = hash < 0 ? source : source.substring(0, hash);
                assertTrue(reached.contains(url), where + " 声称来自 " + url
                        + "，但台账里这条通道这次不在 reachable 之列：没探通的来源不能当来源");
                assertTrue(hash > 0, where + " 的 sourced: 必须带 #sha256=<发布物字节的指纹>，"
                        + "否则「取到的是哪一份」不可复算");
                String cited = source.substring(hash + "#sha256=".length());
                assertEquals(channelSha(url), cited, where + " 引用的 sha256 与通道 " + url
                        + " 自己记的那份字节指纹不一致：一条通道探通了不等于这条编号是从它读出来的");
            } else {
                assertTrue(basis.startsWith("unverified:"),
                        where + " 的 basis 只允许 sourced: 或 unverified:，实际是 " + basis);
                assertTrue(basis.length() > "unverified:".length(), where + " 的 unverified: 必须给一句原因");
            }
        }
    }

    @Test
    void onceAChannelWorksEveryCarriedRowMustBeSourced() throws IOException {
        // 「unverified」是暂态，不是终态：通道一通，每一行都得能指向它读的那份字节。
        JsonNode root = ledger();
        if (!root.path("verdict").asText().equals("reachable")) {
            return; // 还没通：由 aRowMayOnlyCiteASourceThatWasActuallyReached 管住不能假装通了
        }
        int unverified = 0;
        for (JsonNode row : root.path("carried")) {
            if (!row.path("basis").asText().startsWith("sourced:")) {
                unverified++;
            }
        }
        assertEquals(0, unverified, "通道已经可达，" + unverified
                + " 行还停在 unverified：按 selfProof.how.to.fill 补来源，别让「没来源」变成常态");
    }

    @Test
    void theShippedLoaderLineTableStaysEmptyWhileTheLedgerIsUnreachable() throws IOException {
        JsonNode root = ledger();
        String verdict = root.path("verdict").asText();
        Path versions = ROOT.resolve("libs/version-tables/loader-versions.json");
        assertTrue(Files.isRegularFile(versions), () -> "取不到 " + versions);
        JsonNode document = JSON.readTree(Files.readString(versions, StandardCharsets.UTF_8));

        Set<String> reached = new TreeSet<>();
        for (JsonNode channel : root.path("channels")) {
            if (channel.path("result").asText().equals("reachable")) {
                reached.add(channel.path("url").asText());
            }
        }

        List<String> problems = new ArrayList<>();
        document.path("versions").fields().forEachRemaining(entry -> {
            JsonNode neoforge = entry.getValue().path("neoforge");
            if (neoforge.isMissingNode() || neoforge.isNull() || neoforge.isEmpty()) {
                return;
            }
            if (!verdict.equals("reachable")) {
                problems.add(entry.getKey() + " 有 neoforge 行，而台账 verdict=" + verdict);
                return;
            }
            String evidence = neoforge.path("evidence").asText();
            if (evidence.isBlank()) {
                problems.add(entry.getKey() + " 的 neoforge 行没有 evidence");
            } else if (reached.stream().noneMatch(evidence::contains)) {
                problems.add(entry.getKey() + " 的 neoforge 行引用了本次没探通的通道: " + evidence);
            }
        });
        assertTrue(problems.isEmpty(), () -> "loader-versions.json 与台账自相矛盾： " + problems
                + "——官方通道没取到内容时，这一档一条行都不许有（编一条比缺一条更贵）");
    }

    /** 台账里某条通道这次实际取到的字节指纹（通道不在或没取到就是空串）。 */
    private static String sha256(byte[] content) {
        try {
            return java.util.HexFormat.of().formatHex(
                    java.security.MessageDigest.getInstance("SHA-256").digest(content));
        } catch (java.security.NoSuchAlgorithmException missing) {
            throw new IllegalStateException("JVM 没有 SHA-256", missing);
        }
    }

    private String channelSha(String url) throws IOException {
        for (JsonNode channel : ledger().path("channels")) {
            if (channel.path("url").asText().equals(url)) {
                return channel.path("sha256").asText("");
            }
        }
        return "";
    }

    /** 档案里的 neoforge 版本线，写成 {@code 档案路径|编号|MC 版本}：与台账 carried 同一形态，可直接比对。 */
    private static List<String> profileNeoForgeLines() throws IOException {
        List<String> rows = new ArrayList<>();
        for (String directory : PROFILE_DIRS) {
            Path root = ROOT.resolve(directory);
            if (!Files.isDirectory(root)) {
                continue;
            }
            List<Path> files;
            try (Stream<Path> listing = Files.list(root)) {
                files = listing.filter(path -> path.getFileName().toString().endsWith(".json")).sorted().toList();
            }
            for (Path file : files) {
                JsonNode document = JSON.readTree(Files.readString(file, StandardCharsets.UTF_8));
                if (!document.path("loaderVersionLines").isArray()) {
                    continue;
                }
                for (JsonNode entry : document.path("loaderVersionLines")) {
                    if (!entry.path("loader").asText().equals("neoforge")) {
                        continue;
                    }
                    for (JsonNode line : entry.path("knownLines")) {
                        rows.add(ROOT.relativize(file).toString().replace('\\', '/')
                                + "|" + line.path("line").asText()
                                + "|" + line.path("minecraftVersion").asText());
                    }
                }
            }
        }
        return List.copyOf(new LinkedHashSet<>(rows));
    }
}
