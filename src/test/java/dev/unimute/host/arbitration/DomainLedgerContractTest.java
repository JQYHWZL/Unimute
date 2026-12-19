package dev.unimute.host.arbitration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.unimute.failure.LoadRefusal;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 契约文件 {@code contracts/domain-ledgers.json} 的三条可执行判据。
 *
 * <h2>为什么这三条</h2>
 *
 * <ol>
 *   <li><b>缺省是拒绝</b>：{@code bridgeable} 不写必须读成 {@code false}（不桥接）。反着写就等于
 *       「没声明的一律放行」，而这一层存在的理由正是「两个模组抢同一份账时先停下」；</li>
 *   <li><b>权威必须指向真实字节</b>：{@code classes} 里点名的每一个类，都要能在它
 *       {@code evidence} 指名的那件制品（含嵌套 jar）里找到。<b>点不出来就不许写进账本</b>——
 *       一条编的权威会让判据对着不存在的实现开火；</li>
 *   <li><b>两个权威同时在用 + 不桥接 ⇒ 带码拒绝</b>：这是整条链的产出端，码与「点名两边」都在
 *       {@link ArbitrationRefusals} 里。</li>
 * </ol>
 *
 * <h2>语料从哪儿来</h2>
 *
 * <p>第 2 条需要真实制品。CI 由 {@code mc-inputs} 把 45 件语料取到
 * {@code $UNIMUTE_MC_CORPUS_1_20_1}（布局 {@code <group>/<filename>}）；本机默认取
 * {@code ~/.capy/work/corpus1201}。**缺输入不跳过、硬失败**，并把「去哪儿取」写进失败信息——
 * 「查不到」与「不存在」是两件事，静默跳过会让这条判据在 CI 上永远是绿的假象。
 */
class DomainLedgerContractTest {

    private static final String CONTRACT = "contracts/domain-ledgers.json";

    /** ① 缺 {@code bridgeable} 时读成 false（不桥接）。 */
    @Test
    void missingBridgeableReadsAsFalse(@TempDir Path directory) throws IOException {
        Path ledger = directory.resolve("ledger.json");
        Files.writeString(ledger, """
                {
                  "domains": [
                    { "domain": "ENERGY",
                      "authorities": [ { "id": "x", "modIds": ["x"], "classes": ["x/Y"] } ] }
                  ]
                }
                """, StandardCharsets.UTF_8);
        DomainLedger.Ledger loaded = DomainLedger.load(ledger);
        assertEquals(1, loaded.domains().size(), () -> "账本要读出来: " + loaded.problems());
        assertFalse(
                loaded.domains().get(0).bridgeable(),
                "没写 bridgeable 必须读成 false：缺省方向是拒绝，不许反着写");
    }

    /** ② 账本里点名的每个类都要在它指名的那件制品里真的存在。 */
    @Test
    void everyDeclaredClassExistsInItsArtifact() throws IOException {
        Path contract = repoRoot().resolve(CONTRACT);
        assertTrue(Files.isRegularFile(contract), "契约文件必须在: " + contract);
        JsonNode root = new ObjectMapper().readTree(Files.readString(contract, StandardCharsets.UTF_8));

        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (JsonNode domain : root.path("domains")) {
            for (JsonNode authority : domain.path("authorities")) {
                List<String> classes = new ArrayList<>();
                authority.path("classes").forEach(node -> classes.add(node.asText()));
                assertFalse(classes.isEmpty(), () -> "权威 " + authority.path("id").asText()
                        + " 一个类都没写：账本要能被复核，classes 非空是复核的前提");
                // 只对**提供方**核字节：`evidence.artifacts[]` 里还有「只是引用它」的制品（Botania 引用 team reborn），
                // 拿引用方去核「它提供实现」会把判据判错方向。
                String provides = authority.path("evidence").path("provides").asText();
                assertFalse(provides.isBlank(), () -> "权威 " + authority.path("id").asText()
                        + " 没写 evidence.provides：核字节必须指出是哪件制品提供实现");
                Path jar = corpusArtifact(provides);
                for (String internal : classes) {
                    checked++;
                    if (!containsClass(jar, internal)) {
                        problems.add(domain.path("domain").asText() + "/" + authority.path("id").asText()
                                + " 声明 " + internal + "，但在提供方 " + jar.getFileName() + " 里找不到");
                    }
                }
            }
        }
        assertTrue(checked > 0, "一条权威都没核到：判据自己失效了");
        assertTrue(problems.isEmpty(), () -> "账本声明了制品里不存在的类（权威是编的）: " + problems);
    }

