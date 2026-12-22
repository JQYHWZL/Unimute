package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.depend.VersionRange;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 按用途分类的映射行：四个查询结局、一对 (用途, 模式) 的结局、以及「读前核指纹」。
 *
 * <p>这一层最贵的一类错是**把两种「不知道」并成「没有」**：表没做这一版、表里没这个符号、我们说不清这一版
 * 算不算——三种结局在报表上都会变成「目标不存在」，而那条结论会指控制品。所以这里逐个把四个结局钉住：
 *
 * <ul>
 *   <li>命中 → {@link PurposeMaps.Query.Single}；</li>
 *   <li>两行都成立 → {@link PurposeMaps.Query.Ambiguous}（不挑一行）；</li>
 *   <li>版本区间判不了 → {@link PurposeMaps.Query.Unproven}（不是「没有」）；</li>
 *   <li>每条区间都判为不匹配 → {@link PurposeMaps.Query.Missing}，而 reason 要能区分「这一版没有表」
 *       与「这一版的表里没有这个符号」。</li>
 * </ul>
 *
 * <p>另外两条是硬的：字节与清单不符要带 {@code MAPPING_TABLE_SHA_MISMATCH} 拒（拿被换掉的表作答，
 * 结论会整批落在另一个命名空间上）；决策表里没有的一对要**拒绝**而不是按通配往下走。
 */
class PurposeMapsTest {

    private static final Path ROOT = Path.of(System.getProperty("unimute.repoRoot", "."));

    @TempDir
    Path temp;

    @AfterEach
    void clearOverride() {
        System.clearProperty(PurposeMaps.DIR_PROPERTY);
    }

    @Test
    void theShippedRowsOpenAndEveryByteIsVerified() throws IOException {
        PurposeMaps maps = PurposeMaps.open();

        assertTrue(maps.rowCount() > 0, "随仓的映射行不许是空的：空表的后果是每条查询都返回「不存在」");
        // versions() 报的是**适用区间原文**（`[1.20.1]`），不是一个裸版本号：区间可以是 `[1.20.1,1.21)`，
        // 折成裸版本号就丢掉了上界。所以这里钉两件事：原文在、且区间的求值结论是命中。
        assertTrue(maps.versions().contains("[1.20.1]"), () -> "随仓的映射行要覆盖 1.20.1，实际 " + maps.versions());
        for (String range : maps.versions()) {
            assertEquals(VersionRange.Match.MATCHES, VersionRange.evaluate(range, "1.20.1"),
                    () -> "这条适用区间对 1.20.1 的求值结论必须是命中：" + range);
        }
        assertTrue(maps.purposes().containsAll(List.of("client-render", PurposeMaps.UNCLASSIFIED)),
                () -> "决策表里必须同时有渲染这一档与 unclassified 这一桶：" + maps.purposes());
        Matcher verified = Pattern.compile("verified=(\\d+)/(\\d+)").matcher(maps.selfProof());
        assertTrue(verified.find(), () -> "自证行必须给出「核过几份 / 一共几份」：" + maps.selfProof());
        assertTrue(Integer.parseInt(verified.group(1)) > 0,
                () -> "自证行说核过 0 份，等于这一层什么都没验：" + maps.selfProof());

        for (PurposeMaps.Row row : maps.rows()) {
            assertFalse(row.upstream().isBlank(), "上游名不许空");
            assertEquals(VersionRange.Match.MATCHES, VersionRange.evaluate(row.versions(), "1.20.1"),
                    () -> "每行的适用区间都必须能被现有求值器判定（行=" + row.upstream() + "，区间="
                            + row.versions() + "）");
            assertEquals(8, row.source().length(), () -> "来源列必须是表指纹的前 8 位：" + row.source());
        }
    }

