package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@link MappingLibrary} 的第一阶段行为：入口怎么选表、四个查询各答什么、选不到/对不上时带码拒绝。
 *
 * <p>用例走的是**产品那条路**（{@link MappingTables} 的位置解析 + 清单 + 真实 tiny 字节），
 * 没有测试专用的镜像入口——两个入口并存时，测试验的那条往往不是运行走的那条。
 */
class MappingLibraryTest {

    private static final String TABLE = "mojmap-intermediary-0badc0de.tiny";

    private static final String TABLE_BODY = String.join("\n",
            "tiny\t2\t0\tmojmap\tintermediary",
            "c\tnet/minecraft/client/Minecraft\tnet/minecraft/class_310",
            "\tf\tLnet/minecraft/client/Minecraft;\tinstance\tfield_1725",
            "\tm\t()Lnet/minecraft/client/Minecraft;\tgetInstance\tmethod_1554",
            "c\tnet/minecraft/world/item/Item\tnet/minecraft/class_1792",
            "\tm\t()V\ttick\tmethod_1",
            "");

    private static final String WIDE_TABLE = "official-mojmap-intermediary-0badc0df.tiny";

    private static final String WIDE_BODY = String.join("\n",
            "tiny\t2\t0\tofficial\tmojmap\tintermediary",
            "c\tej\tnet/minecraft/client/Minecraft\tnet/minecraft/class_310",
            "\tm\t()V\tq\ti\tmethod_1554",
            "");

    private String previousRepoRoot;

    /**
     * 在 {@code @BeforeEach} 里记下构建系统转发的 {@code unimute.repoRoot}（理由同
     * {@code MappingTablePinningTest}：在夹具里记会让不碰这一项的用例拿 {@code null} 去还原，
     * 把同一 JVM 里后面用例的随仓表清掉）。
     */
    @BeforeEach
    void captureRepoRoot() {
        previousRepoRoot = System.getProperty(MappingTables.REPO_ROOT_PROPERTY);
    }

    @AfterEach
    void reset() {
        MappingTables.resetForTest();
        System.clearProperty(MappingTables.DIR_PROPERTY);
        if (previousRepoRoot == null) {
            System.clearProperty(MappingTables.REPO_ROOT_PROPERTY);
        } else {
            System.setProperty(MappingTables.REPO_ROOT_PROPERTY, previousRepoRoot);
        }
    }

    @Test
    void openPicksTheTableByVersionAndNamespacesAndDescribesTheBytesItGot(@TempDir Path directory)
            throws IOException {
        pointAt(directory, manifest(entry(TABLE, TABLE_BODY, "1.20.1", "mojmap, intermediary", "mojmap",
                "intermediary", "net/minecraft/", 2, 3)));

        MappingLibrary library = MappingLibrary.open("1.20.1", "mojmap", "intermediary");

        assertEquals(MappingLibrary.BACKEND, library.backend(), "第一阶段只有 tiny 后端");
        assertEquals("1.20.1", library.version());
        MappingLibrary.TableFact fact = library.table();
        assertEquals(TABLE, fact.file());
        assertEquals(MappingTables.sha256(TABLE_BODY.getBytes(StandardCharsets.UTF_8)), fact.sha256(),
                "读进来的那张表必须是被核过字节的那一份");
        assertEquals(List.of("mojmap", "intermediary"), fact.namespaces());
        assertEquals(2, fact.classes(), "类数由表里现数，不取清单");
        assertEquals(3, fact.members(), "成员数由表里现数，不取清单");
        assertEquals(List.of("net/minecraft/"), fact.coverage(), "覆盖前缀由类行算出");
        assertEquals("mapping-library backend=tiny-v2 version=1.20.1 table=" + TABLE
                        + " sha256=" + fact.sha256() + " namespaces=mojmap,intermediary"
                        + " rows.classes=2 rows.members=3 coverage=net/minecraft/",
                library.describe(),
                "自证行必须点名这一份字节，否则「我查的是哪张表」说不清");
    }