    /** ③ 两个权威同时在用且不桥接 → 带码拒绝，并且点名两侧。 */
    @Test
    void twoAuthoritiesInUseProduceTheConflictCode(@TempDir Path directory) throws IOException {
        Path ledger = directory.resolve("ledger.json");
        Files.writeString(ledger, """
                {
                  "domains": [
                    { "domain": "ENERGY", "bridgeable": false,
                      "authorities": [
                        { "id": "teamreborn:energy", "modIds": ["team_reborn_energy"], "classes": ["team/reborn/energy/api/EnergyStorage"] },
                        { "id": "other:energy", "modIds": ["other_energy"], "classes": ["other/energy/EnergyStorage"] }
                      ] }
                  ]
                }
                """, StandardCharsets.UTF_8);
        Path mods = Files.createDirectories(directory.resolve("mods"));
        Files.writeString(mods.resolve("a.jar"), "a", StandardCharsets.UTF_8);
        Files.writeString(mods.resolve("b.jar"), "b", StandardCharsets.UTF_8);

        List<ArbitrationArtifact> artifacts = List.of(
                artifact("a.jar", "team_reborn_energy"),
                artifact("b.jar", "other_energy"));
        LaunchArbitration.Prepared prepared = LaunchArbitration.prepare(
                new LaunchArbitration.Inputs(
                        mods,
                        directory.resolve("compat-families.json"),
                        directory.resolve("overlap-scope.json"),
                        directory.resolve("injection-surface"),
                        ledger,
                        directory.resolve("conflict-choices.json")),
                artifacts,
                List.of(),
                java.time.Instant.EPOCH);

        Optional<ArbitrationFinding> conflict = prepared.result().findings().stream()
                .filter(finding -> finding.kind() == ArbitrationFinding.Kind.DOMAIN_CONFLICT)
                .findFirst();
        assertTrue(conflict.isPresent(), () -> "两个权威在用必须出 DOMAIN_CONFLICT: "
                + prepared.result().findings() + " / " + prepared.result().observations());
        LoadRefusal refusal = ArbitrationRefusals.criticalDependencyConflict(conflict.get())
                .orElseThrow(() -> new AssertionError("必须产出带码拒绝"));
        assertEquals("CRITICAL_DEPENDENCY_CONFLICT", refusal.code(), "码必须是登记过的那一个");
        assertTrue(refusal.subject().contains("team_reborn_energy") && refusal.subject().contains("other_energy"),
                () -> "拒绝行要点名两侧: " + refusal.subject());
    }

    // ---------------------------------------------------------------- 语料定位

    /**
     * 按文件名找语料制品。
     *
     * <p>两条来源，都按 {@code scripts/corpus-1201.tsv} 的 pin 取件：CI 用
     * {@code UNIMUTE_MC_CORPUS_1_20_1}（{@code <group>/<filename>}），本机用 {@code ~/.capy/work/corpus1201}。
     * **找不到就硬失败**，并把取件命令写进消息——静默跳过等于让这条判据永远绿。
     */
    private static Path corpusArtifact(String fileName) throws IOException {
        List<Path> roots = new ArrayList<>();
        String configured = System.getenv("UNIMUTE_MC_CORPUS_1_20_1");
        if (configured != null && !configured.isBlank()) {
            roots.add(Path.of(configured));
        }
        roots.add(Path.of(System.getProperty("user.home"), ".capy", "work", "corpus1201"));
        for (Path root : roots) {
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (var stream = Files.walk(root, 3)) {
                Optional<Path> hit = stream
                        .filter(path -> path.getFileName() != null && path.getFileName().toString().equals(fileName))
                        .filter(Files::isRegularFile)
                        .findFirst();
                if (hit.isPresent()) {
                    return hit.get();
                }
            }
        }
        throw new IllegalStateException("语料缺件: " + fileName
                + "。取件：bash scripts/fetch-mc-corpus.sh --into <目录>（CI 由 mc-inputs 取到 "
                + "$UNIMUTE_MC_CORPUS_1_20_1）。查不到不等于不存在——这条判据不许静默跳过");
    }

    /** 制品（含嵌套 jar）里有没有这个内部名对应的 class 条目。 */
    private static boolean containsClass(Path jar, String internalName) throws IOException {
        String entry = internalName + ".class";
        try (InputStream raw = Files.newInputStream(jar)) {
            return scan(raw, entry, 0);
        }
    }

    private static boolean scan(InputStream stream, String entry, int depth) throws IOException {
        if (depth > 2) {
            return false;
        }
        try (ZipInputStream zip = new ZipInputStream(stream)) {
            ZipEntry next;
            while ((next = zip.getNextEntry()) != null) {
                if (next.getName().equals(entry)) {
                    return true;
                }
                if (next.getName().endsWith(".jar")) {
                    byte[] bytes = zip.readAllBytes();
                    if (scan(new ByteArrayInputStream(bytes), entry, depth + 1)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static ArbitrationArtifact artifact(String fileName, String modId) {
        return new ArbitrationArtifact(
                fileName,
                String.format("%064x", Integer.toUnsignedLong(fileName.hashCode())),
                false,
                Optional.empty(),
                List.of(new ArbitrationArtifact.Member(modId.toLowerCase(Locale.ROOT), "1.0.0", List.of(), List.of())));
    }

    private static Path repoRoot() {
        String configured = System.getProperty("unimute.repoRoot");
        return Path.of(configured == null || configured.isBlank() ? "." : configured)
                .toAbsolutePath()
                .normalize();
    }
}
