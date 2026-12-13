package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 同一个 mod id 有多份不同字节的副本时，用哪一份是**玩家的事**：有界面就问、选了就落盘；
 * 没界面/关窗/`--strict` 就带码拒绝并点名全部来源；同字节则去重、不打扰玩家。
 *
 * <p>真实形态：整批里四件各带一份 {@code fabric-api-base}（{@code 0.92.12} / {@code 0.4.29} / …，字节都不同）。
 * 运行期容器按 mod id 只有一个，所以「谁生效」是真实的二选一；替玩家挑一份等于替他决定哪些调用会
 * {@code NoSuchMethodError}。按既定口径「冲突的结局是玩家选择」，这里只接线与落盘。
 *
 * <p>四档各自成对：选了的放行 / 没选的拒绝 / 同字节去重且不打扰 / 落盘记录在 payload 变化后作废。
 */
class ContainerChoicesTest {

    private static final String SHARED_ID = "sharedlib";

    /** ① 有选择：按选中的那一份建容器，且选择落盘（下一次同集合不再问）。 */
    @Test
    void theChosenCopyIsLoadedAndTheChoiceIsPersisted(@TempDir Path directory) throws IOException {
        UmIr.Mod alpha = unit("alpha.jar", SHARED_ID, "a".repeat(64), "1.0.0");
        UmIr.Mod beta = unit("beta.jar", SHARED_ID, "b".repeat(64), "2.0.0");
        Path gameDir = directory.resolve("game");
        AtomicInteger asks = new AtomicInteger();

        ContainerChoices.Choice resolver = ContainerChoices.resolver(
                gameDir,
                Optional.of((title, lines, count) -> {
                    asks.incrementAndGet();
                    assertEquals(2, count, "四份来源就有四个选项: " + lines);
                    assertTrue(lines.stream().anyMatch(line -> line.contains("alpha.jar") && line.contains("1.0.0")
                                    && line.contains("sha8=" + "a".repeat(8))),
                            "选项要读得出「哪件制品 / 版本 / 指纹前 8 位」: " + lines);
                    assertTrue(lines.stream().anyMatch(line -> line.contains("beta.jar") && line.contains("2.0.0")),
                            "四份要能分辨: " + lines);
                    return 1; // 选 beta.jar
                }),
                false);

        HostRunner.ContainerPlan plan = HostRunner.containerPlan(List.of(alpha, beta), resolver);

        assertEquals(1, asks.get(), "有选择时只问一次");
        assertEquals(List.of("beta.jar"), plan.keep().stream().map(mod -> mod.artifact().fileName()).toList(),
                "按玩家选中的那一份建容器: " + plan.keep());
        assertTrue(plan.notes().get(0).contains("按玩家选择装载") && plan.notes().get(0).contains("kept=beta.jar")
                        && plan.notes().get(0).contains("dropped=alpha.jar"),
                "选择必须留痕（kept/dropped 都要在）: " + plan.notes());

        Path file = gameDir.resolve(ContainerChoices.FILE);
        assertTrue(Files.isRegularFile(file), "选择要落盘: " + file);
        String body = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(body.contains(SHARED_ID) && body.contains("beta.jar"), "落盘内容要能读回选中的那一份: " + body);
        assertFalse(body.contains("timestamp"), "落盘不含时间戳（确定性）: " + body);

        // 第二次同集合：不再问，直接复用落盘里的选择。
        AtomicInteger secondAsks = new AtomicInteger();
        ContainerChoices.Choice reused = ContainerChoices.resolver(
                gameDir,
                Optional.of((title, lines, count) -> {
                    secondAsks.incrementAndGet();
                    return 0;
                }),
                false);
        assertEquals(Optional.of("beta.jar"), reused.decide(SHARED_ID, List.of(alpha, beta)),
                "同集合第二次必须复用落盘选择");
        assertEquals(0, secondAsks.get(), "同一次集合不再问第二次");
    }

