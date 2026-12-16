package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * ProGuard 后端与 tiny 后端**是两种格式、两种实现、同一个查询接口**；这里钉两件事：
 *
 * <ol>
 *   <li><b>对拍</b>：同一份 ProGuard 文本，经 {@link ProguardMappings}（库）与经
 *       {@link HostNameMappings#fromProguardText}（解析层唯一实现）给出**逐条相同**的答案——
 *       库不许在「翻译语义」上和解析层分叉；</li>
 *   <li><b>读不懂带码</b>：坏文本抛 {@link MappingQueries.Unreadable}，**不许**回落成「没有映射」——
 *       那会把「我们没读懂这份表」写成「模组的目标类不存在」。</li>
 * </ol>
 */
class ProguardMappingsTest {

    /** 三行类头 + 成员：MoJang 的 {@code client-mappings.txt} 形态（原版名 → 混淆名）。 */
    private static final String TEXT = String.join("\n",
            "net.minecraft.client.Minecraft -> cmy:",
            "    int instance -> a",
            "    net.minecraft.client.Minecraft getInstance() -> b",
            "net.minecraft.world.item.Item -> bxg:",
            "    void tick() -> c",
            "");

    @Test
    void classProjectionMatchesTheParserBothWays(@TempDir Path directory) throws IOException {
        Path file = write(directory, "client-mappings.txt", TEXT);
        ProguardMappings library = ProguardMappings.open(file, "mojmap");
        HostNameMappings raw = HostNameMappings.fromProguardText("mojmap", file);

        for (String obf : raw.classTable().keySet()) {
            assertEquals(
                    raw.classTable().get(obf),
                    library.project(ProguardMappings.SOURCE_NAMESPACE, "mojmap", obf).orElse(""),
                    "原版名结果必须与解析层逐条相同：" + obf);
            assertEquals(
                    "official".equals(ProguardMappings.SOURCE_NAMESPACE) ? obf : obf,
                    library.project("mojmap", ProguardMappings.SOURCE_NAMESPACE,
                            raw.classTable().get(obf)).orElse(""),
                    "反方向也要能答（原版名 → 混淆名）");
        }
        assertEquals(List.of("official", "mojmap"), library.namespaces(),
                "ProGuard 是两列：源（混淆名）+ 目标（原版名），由构造时的 targetNamespace 定");
        assertEquals("proguard", library.backend(), "后端标识要能区分格式");
    }

    @Test
    void memberFactsMatchTheParserEntryByEntry(@TempDir Path directory) throws IOException {
        Path file = write(directory, "client-mappings.txt", TEXT);
        ProguardMappings library = ProguardMappings.open(file, "mojmap");
        HostNameMappings raw = HostNameMappings.fromProguardText("mojmap", file);

        List<String> fromParser = new ArrayList<>();
        for (HostNameMappings.MemberEntry entry : raw.memberEntries()) {
            fromParser.add(entry.owner() + " " + entry.name() + " " + entry.descriptor());
        }
        List<String> fromLibrary = new ArrayList<>();
        for (String owner : raw.sourceClassNames()) {
            for (MappingLibrary.MemberFact fact : library.members(ProguardMappings.SOURCE_NAMESPACE, owner)) {
                fromLibrary.add(owner + " " + fact.name() + " " + fact.descriptor());
            }
        }
        fromParser.sort(String::compareTo);
        fromLibrary.sort(String::compareTo);
        assertEquals(fromParser, fromLibrary, "成员事实必须与解析层逐条相同（名字 + 描述符都要在）");
        assertTrue(fromLibrary.size() >= 3, "夹具里至少三条成员，实际 " + fromLibrary);
    }

    @Test
    void unreadableTextIsACodedFailureNotAnEmptyMapping(@TempDir Path directory) throws IOException {
        Path bad = write(directory, "broken.txt", "# 只有注释，没有任何类头\n");

        MappingQueries.Unreadable unreadable = assertThrows(
                MappingQueries.Unreadable.class,
                () -> ProguardMappings.open(bad, "mojmap"),
                "读不懂必须带码抛出，不许回落成「没有映射」");

        assertEquals(MappingTables.ABSENT_CODE, unreadable.code(), "码必须是登记过的那个");
        assertTrue(unreadable.getMessage().contains("broken.txt"), "正文要点名是哪份文件：" + unreadable.getMessage());
    }

    @Test
    void aMissingFileIsAlsoCoded(@TempDir Path directory) {
        MappingQueries.Unreadable unreadable = assertThrows(
                MappingQueries.Unreadable.class,
                () -> ProguardMappings.of(directory.resolve("absent.txt"), "mojmap"));
        assertEquals(MappingTables.ABSENT_CODE, unreadable.code());
    }

    @Test
    void theOriginLineSaysExternalProguardWithItsFile(@TempDir Path directory) throws IOException {
        Path file = write(directory, "client-mappings.txt", TEXT);

        String line = ProguardMappings.open(file, "mojmap").originLine(file);

        assertTrue(line.startsWith("mojmap-source=external code=" + MappingTables.UNPINNED_CODE),
                "`--mojmap` 归「外部表」那一档，码要与 tiny 那档一致：" + line);
        assertTrue(line.contains("file=client-mappings.txt") && line.contains("kind=proguard"),
                "要点名文件与后端：" + line);
        assertTrue(line.contains("namespaces=official,mojmap"), "要写明它是哪两列：" + line);
    }

    private static Path write(Path directory, String name, String text) throws IOException {
        Path file = directory.resolve(name);
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file;
    }
}