    @Test
    void aByteThatDoesNotMatchTheManifestIsRefusedWithTheFingerprintCode() throws IOException {
        Path dir = fixture(temp.resolve("tampered"), "1.20.1",
                List.of("client-render\tnet/minecraft/client/Foo\tnet/minecraft/class_1\ta\t[1.20.1]\tdeadbeef"));
        // 换掉表里的字节，清单不动：这正是「有人换了一张表但没人知道」的形态。
        writeTable(dir.resolve("1.20.1-purpose-maps-deadbeef.tsv.gz"),
                List.of("client-render\tnet/minecraft/client/Bar\tnet/minecraft/class_2\tb\t[1.20.1]\tdeadbeef"));
        useDirectory(dir);

        MappingTables.RefusedException refused =
                assertThrows(MappingTables.RefusedException.class, PurposeMaps::open);
        assertEquals(MappingTables.SHA_MISMATCH_CODE, refused.code(),
                () -> "字节与清单不符必须带指纹码拒绝，实际：" + refused.getMessage());
    }

    @Test
    void aRowWithTheWrongShapeIsOurDataDefectAndNotAFingerprintMismatch() throws IOException {
        Path dir = fixture(temp.resolve("malformed"), "1.20.1",
                List.of("client-render	net/minecraft/client/Foo	net/minecraft/class_1	a	[1.20.1]	deadbeef"));
        // 字节与清单一致（重新登记），只有行的形态不对：这时报「指纹不符」是在撒谎。
        writeTable(dir.resolve("1.20.1-purpose-maps-deadbeef.tsv.gz"),
                List.of("client-render	net/minecraft/client/Foo	[1.20.1]"));
        writeManifest(dir, List.of("1.20.1-purpose-maps-deadbeef.tsv.gz"));
        useDirectory(dir);

        PurposeMaps.MalformedDataException broken =
                assertThrows(PurposeMaps.MalformedDataException.class, PurposeMaps::open);
        assertTrue(broken.getMessage().contains("六列"),
                () -> "要说清是列数对不上（这句文案只属于那条判据，别被别的「列」字样兜住）："
                        + broken.getMessage());
    }

    @Test
    void aTableWithoutAColumnDeclarationIsRefusedInsteadOfGuessedByPosition() throws IOException {
        Path dir = fixture(temp.resolve("no-declaration"), "1.20.1", List.of(
                "client-render	net/minecraft/client/Foo	net/minecraft/class_1	a	[1.20.1]	deadbeef"));
        writeTableWithoutDeclaration(dir.resolve("1.20.1-purpose-maps-deadbeef.tsv.gz"),
                List.of("client-render	net/minecraft/client/Foo	net/minecraft/class_1	a	[1.20.1]	deadbeef"),
                "[1.20.1]");
        writeManifest(dir, List.of("1.20.1-purpose-maps-deadbeef.tsv.gz"));
        useDirectory(dir);

        PurposeMaps.MalformedDataException broken =
                assertThrows(PurposeMaps.MalformedDataException.class, PurposeMaps::open);
        assertTrue(broken.getMessage().contains("列声明"),
                () -> "要说清缺的是列声明：「按列位猜」正是这一层要挡掉的形态：" + broken.getMessage());
    }

    @Test
    void aMissingManifestIsAnAbsenceNotAnEmptyLibrary() {
        useDirectory(temp.resolve("nothing-here"));

        MappingTables.RefusedException refused =
                assertThrows(MappingTables.RefusedException.class, PurposeMaps::open);
        assertEquals(MappingTables.ABSENT_CODE, refused.code(),
                () -> "清单取不到要带缺席码：降级成空表会让每条查询都说「这个符号不存在」：" + refused.getMessage());
    }

