package dev.unimute.versions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 目标游戏版本的**唯一来源**是契约表 {@code contracts/version-identity.json}；
 * {@code BootMain} 与 {@code LoaderMain} 只是它的入口，不带数字。
 *
 * <h2>此前</h2>
 *
 * <p>三处各写一份 {@code "1.20.1"}：{@code BootMain.DEFAULT_VERSION}、{@code LoaderMain.GAME_VERSION}
 * 与契约表本身。契约表在文档里自称唯一来源，而 Java 侧另有两份字面量——表里改了、这两处没改，
 * 症状是启动器按旧版挑 json / 品牌串报旧版号，而日志里一切正常。
 *
 * <p>这条用例做两件事：从表里读出来的值与 {@link Versions#minecraft()} 一致；
 * 两个入口的**代码**里没有那个字面量（读源码判：常量是编译期内联的，行为测试看不出来源）。
 */
class GameVersionSingleSourceTest {

    private static final Path ROOT = Path.of("").toAbsolutePath().normalize();
    private static final Path TABLE = ROOT.resolve("contracts/version-identity.json");

    @Test
    void versionsAnswersWhatTheContractTableSays() throws IOException {
        JsonNode table = new ObjectMapper().readTree(TABLE.toFile());
        String fromTable = null;
        for (JsonNode identity : table.get("identities")) {
            if ("minecraft".equals(identity.path("id").asText())) {
                fromTable = identity.path("version").asText();
            }
        }
        assertTrue(fromTable != null && !fromTable.isBlank(), "契约表里必须有 minecraft 这一行: " + TABLE);
        assertEquals(fromTable, Versions.minecraft(),
                "Java 侧回答的目标版本必须就是表里那一行，不许是另一份字面量");
    }

    @Test
    void neitherEntryPointKeepsItsOwnLiteral() throws IOException {
        for (String relative : List.of("src/main/java/dev/unimute/boot/BootMain.java",
                "src/main/java/dev/unimute/host/LoaderMain.java")) {
            Path file = ROOT.resolve(relative);
            assertTrue(Files.isRegularFile(file), "找不到 " + relative);
            StringBuilder code = new StringBuilder();
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) {
                    continue;
                }
                code.append(line).append('\n');
            }
            assertFalse(code.toString().contains("\"1.20.1\""),
                    relative + " 里还留着自己那份目标版本字面量");
            assertTrue(code.toString().contains("Versions.minecraft()"),
                    relative + " 必须从唯一来源取目标版本");
        }
    }
}
