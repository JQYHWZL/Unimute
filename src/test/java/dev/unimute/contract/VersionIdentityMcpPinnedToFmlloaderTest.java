package dev.unimute.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.schema.JsonSchemaLite;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * {@code contracts/version-identity.json} 里 {@code mcp} 那一行必须同时满足两件事：
 * <b>经产品入口问得到</b>、且与它真正的家 {@code FMLLoader.MCP_VERSION} 逐字相同。
 *
 * <p>两条断言各防一种错：
 *
 * <ol>
 *   <li><b>问得到</b>（{@code LoaderIdentity.versionOf("mcp")}）：这是产品侧唯一的身份读取入口。
 *       JSON 里加一行、产品却读不出来，等于「数据加了没人读」——这条断言让加行与可读成为同一件事。</li>
 *   <li><b>不漂移</b>（{@code FMLLoader.MCP_VERSION}）：JSON 引用不了 Java 常量，那一行只能写字面量；
 *       而历史上这个号另有一处家（{@code net/minecraftforge/fml/loading/FMLLoader} 的 private 常量）。
 *       两处字面量并存时，改一处忘另一处不会产生任何编译错误，只会表现为「身份表答一个值、崩溃报告头答另一个」。</li>
 * </ol>
 *
 * <p>取值语义也钉在这里：MCP 版本是客户端 jar 的 build 戳，不是独立语义版本，所以它不参与「谁更新」的比较。
 */
class VersionIdentityMcpPinnedToFmlloaderTest {

    private static final Path TABLE = Path.of("contracts", "version-identity.json");

    @Test
    void theProductReadingEntryAnswersTheMcpIdentity() {
        String answered = dev.unimute.host.shims.LoaderIdentity.versionOf("mcp");

        assertTrue(
                answered != null && !answered.isBlank(),
                "身份表里有 mcp 行，但产品入口问不出值（空白）：加行与可读必须同时成立");
        assertEquals(
                "20230612.114412",
                answered,
                () -> "问 mcp 得到的值与客户端 jar 的 build 戳不符（取值依据见该行 basis 的四份仓内原文）: " + answered);
    }

    @Test
    void identityTableAgreesWithFmlloaderOnTheMcpBuildStamp() throws Exception {
        String fromTable = mcpVersionInTable();
        String fromLoader = mcpVersionInFmlloader();

        assertTrue(
                fromLoader != null && !fromLoader.isBlank(),
                "FMLLoader.MCP_VERSION 取不到（字段缺了或名字变了）：漂移判据失去参照物，先修这条再谈通过");
        assertEquals(
                fromLoader,
                fromTable,
                () -> "身份表的 mcp 行与 FMLLoader.MCP_VERSION 不一致（JSON 引用不了 Java 常量，只能靠这条用例防漂移）："
                        + " table=" + fromTable + " fmlloader=" + fromLoader);
    }

    private static String mcpVersionInTable() throws IOException {
        var root = JsonSchemaLite.readJson(TABLE);
        for (var entry : root.path("identities")) {
            if (entry.path("id").asText("").equals("mcp")) {
                return entry.path("version").asText("");
            }
        }
        throw new AssertionError("身份表里没有 id=mcp 这一行：mcp 身份缺失时无法回答 MCP 版本");
    }

    /**
     * {@code FMLLoader.MCP_VERSION} 是 private（上游也只把它当崩溃报告头里的显示值）。
     *
     * <p>用反射读而不是把值抄一份：抄一份的用例只能证明「我抄的和表一样」，证明不了「表与产品同源」。
     */
    private static String mcpVersionInFmlloader() throws ReflectiveOperationException {
        Class<?> loader = Class.forName("net.minecraftforge.fml.loading.FMLLoader");
        Field field = loader.getDeclaredField("MCP_VERSION");
        field.setAccessible(true);
        Object value = field.get(null);
        return value instanceof String text ? text : null;
    }
}