    @Test
    void classInAnswersInTheRequestedNamespaceAndAcceptsDottedOrSlashed(@TempDir Path directory)
            throws IOException {
        pointAt(directory, manifest(entry(TABLE, TABLE_BODY, "1.20.1", "mojmap, intermediary", "mojmap",
                "intermediary", "net/minecraft/", 2, 3)));
        MappingLibrary library = MappingLibrary.open("1.20.1", "mojmap", "intermediary");

        assertEquals(java.util.Optional.of("net/minecraft/client/Minecraft"),
                library.classIn("mojmap", "net.minecraft.client.Minecraft"),
                "点分入参要收，返回统一是斜杠形态");
        assertEquals(java.util.Optional.of("net/minecraft/class_310"),
                library.classIn("intermediary", "net/minecraft/class_310"),
                "同一个类在另一个命名空间里叫另一个名字");
        assertTrue(library.classIn("intermediary", "net/minecraft/client/Minecraft").isEmpty(),
                "按 mojmap 的写法去 intermediary 里查必须查不到——换名字是 project 的事，"
                        + "classIn 只回答「这个写法在这一侧存不存在」");
        assertTrue(library.classIn("mojmap", "net/minecraft/client/NotThere").isEmpty(),
                "表里没有就是空，不拿原名冒充");
        assertThrows(IllegalArgumentException.class, () -> library.classIn("srg", "net/minecraft/client/Minecraft"),
                "命名空间不在表头时必须说清，不能当成「这个类不存在」");
    }

    @Test
    void projectMovesClassNamesBetweenTheTwoNamespaces(@TempDir Path directory) throws IOException {
        pointAt(directory, manifest(entry(TABLE, TABLE_BODY, "1.20.1", "mojmap, intermediary", "mojmap",
                "intermediary", "net/minecraft/", 2, 3)));
        MappingLibrary library = MappingLibrary.open("1.20.1", "mojmap", "intermediary");

        assertEquals(java.util.Optional.of("net/minecraft/class_1792"),
                library.project("mojmap", "intermediary", "net.minecraft.world.item.Item"));
        assertEquals(java.util.Optional.of("net/minecraft/world/item/Item"),
                library.project("intermediary", "mojmap", "net/minecraft/class_1792"));
        assertTrue(library.project("mojmap", "intermediary", "net/minecraft/client/NotThere").isEmpty());
    }

    @Test
    void membersCarryNameDescriptorAndKind(@TempDir Path directory) throws IOException {
        pointAt(directory, manifest(entry(TABLE, TABLE_BODY, "1.20.1", "mojmap, intermediary", "mojmap",
                "intermediary", "net/minecraft/", 2, 3)));
        MappingLibrary library = MappingLibrary.open("1.20.1", "mojmap", "intermediary");

        assertEquals(
                List.of(
                        new MappingLibrary.MemberFact(
                                "getInstance",
                                "()Lnet/minecraft/client/Minecraft;",
                                HostNameMappings.MemberKind.METHOD),
                        new MappingLibrary.MemberFact(
                                "instance",
                                "Lnet/minecraft/client/Minecraft;",
                                HostNameMappings.MemberKind.FIELD)),
                library.members("mojmap", "net/minecraft/client/Minecraft"),
                "成员事实要带名字、描述符与种类：只给名字会让同名重载混成一条");
        assertEquals(
                List.of(new MappingLibrary.MemberFact(
                        "method_1", "()V", HostNameMappings.MemberKind.METHOD)),
                library.members("intermediary", "net/minecraft/class_1792"),
                "同一行在另一侧命名空间里的名字");
        assertEquals(
                List.of(
                        new MappingLibrary.MemberFact(
                                "field_1725", "Lnet/minecraft/class_310;", HostNameMappings.MemberKind.FIELD),
                        new MappingLibrary.MemberFact(
                                "method_1554", "()Lnet/minecraft/class_310;", HostNameMappings.MemberKind.METHOD)),
                library.members("intermediary", "net/minecraft/class_310"),
                "名字与描述符都要落在请求的那个命名空间上");
        assertTrue(library.members("mojmap", "net/minecraft/client/NotThere").isEmpty());
    }

