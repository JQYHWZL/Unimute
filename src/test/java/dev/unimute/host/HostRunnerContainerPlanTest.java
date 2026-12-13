package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 一个 mod id 只对应一个容器：同 id 多件单元在装配入口按 payload 分档，整批不许因此崩。
 *
 * <p>真实形态：整批 20 件一起装时，{@code fabric-api} 的内嵌模块与另一件制品的内嵌副本都叫
 * {@code fabric-api-base}。装配在 {@code HostLauncher#assemble} 里给同一个 id 建容器，第二件把
 * {@code ModContainer#declareMetadata} 调第二次 → 垫片抛「元数据已经声明过了」→ 整批 {@code DID_NOT_RUN}。
 * 逐件面同一批 20 件都是 {@code PARTIAL_LOAD}，所以这不是某一件的错，是装配入口没有归类。
 *
 * <p>三档与转换期同口径：同 id 同 payload → 去重继续并留一行；同 id 不同 payload → 带码拒绝
 * （{@code MOD_ID_DECLARED_TWICE}，容器只有一个、谁生效无法决定）；不同 id → 原样通过。
 * 四个方向都有用例：前两档各一条反例一条正例，第三档一条，另加一条「去重不是静默」的 note 断言。
 */
class HostRunnerContainerPlanTest {

    private static final String SHARED_ID = "sharedlib";

    /** 同 id 同 payload：留一份、打一行 note，其余跳过。 */
    @Test
    void theSamePayloadFromTwoParentsIsDeduplicatedWithANote() {
        UmIr.Mod alpha = unit("alpha.jar", SHARED_ID, "a".repeat(64));
        UmIr.Mod beta = unit("beta.jar", SHARED_ID, "a".repeat(64));

        HostRunner.ContainerPlan plan = HostRunner.containerPlan(List.of(alpha, beta));

        assertEquals(1, plan.keep().size(), "同 id 同 payload 只该留一份: " + plan.keep());
        assertEquals("alpha.jar", plan.keep().get(0).artifact().fileName(), "按制品名字典序取第一个，确定性去重");
        assertEquals(1, plan.notes().size(), "去重必须留痕，不许静默: " + plan.notes());
        String note = plan.notes().get(0);
        assertTrue(note.contains("同 id 同 payload，已去重"), "note 要点明这是去重: " + note);
        assertTrue(note.contains("kept=alpha.jar") && note.contains("dropped=beta.jar"),
                "note 要写清留了谁、丢了谁: " + note);
        assertTrue(note.contains("a".repeat(64)), "note 要带上 payload 指纹，可复核: " + note);
    }

    /** 同 id 不同 payload：容器只有一个、谁生效无法决定 → 带码拒绝，不选一份。 */
    @Test
    void differentPayloadsUnderOneIdAreRefusedWithACode() {
        UmIr.Mod alpha = unit("alpha.jar", SHARED_ID, "a".repeat(64));
        UmIr.Mod beta = unit("beta.jar", SHARED_ID, "b".repeat(64));

        HostRunner.DuplicateModIdUnits refused = assertThrows(HostRunner.DuplicateModIdUnits.class,
                () -> HostRunner.containerPlan(List.of(alpha, beta)));

        assertEquals(Refusals.MOD_ID_DECLARED_TWICE, refused.code(), "拒绝要带登记过的码，不是裸串");
        assertTrue(refused.getMessage().contains(SHARED_ID), refused.getMessage());
        assertTrue(refused.getMessage().contains("alpha.jar") && refused.getMessage().contains("beta.jar"),
                "两件来源都要点名: " + refused.getMessage());
        assertTrue(refused.getMessage().contains("a".repeat(12)) && refused.getMessage().contains("b".repeat(12)),
                "两边的 payload 指纹都要贴出来，读者才判得出该删哪份: " + refused.getMessage());
        assertTrue(refused.getMessage().contains("不做先到者胜"), "要说清我们没替玩家挑一份: " + refused.getMessage());
    }

    /** 不同 id 不受影响：两件都留下，也没有 note。 */
    @Test
    void distinctIdsPassThroughUntouched() {
        HostRunner.ContainerPlan plan = HostRunner.containerPlan(List.of(
                unit("alpha.jar", "alpha", "a".repeat(64)),
                unit("beta.jar", "beta", "b".repeat(64))));

        assertEquals(2, plan.keep().size(), "不同 id 不该被去重: " + plan.keep());
        assertTrue(plan.notes().isEmpty(), "没有重复就没有 note: " + plan.notes());
    }

    /**
     * 走产品入口：{@code openModLoaders} 对同 id 同 payload 只建一个容器且不抛；
     * 同 id 不同 payload 时抛我们自己的带码异常，而不是垫片那句「元数据已经声明过了」。
     */
    @Test
    void openModLoadersDeclaresTheContainerOnceAndNeverThrowsTheShimGuard(@TempDir Path directory) throws Exception {
        Map<String, byte[]> payload = nestedLibraryBytes();
        Path alpha = jarWithNested(directory, "alpha.jar", payload);
        Path beta = jarWithNested(directory, "beta.jar", payload);
        Map<String, Path> jars = new LinkedHashMap<>();
        jars.put("alpha.jar", alpha);
        jars.put("beta.jar", beta);
        String inside = "!/META-INF/jars/" + SHARED_ID + ".jar";
        List<UmIr.Mod> same = List.of(
                unit("alpha.jar" + inside, SHARED_ID, sha(alpha, inside)),
                unit("beta.jar" + inside, SHARED_ID, sha(beta, inside)));

        Map<String, ModClassLoader> loaders = HostRunner.openModLoaders(
                same, jars, HostRunnerContainerPlanTest.class.getClassLoader());
        try {
            assertEquals(List.of(SHARED_ID), List.copyOf(loaders.keySet()),
                    "同 id 同 payload：容器只建一个（第二件若走到 declareMetadata 就会撞垫片那句守卫）");
        } finally {
            for (ModClassLoader loader : loaders.values()) {
                loader.close();
            }
        }

        Map<String, byte[]> other = nestedLibraryBytes();
        other.put("marker.txt", "different payload".getBytes(StandardCharsets.UTF_8));
        Path gamma = jarWithNested(directory, "gamma.jar", other);
        jars.put("gamma.jar", gamma);
        List<UmIr.Mod> mixed = List.of(
                unit("alpha.jar" + inside, SHARED_ID, sha(alpha, inside)),
                unit("gamma.jar" + inside, SHARED_ID, sha(gamma, inside)));

        assertThrows(HostRunner.DuplicateModIdUnits.class,
                () -> HostRunner.openModLoaders(mixed, jars, HostRunnerContainerPlanTest.class.getClassLoader()),
                "payload 不同必须带码拒绝，不许落回「元数据已经声明过了」那条 IllegalStateException");
    }

    private static UmIr.Mod unit(String artifact, String modId, String sha256) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(artifact, sha256, 256L),
                new UmIr.Identity(modId, "1.0.0", modId),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    private static Map<String, byte[]> nestedLibraryBytes() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json",
                ("{\"schemaVersion\":1,\"id\":\"" + SHARED_ID + "\",\"version\":\"0.4.31\"}")
                        .getBytes(StandardCharsets.UTF_8));
        return entries;
    }

    private static Path jarWithNested(Path directory, String fileName, Map<String, byte[]> entries)
            throws IOException {
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        byte[] payload = buffer.toByteArray();
        Path jar = directory.resolve(fileName);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(("{\"schemaVersion\":1,\"id\":\"" + fileName.replace(".jar", "") + "\",\"version\":\"1.0.0\"}")
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("META-INF/jars/" + SHARED_ID + ".jar"));
            zip.write(payload);
            zip.closeEntry();
        }
        return jar;
    }

    /** 内层那一层的真实字节摘要（与转换期记进 {@code UmIr.Artifact} 的是同一个值）。 */
    private static String sha(Path jar, String inside) throws IOException {
        String entryName = "META-INF/jars/" + SHARED_ID + ".jar";
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            byte[] bytes = zip.getInputStream(zip.getEntry(entryName)).readAllBytes();
            try {
                java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
                return java.util.HexFormat.of().formatHex(digest.digest(bytes));
            } catch (java.security.NoSuchAlgorithmException missing) {
                throw new IllegalStateException("JVM 里没有 SHA-256: " + inside, missing);
            }
        }
    }
}