    @Test
    void lookupAnswersSingleAmbiguousUnprovenAndMissingDistinctly() throws IOException {
        Path dir = fixture(temp.resolve("queries"), "1.20.1", List.of(
                "client-render\tnet/minecraft/client/Foo\tnet/minecraft/class_1\ta\t[1.20.1]\tdeadbeef"));
        useDirectory(dir);
        PurposeMaps maps = PurposeMaps.open();

        assertTrue(maps.find("1.20.1", "client-render", "net/minecraft/client/Foo")
                instanceof PurposeMaps.Query.Single single && single.row().purpose().equals("client-render"),
                "命中要给 Single");
        assertTrue(maps.find("1.20.1", "client-render", "net/minecraft/client/Foo").equals(
                maps.find("1.20.1", "client-render", "net.minecraft.client.Foo")),
                "点分与斜杠两种写法必须落到同一条记录上（转换只该有一处）");

        PurposeMaps.Query notThere = maps.find("1.20.1", "client-render", "net/minecraft/client/Unknown");
        assertInstanceOf(PurposeMaps.Query.Missing.class, notThere);
        PurposeMaps.Query.Missing noSymbol = (PurposeMaps.Query.Missing) notThere;
        assertTrue(noSymbol.reason().contains("表里有"),
                () -> "「这一版有表、但没有这个符号」必须这么说，而不是「这一版没有表」：" + noSymbol.reason());

        PurposeMaps.Query otherVersion = maps.find("1.21.1", "client-render", "net/minecraft/client/Foo");
        assertInstanceOf(PurposeMaps.Query.Missing.class, otherVersion);
        PurposeMaps.Query.Missing noVersion = (PurposeMaps.Query.Missing) otherVersion;
        assertTrue(noVersion.reason().contains("没有一张表声明覆盖"),
                () -> "「我们没做这一版」要单独说清：" + noVersion.reason());
    }

    @Test
    void twoRowsForTheSameKeyAreAmbiguousAndNothingIsPicked() throws IOException {
        Path dir = fixture(temp.resolve("ambiguous"), "1.20.1", List.of(
                "client-render\tnet/minecraft/client/Foo\tnet/minecraft/class_1\ta\t[1.20.1]\tdeadbeef"));
        // 第二张表声明同一段区间、同一个符号：两张都成立时挑一行就是把错误钉进读数。
        writeTableWithProperties(dir.resolve("1.20.1-purpose-maps-cafebabe.tsv.gz"),
                List.of("client-render\tnet/minecraft/client/Foo\tnet/minecraft/class_9\tz\t[1.20.1]\tcafebabe"),
                "[1.20.1]");
        writeManifest(dir, List.of("1.20.1-purpose-maps-deadbeef.tsv.gz", "1.20.1-purpose-maps-cafebabe.tsv.gz"));
        useDirectory(dir);

        PurposeMaps maps = PurposeMaps.open();
        PurposeMaps.Query both = maps.find("1.20.1", "client-render", "net/minecraft/client/Foo");
        assertInstanceOf(PurposeMaps.Query.Ambiguous.class, both);
        PurposeMaps.Query.Ambiguous ambiguous = (PurposeMaps.Query.Ambiguous) both;
        assertEquals(2, ambiguous.candidates().size(), "两行都要交回来");
        assertEquals(PurposeMaps.UNCLASSIFIED, maps.purposeOf("1.20.1", "net/minecraft/client/Foo"),
                "用途说不清时不许挑一个看起来对的");
    }

    @Test
    void anUnparseableRangeIsUnprovenNotMissing() throws IOException {
        Path dir = fixture(temp.resolve("bad-range"), "1.20.1", List.of(
                "client-render\tnet/minecraft/client/Foo\tnet/minecraft/class_1\ta\t[1,\tdeadbeef"));
        useDirectory(dir);
        PurposeMaps maps = PurposeMaps.open();

        PurposeMaps.Query query = maps.find("1.20.1", "client-render", "net/minecraft/client/Foo");
        assertTrue(query instanceof PurposeMaps.Query.Unproven,
                () -> "区间判不了要给 Unproven（不是 Missing，也不是命中）：实际 " + query);
    }