    @Test
    void coverageTellsAbsentApartFromNeverLookedAt(@TempDir Path directory) throws IOException {
        pointAt(directory, manifest(entry(TABLE, TABLE_BODY, "1.20.1", "mojmap, intermediary", "mojmap",
                "intermediary", "net/minecraft/", 2, 3)));
        MappingLibrary library = MappingLibrary.open("1.20.1", "mojmap", "intermediary");

        MappingLibrary.Coverage covered = library.coverage("mojmap", "net/minecraft/client");
        assertEquals(MappingLibrary.Area.COVERED, covered.area(),
                "表覆盖了这个前缀：查不到就能当「表里没有」");
        assertEquals("net/minecraft/", covered.root(), "命中的包根要说出来：裁的是这一块");
        assertEquals(2, covered.classesBySide().get("mojmap"), "左侧落在根下的类数");
        assertEquals(2, covered.classesBySide().get("intermediary"), "右侧落在根下的类数");
        assertEquals(2, covered.paired(), "两侧真的成对的条数");
        assertEquals("coverage=COVERED prefix=net/minecraft/client root=net/minecraft/"
                        + " classes={mojmap=2, intermediary=2} paired=2",
                covered.describe(),
                "判据不许只有一个布尔：裁剩多少要能一眼看见");

        MappingLibrary.Coverage uncovered = library.coverage("mojmap", "it/unimi/dsi");
        assertEquals(MappingLibrary.Area.UNCOVERED, uncovered.area(),
                "这个前缀我们从没看过：查不到**不**构成「它不存在」的证据");
        assertTrue(uncovered.classesBySide().isEmpty() && uncovered.paired() == 0,
                "未覆盖时不能带出任何计数——那些数会让人以为我们比过");
        assertEquals(List.of("net/minecraft/"), library.coverageRoots("intermediary"));
    }

    @Test
    void aTableWhoseBytesDifferFromTheManifestIsRefused(@TempDir Path directory) throws IOException {
        String declared = manifest(entry(TABLE, TABLE_BODY, "1.20.1", "mojmap, intermediary", "mojmap",
                "intermediary", "net/minecraft/", 2, 3));
        Path maps = pointAt(directory, declared);
        Files.writeString(maps.resolve(TABLE), TABLE_BODY + "\n", StandardCharsets.UTF_8);

        MappingTables.RefusedException refused = assertThrows(
                MappingTables.RefusedException.class,
                () -> MappingLibrary.open("1.20.1", "mojmap", "intermediary"),
                "清单说 A、字节是 B，按这张表算出来的名字一个都不成立，必须拒绝");

        assertEquals(MappingTables.SHA_MISMATCH_CODE, refused.code(), "码必须是登记的那一个");
        assertTrue(refused.getMessage().contains(TABLE), "判决行要点名是哪张表：" + refused.getMessage());
    }

    @Test
    void anUndeclaredVersionIsRefusedWithWhatTheManifestActuallyHas(@TempDir Path directory) throws IOException {
        pointAt(directory, manifest(entry(TABLE, TABLE_BODY, "1.20.1", "mojmap, intermediary", "mojmap",
                "intermediary", "net/minecraft/", 2, 3)));

        MappingTables.MissingTableException refused = assertThrows(
                MappingTables.MissingTableException.class,
                () -> MappingLibrary.open("1.21.1", "mojmap", "intermediary"),
                "没有档案的表必须带码拒绝，不许回落到任意一张");

        assertEquals(MappingTables.ABSENT_CODE, refused.code());
        assertTrue(refused.getMessage().contains("1.20.1"), "拒绝要说出清单里有什么：" + refused.getMessage());
    }

    @Test
    void aMissingManifestIsRefusedInsteadOfGuessedFromFileNames(@TempDir Path directory) throws IOException {
        pointAt(directory, "");

        MappingTables.MissingTableException refused = assertThrows(
                MappingTables.MissingTableException.class,
                () -> MappingLibrary.open("1.20.1", "mojmap", "intermediary"));

        assertEquals(MappingTables.ABSENT_CODE, refused.code());
        assertTrue(refused.getMessage().contains(MappingLibrary.MANIFEST_FILE));
    }

