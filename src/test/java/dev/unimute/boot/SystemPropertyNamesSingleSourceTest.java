package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 系统属性名与品牌属性名：**一处定义、别处引用**。
 *
 * <h2>此前</h2>
 *
 * <p>{@code unimute.brand} 在入口与宿主各写一份（{@code UnimuteEntry.BRAND_PROPERTY} /
 * {@code ClientBrand.BRAND_PROPERTY}，注释还自称「同一个字符串」）；看门狗转储里的七个系统属性名
 * 整张表都是字面量——定义方改名之后，转储里那一格会静默变成「未设置」，而看门狗转储正是事后唯一的证据。
 *
 * <p>两类都钉在「引用定义方」上：品牌名只剩 {@code ClientBrand} 一处，看门狗那七个名字里六个引用
 * 各自定义方（都是编译期常量，不触发类加载，看门狗「只读环境」的约束不变）。
 */
class SystemPropertyNamesSingleSourceTest {

    private static final Path ROOT = Path.of("").toAbsolutePath().normalize();

    @Test
    void brandPropertyIsDefinedOnceAndAliased() {
        assertEquals(dev.unimute.host.ClientBrand.BRAND_PROPERTY, UnimuteEntry.BRAND_PROPERTY,
                "入口那份必须是宿主那一份的别名（两处各写字符串迟早分叉）");
        assertEquals("unimute.brand", UnimuteEntry.BRAND_PROPERTY);
    }

    @Test
    void entryDoesNotKeepItsOwnBrandLiteral() throws IOException {
        String code = codeOf("src/main/java/dev/unimute/boot/UnimuteEntry.java");
        assertTrue(!code.contains("\"unimute.brand\""),
                "入口里不该再有品牌属性名的字面量（它现在是 ClientBrand 那份的别名）");
        assertTrue(code.contains("ClientBrand.BRAND_PROPERTY"), "入口必须引用定义方");
    }

    @Test
    void watchdogNamesComeFromTheirOwners() throws IOException {
        String code = codeOf("src/main/java/dev/unimute/boot/watchdog/Watchdog.java");
        for (String owner : List.of("LaunchRequest.HOST_JAR_PROPERTY", "LaunchRequest.MAPPINGS_PROPERTY",
                "ModByteProjection.SETTING_PROPERTY", "RepositoryRoot.PROPERTY",
                "ClientBrand.BRAND_PROPERTY", "ModsButton.SELFTEST_PROPERTY")) {
            assertTrue(code.contains(owner), "看门狗转储必须引用定义方 " + owner);
        }
        assertEquals(1, occurrences(code, "\"unimute.entryJar\""),
                "只剩外部启动器给的那一个名字是字面量（仓里没有定义方，注释里写明了理由）");
    }

    private static String codeOf(String relative) throws IOException {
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
        return code.toString();
    }

    private static int occurrences(String text, String needle) {
        int count = 0;
        int from = 0;
        while (true) {
            int index = text.indexOf(needle, from);
            if (index < 0) {
                return count;
            }
            count++;
            from = index + needle.length();
        }
    }
}
