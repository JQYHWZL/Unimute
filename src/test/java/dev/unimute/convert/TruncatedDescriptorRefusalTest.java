package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.nativepackage.NativeCodes;
import dev.unimute.convert.nativepackage.NativePackage;
import dev.unimute.failure.Refusals;
import dev.unimute.testsupport.ModJarBuilder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 截断的**描述符**必须带码拒绝，理由要指得出「截断在哪」。
 *
 * <p>XKX-105 的两个入口（同一族的两次踩）：
 *
 * <ol>
 *   <li>`fabric.mod.json` 截断——由 {@code parseOrRefuse} 接住，判 {@code MOD_METADATA_UNREADABLE}（已有用例覆盖到 LoaderMain 那一层）；</li>
 *   <li>`fabric.mod.json` 里声明的 **mixin 配置**截断——{@code mixinClassesOf} 当初用裸 {@code JSON.readTree} 读它，
 *       解析异常冒到 `LoaderMain` 被折成 {@code INTERNAL_DEFECT}：同一件坏制品在转换期归模组缺陷、在判定期归加载器崩溃，两处相反。</li>
 * </ol>
 *
 * <p>本用例钉三件事：①走 `LoaderClaims.select` 这条真实判定入口；②结果是带码拒绝而不是异常；
 * ③拒绝理由里有截断位置（行/列/字节偏移与条目长度），而不只是「坏了」。
 */
class TruncatedDescriptorRefusalTest {

    /** 截断在数组中间：JSON 到不了闭合括号，Jackson 报 EOF。 */
    private static final String TRUNCATED_MIXIN_CONFIG =
            "{\"required\": true, \"package\": \"com.example.mixin\", \"mixins\": [\"ExampleMixin\"";

    @Test
    void truncatedMixinConfigIsRefusedWithCodeAndPosition(@TempDir Path directory) throws Exception {
        Path jar = jarWith(
                directory,
                Map.of(
                        "fabric.mod.json",
                        fabricJson("broken-mixins", "\"mixins\": [\"broken.mixins.json\"]"),
                        "broken.mixins.json",
                        TRUNCATED_MIXIN_CONFIG.getBytes(StandardCharsets.UTF_8)));

        LoaderClaims.Unreadable unreadable =
                assertInstanceOf(LoaderClaims.Unreadable.class, LoaderClaims.select(SourceJar.open(jar)));

        assertEquals(
                Refusals.MOD_METADATA_UNREADABLE,
                unreadable.refusal().code(),
                () -> "mixin 配置也是描述符：截断必须归模组缺陷，不是加载器崩溃：" + unreadable.detail());
        assertTrue(
                unreadable.detail().contains("broken.mixins.json"),
                () -> "理由必须点名是哪一份描述符：" + unreadable.detail());
        assertTrue(
                unreadable.detail().contains("条目长度="),
                () -> "理由必须给出位置与条目长度，否则「截断在哪」无法核对：" + unreadable.detail());
        assertEquals("broken.mixins.json", unreadable.descriptor(), "拒绝记录要指到具体条目");
    }

    @Test
    void truncatedFabricDescriptorCarriesTheTruncationPosition(@TempDir Path directory) throws Exception {
        Path jar = jarWith(
                directory,
                Map.of("fabric.mod.json", "{\"schemaVersion\": 1, \"id\": \"broken\", ".getBytes(StandardCharsets.UTF_8)));

        LoaderClaims.Unreadable unreadable =
                assertInstanceOf(LoaderClaims.Unreadable.class, LoaderClaims.select(SourceJar.open(jar)));

        assertEquals(Refusals.MOD_METADATA_UNREADABLE, unreadable.refusal().code());
        assertTrue(
                unreadable.detail().contains("fabric.mod.json"),
                () -> "理由必须点名 descriptor：" + unreadable.detail());
        assertTrue(
                unreadable.detail().contains("输入在读取中结束"),
                () -> "截断与「语法写错」要分开写：前者在文件末尾失败：" + unreadable.detail());
        assertTrue(
                unreadable.detail().contains("line=") && unreadable.detail().contains("byte-offset="),
                () -> "理由里要有可核对的坐标：" + unreadable.detail());
    }

    /**
     * 原生包的 lock/declare 也走同一把尺子：截断时要说清是哪一份、坏在第几行、文件多长。
     *
     * <p>这条用例同时钉住「两份 JSON 分开解析」——合成一个 try 时，坏的是 lock 却报成「lock/declare」。
     */
    @Test
    void truncatedNativeLockIsRefusedWithItsOwnPosition(@TempDir Path directory) throws Exception {
        Path jar = jarWith(
                directory,
                Map.of(
                        NativePackage.LOCK,
                        "{\"schema\": \"1\", \"declare\": {\"digest\": \"".getBytes(StandardCharsets.UTF_8),
                        NativePackage.DECLARE,
                        "{\"umirVersion\": \"1.0.0\", \"mod\": {\"id\": \"x\"}}".getBytes(StandardCharsets.UTF_8)));

        NativePackage.Result result = NativePackage.read(jar);

        NativePackage.Result.Refused refused =
                assertInstanceOf(NativePackage.Result.Refused.class, result, () -> "截断必须拒绝，不许抛异常：" + result);
        assertEquals(NativeCodes.PACKAGE_LOCK_MISMATCH, refused.code());
        assertTrue(
                refused.detail().contains("lock.json"),
                () -> "要说清坏的是哪一份（不是笼统的 lock/declare）：" + refused.detail());
        assertTrue(
                refused.detail().contains("条目长度="),
                () -> "理由里要有位置与长度：" + refused.detail());
    }

    private static Path jarWith(Path directory, Map<String, byte[]> entries) throws Exception {
        Map<String, byte[]> container = new LinkedHashMap<>(entries);
        return ModJarBuilder.write(directory, "artifact.jar", container);
    }

    private static byte[] fabricJson(String id, String extraTopLevel) {
        return """
                {
                  "schemaVersion": 1,
                  "id": "%s",
                  "version": "1.0.0",
                  %s
                }
                """.formatted(id, extraTopLevel)
                .getBytes(StandardCharsets.UTF_8);
    }
}