    @Test
    void aPairTheTableNeverDecidedIsRefusedWithItsReason() throws IOException {
        Path dir = fixture(temp.resolve("decisions"), "1.20.1", List.of(
                "client-render\tnet/minecraft/client/Foo\tnet/minecraft/class_1\ta\t[1.20.1]\tdeadbeef"));
        useDirectory(dir);
        PurposeMaps maps = PurposeMaps.open();

        assertEquals("signed", maps.decide("client-render", "moved").id(),
                "渲染组挪包要签字：这一档是数据里写死的，不是代码里的默认值");
        assertEquals("evidence", maps.decide("registry-site", "moved").id(),
                "渲染之外的挪包按证据映射（通配行）");
        assertFalse(maps.decide("client-render", "removed").reason().isBlank(),
                "拒绝要带决策表里那句理由");

        PurposeMaps.Decision unknownPurpose = maps.decide("no-such-purpose", "moved");
        assertEquals("refuse", unknownPurpose.id(), "不认识的用途必须拒绝，不许按通配往下走");
        assertTrue(unknownPurpose.reason().contains("决策表里没有这个用途"),
                () -> "拒绝理由要点名是哪一格不认识：" + unknownPurpose.reason());

        PurposeMaps.Decision unknownMode = maps.decide("client-render", "no-such-mode");
        assertEquals("refuse", unknownMode.id(), "不认识的变化模式同样拒绝");
    }

    @Test
    void aRegisteredModeWithNoPolicyRowFallsBackToTheDeclaredDefault() throws IOException {
        // 夹具的 modes 里多一个 renamed，但 policy 一行都没写它：这就是 resolution.default 该被走到的形态。
        Path dir = fixture(temp.resolve("fallback"), "1.20.1", List.of(
                "client-render	net/minecraft/client/Foo	net/minecraft/class_1	a	[1.20.1]	deadbeef"));
        String taxonomy = Files.readString(dir.resolve("taxonomy.json"), StandardCharsets.UTF_8)
                .replace("\"modes\": [{\"id\": \"moved\"}, {\"id\": \"removed\"}]",
                        "\"modes\": [{\"id\": \"moved\"}, {\"id\": \"removed\"}, {\"id\": \"renamed\"}]");
        Files.writeString(dir.resolve("taxonomy.json"), taxonomy, StandardCharsets.UTF_8);
        writeManifest(dir, List.of("1.20.1-purpose-maps-deadbeef.tsv.gz"));
        useDirectory(dir);
        PurposeMaps maps = PurposeMaps.open();

        PurposeMaps.Decision decision = maps.decide("client-render", "renamed");
        assertEquals("refuse", decision.id(), "没有决策行的一对必须落到默认结局，而默认结局是拒绝");
        assertTrue(decision.reason().contains("没有登记过这一对"),
                () -> "理由要用清单里那句默认理由，不能由代码另编：" + decision.reason());
    }

    @Test
    void theCantSayWhatItIsBucketDoesNotInheritThePermissiveWildcard() throws IOException {
        // 随仓数据的判据：unclassified 的定义是「我们说不清它是什么」，那它就不该吃 (*/moved)=evidence 的通配。
        PurposeMaps maps = PurposeMaps.open();
        assertEquals("signed", maps.decide(PurposeMaps.UNCLASSIFIED, "moved").id(),
                "unclassified 这一桶有自己的决策行：说不清用途时，自动改名落在哪个面都不知道");
        assertEquals("evidence", maps.decide("registry-site", "moved").id(),
                "其它有明确用途的桶仍按通配走证据映射");
    }

    // ------------------------------------------------------------------ 夹具

    private void useDirectory(Path directory) {
        System.setProperty(PurposeMaps.DIR_PROPERTY, directory.toAbsolutePath().toString());
    }

    /** 一套最小数据：一行映射 + 与它配套的清单与决策表。 */
    private Path fixture(Path directory, String version, List<String> rows) throws IOException {
        Files.createDirectories(directory);
        String file = version + "-purpose-maps-deadbeef.tsv.gz";
        writeTableWithProperties(directory.resolve(file), rows, "[" + version + "]");
        writeTaxonomy(directory);
        writeManifest(directory, List.of(file));
        return directory;
    }

    private void writeTable(Path file, List<String> rows) throws IOException {
        writeTableWithProperties(file, rows, "[1.20.1]");
    }