    /** ② 没有选择（无界面 / 关窗）：带码拒绝，且 detail 里点名全部来源与指纹前 8 位。 */
    @Test
    void withoutAChoiceItRefusesWithEverySourceNamed(@TempDir Path directory) {
        UmIr.Mod alpha = unit("alpha.jar", SHARED_ID, "a".repeat(64), "1.0.0");
        UmIr.Mod beta = unit("beta.jar", SHARED_ID, "b".repeat(64), "2.0.0");

        ContainerChoices.Choice headless = ContainerChoices.resolver(
                directory.resolve("game"), Optional.empty(), false);
        HostRunner.DuplicateModIdUnits noUi = assertThrows(HostRunner.DuplicateModIdUnits.class,
                () -> HostRunner.containerPlan(List.of(alpha, beta), headless), "无界面要带码拒绝");

        ContainerChoices.Choice cancelled = ContainerChoices.resolver(
                directory.resolve("game2"), Optional.of((title, lines, count) -> -1), false);
        HostRunner.DuplicateModIdUnits closed = assertThrows(HostRunner.DuplicateModIdUnits.class,
                () -> HostRunner.containerPlan(List.of(alpha, beta), cancelled), "关窗同样不许替玩家挑边");

        for (HostRunner.DuplicateModIdUnits refused : List.of(noUi, closed)) {
            assertEquals(Refusals.MOD_ID_DECLARED_TWICE, refused.code(), "码要登记过");
            assertTrue(refused.getMessage().contains("alpha.jar") && refused.getMessage().contains("beta.jar"),
                    "detail 要点名全部来源: " + refused.getMessage());
            assertTrue(refused.getMessage().contains("a".repeat(12)) && refused.getMessage().contains("b".repeat(12)),
                    "detail 要带两份指纹前缀: " + refused.getMessage());
        }
    }

    /** ③ `--strict`：连问都不问，直接带码拒绝（严格模式不引入新的交互点）。 */
    @Test
    void strictModeNeverAsks(@TempDir Path directory) {
        UmIr.Mod alpha = unit("alpha.jar", SHARED_ID, "a".repeat(64), "1.0.0");
        UmIr.Mod beta = unit("beta.jar", SHARED_ID, "b".repeat(64), "2.0.0");
        AtomicInteger asks = new AtomicInteger();

        ContainerChoices.Choice strict = ContainerChoices.resolver(
                directory, Optional.of((title, lines, count) -> {
                    asks.incrementAndGet();
                    return 0;
                }), true);

        assertThrows(HostRunner.DuplicateModIdUnits.class,
                () -> HostRunner.containerPlan(List.of(alpha, beta), strict));
        assertEquals(0, asks.get(), "--strict 下不许弹选择");
    }

    /** ④ 负向：同 id **同 payload** 仍走去重，不打扰玩家；note 一行含 kept/dropped/sha256。 */
    @Test
    void identicalPayloadsAreDeduplicatedWithoutAskingThePlayer() {
        UmIr.Mod alpha = unit("alpha.jar", SHARED_ID, "c".repeat(64), "1.0.0");
        UmIr.Mod beta = unit("beta.jar", SHARED_ID, "c".repeat(64), "1.0.0");
        AtomicInteger asks = new AtomicInteger();
        ContainerChoices.Choice neverAsk = (modId, units) -> {
            asks.incrementAndGet();
            return Optional.empty();
        };

        HostRunner.ContainerPlan plan = HostRunner.containerPlan(List.of(alpha, beta), neverAsk);

        assertEquals(0, asks.get(), "同 payload 不许弹选择（两档不许混）");
        assertEquals(1, plan.keep().size());
        assertTrue(plan.notes().get(0).contains("同 id 同 payload，已去重")
                        && plan.notes().get(0).contains("kept=alpha.jar")
                        && plan.notes().get(0).contains("dropped=beta.jar")
                        && plan.notes().get(0).contains("c".repeat(64)),
                "去重要留痕且带指纹: " + plan.notes());
    }

