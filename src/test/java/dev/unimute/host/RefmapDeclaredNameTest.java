package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

/**
 * refmap 的查找次序：**配置声明的 {@code "refmap"} 排第一**，约定猜的候选在后。
 *
 * <p>现场（`run 49556636778` / head `78cc51d3f` 的自证行）：fabric-api 那件
 * `requested=305 projected=0 refmaps=0`，而有表的那件是 `requested=8 projected=8 refmaps=35`。
 * 原因是真实制品把对照写成 `fabric-lifecycle-events-v1-refmap.json`（配置里 `"refmap"` 指的就是它），
 * 而旧代码只按约定猜 `fabric-lifecycle-events-v1.refmap.json` / `…mixins.json.refmap.json` —— 两个都不存在。
 *
 * <p>本用例用**合成的嵌套制品**钉两件事：①声明的名字排第一且能在嵌套层里读到（`bytesOf` 先内层后外层）；
 * ②把声明写成制品里不存在的名字时，退回约定候选、且读不到就是读不到（不编一个默认值）。
 */
class RefmapDeclaredNameTest {

    private static final String MIXIN_CONFIG = "inner.mixins.json";
    private static final String DECLARED = "inner-refmap.json";

    @Test
    void theDeclaredRefmapNameComesFirstAndIsFoundInsideTheNestedLayer() throws IOException {
        byte[] nested = zip(java.util.Map.of(
                MIXIN_CONFIG, ("{\"required\": true, \"refmap\": \"" + DECLARED + "\", \"mixins\": []}")
                        .getBytes(StandardCharsets.UTF_8),
                DECLARED, "{\"mappings\":{}}".getBytes(StandardCharsets.UTF_8)));
        byte[] outer = zip(java.util.Map.of("META-INF/jars/inner.jar", nested));
        ArtifactSources.Source source = new ArtifactSources.Source("inner", List.of(outer, nested));

        List<String> order = InjectionWiring.refmapLookupOrder(source, MIXIN_CONFIG);

        assertEquals(DECLARED, order.get(0), () -> "声明必须排第一：" + order);
        assertTrue(source.bytesOf(DECLARED).isPresent(), "嵌套层里的 refmap 必须读得到（先内层后外层）");
    }

    @Test
    void aDeclaredNameThatDoesNotExistFallsBackToTheConventionalCandidates() throws IOException {
        byte[] nested = zip(java.util.Map.of(
                MIXIN_CONFIG, "{\"refmap\": \"nowhere-refmap.json\", \"mixins\": []}".getBytes(StandardCharsets.UTF_8)));
        byte[] outer = zip(java.util.Map.of("META-INF/jars/inner.jar", nested));
        ArtifactSources.Source source = new ArtifactSources.Source("inner", List.of(outer, nested));

        List<String> order = InjectionWiring.refmapLookupOrder(source, MIXIN_CONFIG);

        assertEquals("nowhere-refmap.json", order.get(0));
        assertTrue(order.size() > 1, () -> "声明之外还要留约定候选：" + order);
        assertTrue(source.bytesOf("nowhere-refmap.json").isEmpty(), "读不到就是读不到，不许编默认值");
    }

    @Test
    void aConfigWithoutARefmapKeyYieldsTheConventionalCandidatesOnly() {
        Optional<String> declared = InjectionWiring.declaredRefmap("{\"mixins\": []}".getBytes(StandardCharsets.UTF_8));

        assertTrue(declared.isEmpty(), "没声明就没有首选名字");
    }

    /** 配置读不出来时必须响亮（抛出），不许静默当成「没声明」——SC002 的形态。 */
    @Test
    void anUnreadableConfigIsNotSilentlyTreatedAsNoRefmap() {
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class,
                () -> InjectionWiring.declaredRefmap("{\"refmap\": ".getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] zip(java.util.Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (java.util.Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
}