    /** 夹具也遵守数据的形态：第一行格式、第二行列声明，之后才是数据行。 */
    private static final String FIXTURE_HEADER =
            "# purpose-map v1\n# upstream=mojmap middle=intermediary official=official\n";

    private void writeTableWithProperties(Path file, List<String> rows, String versions) throws IOException {
        writeTableRaw(file, FIXTURE_HEADER + String.join("\n", rows) + "\n", versions);
    }

    /** 故意不带列声明的表：用来钉住「没有声明就拒」。 */
    private void writeTableWithoutDeclaration(Path file, List<String> rows, String versions) throws IOException {
        writeTableRaw(file, String.join("\n", rows) + "\n", versions);
    }

    private void writeTableRaw(Path file, String text, String versions) throws IOException {
        byte[] content = text.getBytes(StandardCharsets.UTF_8);
        try (ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                GZIPOutputStream gzip = new GZIPOutputStream(buffer)) {
            gzip.write(content);
            gzip.finish();
            Files.write(file, buffer.toByteArray());
        }
        Path properties = file.resolveSibling(file.getFileName().toString().replace(".tsv.gz", ".properties"));
        Files.writeString(properties, "format=purpose-map v1\nversions=" + versions + "\n", StandardCharsets.UTF_8);
    }

    private void writeTaxonomy(Path directory) throws IOException {
        String taxonomy = """
                {
                  "formatVersion": 1,
                  "note": "夹具：只放这一层要读的两段——用途、模式、决策行。",
                  "versionScope": ["决策行与版本无关"],
                  "resolution": {"order": "先具体后通配", "default": {"outcome": "refuse", "reason": "没有登记过这一对"}},
                  "outcomes": [{"id": "carry"}, {"id": "evidence"}, {"id": "signed"}, {"id": "refuse"}],
                  "purposes": [{"id": "client-render", "signals": []}, {"id": "registry-site", "signals": []}],
                  "modes": [{"id": "moved"}, {"id": "removed"}],
                  "policy": [
                    {"purpose": "*", "mode": "moved", "outcome": "evidence", "reason": "通配：按证据映射"},
                    {"purpose": "client-render", "mode": "moved", "outcome": "signed", "reason": "渲染组要签字"},
                    {"purpose": "*", "mode": "removed", "outcome": "refuse", "reason": "目标版没有就不放行"}
                  ]
                }
                """;
        Files.writeString(directory.resolve("taxonomy.json"), taxonomy, StandardCharsets.UTF_8);
    }

    private void writeManifest(Path directory, List<String> tables) throws IOException {
        StringBuilder builder = new StringBuilder();
        builder.append("{\"formatVersion\":1,\"documents\":[{\"file\":\"taxonomy.json\",\"sha256\":\"")
                .append(sha256(Files.readAllBytes(directory.resolve("taxonomy.json"))))
                .append("\"}],\"tables\":[");
        for (int index = 0; index < tables.size(); index++) {
            String file = tables.get(index);
            if (index > 0) {
                builder.append(',');
            }
            builder.append("{\"file\":\"").append(file).append("\",\"sha256\":\"")
                    .append(sha256(contentOf(directory.resolve(file)))).append("\"}");
        }
        builder.append("]}");
        Files.writeString(directory.resolve(PurposeMaps.MANIFEST_FILE), builder.toString(), StandardCharsets.UTF_8);
    }

    /**
     * 清单登记的是**未压缩内容**的指纹（`.gz` 先解压再算）：与 `libs/maps`、`crossversion-manifest.py`
     * 以及读侧 {@link PurposeMaps#verify} 同一个口径。夹具按「文件字节」算出一份压缩产物的 sha，
     * 会让每一条夹具用例在指纹那一关就红——而那不是被测的判据。
     */
    private static byte[] contentOf(Path file) throws IOException {
        byte[] raw = Files.readAllBytes(file);
        if (!file.getFileName().toString().endsWith(".gz")) {
            return raw;
        }
        try (java.util.zip.GZIPInputStream gzip =
                new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(raw))) {
            return gzip.readAllBytes();
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("JVM 没有 SHA-256", missing);
        }
    }
}