    @Test
    void anExactNamespaceSetWinsOverAWiderTableThatAlsoContainsIt(@TempDir Path directory) throws IOException {
        pointAt(
                directory,
                manifest(
                        entry(TABLE, TABLE_BODY, "1.20.1", "mojmap, intermediary", "mojmap", "intermediary",
                                "net/minecraft/", 2, 3),
                        entry(WIDE_TABLE, WIDE_BODY, "1.20.1", "official, mojmap, intermediary", "official",
                                "intermediary", "net/minecraft/", 1, 1)));
        Files.writeString(directory.resolve(WIDE_TABLE), WIDE_BODY, StandardCharsets.UTF_8);

        assertEquals(TABLE, MappingLibrary.open("1.20.1", "mojmap", "intermediary").table().file(),
                "要的正好是这一对，就用这一对的那张表");
        assertEquals(WIDE_TABLE, MappingLibrary.open("1.20.1", "official", "intermediary").table().file(),
                "只有三列表同时含 official 与 intermediary，取它");
        assertEquals("net/minecraft/client/Minecraft", MappingLibrary.open("1.20.1", "official", "intermediary")
                        .project("official", "mojmap", "ej").orElseThrow(),
                "三列表里那对列也要查得到");
    }

    @Test
    void twoTablesContainingTheSamePairAreNotGuessedBetween(@TempDir Path directory) throws IOException {
        String third = "srg-official-mojmap-intermediary-0badc0e0.tiny";
        String thirdBody = String.join("\n",
                "tiny\t2\t0\tsrg\tofficial\tmojmap\tintermediary",
                "c\ta\tej\tnet/minecraft/client/Minecraft\tnet/minecraft/class_310",
                "");
        pointAt(
                directory,
                manifest(
                        entry(WIDE_TABLE, WIDE_BODY, "1.20.1", "official, mojmap, intermediary", "official",
                                "intermediary", "net/minecraft/", 1, 1),
                        entry(third, thirdBody, "1.20.1", "srg, official, mojmap, intermediary", "srg",
                                "intermediary", "net/minecraft/", 1, 0)));
        Files.writeString(directory.resolve(WIDE_TABLE), WIDE_BODY, StandardCharsets.UTF_8);
        Files.writeString(directory.resolve(third), thirdBody, StandardCharsets.UTF_8);

        IllegalStateException refused = assertThrows(
                IllegalStateException.class,
                () -> MappingLibrary.open("1.20.1", "official", "intermediary"),
                "两张表都含这一对时不许挑一张——挑错了，查出来的名字是全对的，只是来自另一份数据");

        assertFalse(refused.getMessage().isBlank());
        assertTrue(refused.getMessage().contains(WIDE_TABLE) && refused.getMessage().contains(third),
                "拒绝要把候选逐张列出来：" + refused.getMessage());
    }

    /** 把位置解析指到临时目录：路还是产品那条（{@link MappingTables}），只是位置换了。 */
    private Path pointAt(Path directory, String manifestJson) throws IOException {
        Path maps = directory.resolve("maps");
        Files.createDirectories(maps);
        Files.writeString(maps.resolve(TABLE), TABLE_BODY, StandardCharsets.UTF_8);
        Files.writeString(maps.resolve(WIDE_TABLE), WIDE_BODY, StandardCharsets.UTF_8);
        if (!manifestJson.isEmpty()) {
            Files.writeString(maps.resolve(MappingLibrary.MANIFEST_FILE), manifestJson, StandardCharsets.UTF_8);
        }
        System.setProperty(MappingTables.REPO_ROOT_PROPERTY, directory.resolve("no-repo").toString());
        System.setProperty(MappingTables.DIR_PROPERTY, maps.toString());
        MappingTables.resetForTest();
        return maps;
    }

    /** 逗号分隔的字段表 → JSON 字符串数组（清单里 namespaces/coverage 都是数组）。 */
    private static String quoted(String csv) {
        return java.util.Arrays.stream(csv.split(","))
                .map(String::trim)
                .map(value -> "\"" + value + "\"")
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static String manifest(String... entries) {
        return "{\n  \"formatVersion\": 1,\n  \"tables\": [\n" + String.join(",\n", entries) + "\n  ]\n}\n";
    }

    private static String entry(
            String file,
            String body,
            String version,
            String namespaces,
            String from,
            String to,
            String coverage,
            int classes,
            int members) {
        return """
                    {"file": "%s",
                     "sha256": "%s",
                     "version": "%s",
                     "namespaces": [%s],
                     "from": "%s",
                     "to": "%s",
                     "coverage": [%s],
                     "rows": {"classes": %d, "members": %d},
                     "source": {"generator": "test"}}""".formatted(
                file,
                MappingTables.sha256(body.getBytes(StandardCharsets.UTF_8)),
                version,
                quoted(namespaces),
                from,
                to,
                quoted(coverage),
                classes,
                members);
    }
}