    /** 落盘记录的有效性按 payload 集合判：换版本/多一件就作废，重新问。 */
    @Test
    void aStoredChoiceIsDroppedWhenThePayloadSetChanges(@TempDir Path directory) throws IOException {
        Path gameDir = directory.resolve("game");
        ContainerChoices store = ContainerChoices.load(gameDir);
        UmIr.Mod alpha = unit("alpha.jar", SHARED_ID, "a".repeat(64), "1.0.0");
        UmIr.Mod beta = unit("beta.jar", SHARED_ID, "b".repeat(64), "2.0.0");
        store.remember(SHARED_ID, List.of(alpha, beta), "beta.jar");
        assertEquals("beta.jar",
                ContainerChoices.load(gameDir).rememberedOrEmpty(SHARED_ID, List.of(alpha, beta)),
                "同一份 payload 集合要复用");

        UmIr.Mod gamma = unit("gamma.jar", SHARED_ID, "d".repeat(64), "3.0.0");
        assertEquals("",
                ContainerChoices.load(gameDir).rememberedOrEmpty(SHARED_ID, List.of(alpha, beta, gamma)),
                "多进来一件副本，旧选择作废（否则会静默用一份已经不完整的判断）");
    }

    /**
     * 「同 payload → 去重」这一支的**构造件**端到端证据（非真实制品）：
     * 两件真 jar 内嵌同一份字节的库，走产品入口 {@code openModLoaders} 装配成功、只建一个容器、不弹选择。
     */
    @Test
    void anIdenticalBundledLibraryLoadsThroughTheAssemblyEntry(@TempDir Path directory) throws Exception {
        Map<String, byte[]> payload = nestedBytes();
        Path alpha = jarWithNested(directory, "alpha.jar", payload);
        Path beta = jarWithNested(directory, "beta.jar", payload);
        Map<String, Path> jars = new LinkedHashMap<>();
        jars.put("alpha.jar", alpha);
        jars.put("beta.jar", beta);
        String inside = "!/META-INF/jars/" + SHARED_ID + ".jar";
        List<UmIr.Mod> mods = List.of(
                unit("alpha.jar" + inside, SHARED_ID, shaOf(alpha), "1.0.0"),
                unit("beta.jar" + inside, SHARED_ID, shaOf(beta), "1.0.0"));
        AtomicInteger asks = new AtomicInteger();

        Map<String, ModClassLoader> loaders = HostRunner.openModLoaders(
                mods, jars, ContainerChoicesTest.class.getClassLoader(), null, (modId, units) -> {
                    asks.incrementAndGet();
                    return Optional.empty();
                });
        try {
            assertEquals(List.of(SHARED_ID), List.copyOf(loaders.keySet()), "同字节只建一个容器");
            assertEquals(0, asks.get(), "同 payload 不弹选择");
        } finally {
            for (ModClassLoader loader : loaders.values()) {
                loader.close();
            }
        }
    }

    private static UmIr.Mod unit(String artifact, String modId, String sha256, String version) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(artifact, sha256, 256L),
                new UmIr.Identity(modId, version, modId),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    private static Map<String, byte[]> nestedBytes() {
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
        Path jar = directory.resolve(fileName);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(("{\"schemaVersion\":1,\"id\":\"" + fileName.replace(".jar", "") + "\",\"version\":\"1.0.0\"}")
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("META-INF/jars/" + SHARED_ID + ".jar"));
            zip.write(buffer.toByteArray());
            zip.closeEntry();
        }
        return jar;
    }

    private static String shaOf(Path jar) throws IOException {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            byte[] bytes = zip.getInputStream(zip.getEntry("META-INF/jars/" + SHARED_ID + ".jar")).readAllBytes();
            try {
                return java.util.HexFormat.of().formatHex(
                        java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
            } catch (java.security.NoSuchAlgorithmException missing) {
                throw new IllegalStateException("JVM 里没有 SHA-256", missing);
            }
        }
    }

    @SuppressWarnings("unused")
    private static List<String> sorted(List<String> values) {
        List<String> copy = new ArrayList<>(values);
        copy.sort(String::compareTo);
        return copy;
    }
}
