package dev.unimute.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Refusals;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「身份表里没有这一行」是真会发生的事，所以 {@code Refusals.VERSION_IDENTITY_ABSENT} 必须能**真的产出**——
 * 这条用例把 {@code mcp} 行从一份临时契约里删掉，问一次，断言抛出的码就是它（不是裸串、不是别的码），
 * 再把原来的契约放回去，断言同一个问题又能答出来。
 *
 * <p>为什么不用「新建一份空表」来测：那样证明的是「表空会抛」，而登记这枚码要证明的是
 * 「**表在、但缺我们要问的那一行**也会带这个码」——那才是它将来真正被触发的形态。
 *
 * <p>缓存的处理：{@code LoaderIdentity} 把读到的表缓存在静态字段里，这里在前后各清一次（反射读三个私有静态字段），
 * 并在结束时还原 {@code unimute.versionIdentity} 属性；不这么做，同一 JVM 里后面的用例会拿到这份临时契约。
 */
class VersionIdentityAbsentCodeTest {

    private String previousContractProperty;

    @BeforeEach
    void captureProperty() {
        previousContractProperty = System.getProperty("unimute.versionIdentity");
    }

    @AfterEach
    void restoreProperty() throws Exception {
        if (previousContractProperty == null) {
            System.clearProperty("unimute.versionIdentity");
        } else {
            System.setProperty("unimute.versionIdentity", previousContractProperty);
        }
        resetCaches();
    }

    @Test
    void aContractThatDropsTheMcpRowThrowsTheRegisteredCode(@TempDir Path directory) throws Exception {
        Path contract = Path.of("contracts", "version-identity.json");
        String original = Files.readString(contract, StandardCharsets.UTF_8);
        String withoutMcp = dropMcpIdentity(original);
        assertTrue(
                !withoutMcp.contains("\"id\": \"mcp\""),
                "前提：临时契约里必须真的没有 mcp 这一行，否则这条用例证明的不是「缺行」");

        Path temporary = directory.resolve("version-identity-without-mcp.json");
        Files.writeString(temporary, withoutMcp, StandardCharsets.UTF_8);
        System.setProperty("unimute.versionIdentity", temporary.toString());
        resetCaches();

        IllegalStateException thrown = assertThrows(
                IllegalStateException.class,
                () -> dev.unimute.host.shims.LoaderIdentity.versionOf("mcp"),
                "表里没有 mcp 这一行时必须抛，不许返回默认值");
        assertTrue(
                thrown.getMessage().startsWith(Refusals.VERSION_IDENTITY_ABSENT),
                () -> "抛出的码必须是登记常量 " + Refusals.VERSION_IDENTITY_ABSENT
                        + "（裸串会让报表把它算成未登记码）：" + thrown.getMessage());

        System.setProperty("unimute.versionIdentity", contract.toString());
        resetCaches();
        assertEquals(
                "20230612.114412",
                dev.unimute.host.shims.LoaderIdentity.versionOf("mcp"),
                "换回真实契约后，同一个问题必须答得出来——否则上面那次抛可能只是「表根本读不到」");
    }

    /** 从契约原文里删掉 mcp 那一条身份（按 JSON 结构定位，不按行号）。 */
    private static String dropMcpIdentity(String json) {
        int marker = json.indexOf("\"id\": \"mcp\"");
        assertTrue(marker >= 0, "真实契约里必须有 mcp 这一条；找不到说明前提变了，先修这条用例");
        int open = json.lastIndexOf('{', marker);
        int close = json.indexOf('}', marker);
        assertTrue(open >= 0 && close > marker, "定位 mcp 条目边界失败：原文 " + json.substring(marker, marker + 80));
        String head = json.substring(0, open);
        String tail = json.substring(close + 1);
        // 删掉该条目后可能留下「,」紧邻「]」，收一下尾逗号。
        String merged = (head + tail).replaceAll(",\\s*]", "]");
        return merged.replaceAll(",\\s*}", "}");
    }

    private static void resetCaches() throws Exception {
        for (String name : new String[] {"versions", "lines", "source"}) {
            Field field = dev.unimute.host.shims.LoaderIdentity.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(null, null);
        }
    }
}
