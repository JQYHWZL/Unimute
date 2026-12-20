package dev.unimute.versions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.contract.ClauseRegistry;
import dev.unimute.failure.Refusals;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 版本表的**两处来源**：仓库那份（开发形态）与类路径那份（随 jar 发布）。四类结局逐条钉住。
 *
 * <p>为什么这几条必须存在：发行件在仓库外一次都起不来（`Versions.repositoryRoot` 找不到 `contracts/` 就抛，
 * 而 jar 里那份 `contracts/version-identity.json` 从来没被读过），开发机上却永远绿——
 * 因为开发机的命令行一直带着 `-Dunimute.repoRoot`。**「开发机绿、玩家机红」这个形态只有一条用例
 * 真的走到发行形态那条路才抓得住**，所以这里的第一条不是「仓库优先」，而是第 2 条（类路径）。
 *
 * <p>四条对应四件事：① 仓库在 → 用仓库那份（开发形态行为不变）；② 仓库不在 → 用类路径那份
 * （发行形态）；③ 两处都没有 → 带码拒绝；④ 两处都在但内容不一致 → 拒绝并点名两处来源与每个不一致的字段。
 */
class VersionTableSourcesTest {

    private static final String SHIPPED_LABEL = "classpath:" + Versions.IDENTITIES_SOURCE;

    @Test
    void theShippedCopyAnswersWhenThereIsNoRepository(@TempDir Path shipped) throws IOException {
        // 发行形态：玩家机器上没有仓库，工作目录是沙箱，只有 jar 里那份。
        writeTable(shipped, """
                {"identities":[{"id":"minecraft","version":"1.20.1"},{"id":"forge","version":"47.4.28"}]}
                """);
        try (URLClassLoader classpath = classpathOf(shipped)) {
            Versions.Snapshot snapshot = Versions.resolve(Optional.empty(), classpath);
            assertEquals("1.20.1", snapshot.identities().get("minecraft"),
                    "仓库不在时必须从类路径读到版本表——这条不通，发行件在玩家机器上就起不来");
            assertEquals("47.4.28", snapshot.identities().get("forge"));
            assertEquals(SHIPPED_LABEL, snapshot.source(), "来源要能说出「这一发用的是哪一份」");
        }
    }

    @Test
    void theRealShippedContractIsReadableWithoutAnyRepository() {
        // 真实那份契约（不是夹具）：这就是入口 jar 里那一条路径，产物里缺了它发行件仍然起不来。
        Versions.Snapshot shipped = Versions.resolve(Optional.empty(), Versions.class.getClassLoader());
        assertEquals(SHIPPED_LABEL, shipped.source());
        assertFalse(shipped.identities().isEmpty(), "类路径那份版本表不许是空的");

        Versions.Snapshot fromRepository = Versions.resolve(
                Optional.of(ClauseRegistry.resolveRepositoryRoot()), bareClasspath());
        assertEquals(fromRepository.identities(), shipped.identities(),
                "随包发出去的那份与仓库那份在开发机上必须逐条相同：不同就说明发布链路把内容换掉了");
    }

    @Test
    void theRepositoryCopyWinsWhenBothExistAndAgree(@TempDir Path repository, @TempDir Path shipped)
            throws IOException {
        // 开发形态行为不变：两处都在且一致时，读的是仓库那份。
        writeTable(repository, """
                {"identities":[{"id":"minecraft","version":"1.20.1"},{"id":"forge","version":"47.4.28"}]}
                """);
        writeTable(shipped, """
                {"identities":[
                  {"id":"forge","version":"47.4.28"},
                  {"id":"minecraft","version":"1.20.1"}
                ]}
                """);
        try (URLClassLoader classpath = classpathOf(shipped)) {
            Versions.Snapshot snapshot = Versions.resolve(Optional.of(repository), classpath);
            assertEquals("1.20.1", snapshot.identities().get("minecraft"));
            assertTrue(snapshot.source().startsWith(repository.toAbsolutePath().normalize().toString()),
                    "两处一致时开发形态仍读仓库那份，实际来源 " + snapshot.source());
        }
    }

    @Test
    void neitherSourceMeansRefusalWithTheRegisteredCode(@TempDir Path emptyRepository, @TempDir Path emptyClasspath)
            throws IOException {
        try (URLClassLoader classpath = classpathOf(emptyClasspath)) {
            IllegalStateException refused = assertThrows(IllegalStateException.class,
                    () -> Versions.resolve(Optional.of(emptyRepository), classpath),
                    "两处都没有时必须拒绝——不许回退到任何硬编码版本");
            assertTrue(refused.getMessage().startsWith(Refusals.VERSION_IDENTITY_ABSENT),
                    "拒绝必须带登记的码 " + Refusals.VERSION_IDENTITY_ABSENT + "，实际是 " + refused.getMessage());
            assertTrue(refused.getMessage().contains(Versions.IDENTITIES_SOURCE),
                    "拒绝理由要点名找的是哪张表：" + refused.getMessage());
            assertTrue(refused.getMessage().contains(SHIPPED_LABEL),
                    "拒绝理由要点名找过类路径那一处：" + refused.getMessage());
            assertTrue(refused.getMessage().contains("仓库"),
                    "拒绝理由要点名找过仓库那一处：" + refused.getMessage());
        }
    }

    @Test
    void twoCopiesThatDisagreeAreRefusedAndEveryFieldIsNamed(@TempDir Path repository, @TempDir Path shipped)
            throws IOException {
        writeTable(repository, """
                {"identities":[{"id":"minecraft","version":"1.20.1"},{"id":"forge","version":"47.4.28"}]}
                """);
        writeTable(shipped, """
                {"identities":[{"id":"minecraft","version":"1.20.1"},{"id":"forge","version":"47.1.0"}]}
                """);
        try (URLClassLoader classpath = classpathOf(shipped)) {
            IllegalStateException refused = assertThrows(IllegalStateException.class,
                    () -> Versions.resolve(Optional.of(repository), classpath),
                    "两处都在但内容不一致时必须显式拒绝——按「仓库优先」挑一份会让开发机的表悄悄覆盖发行件");
            String message = refused.getMessage();
            assertTrue(message.contains("不一致"), "要有「不一致」这个判定词：" + message);
            assertTrue(message.contains(repository.toAbsolutePath().normalize().toString()),
                    "要点名仓库那一处来源：" + message);
            assertTrue(message.contains(SHIPPED_LABEL), "要点名类路径那一处来源：" + message);
            assertTrue(message.contains("forge") && message.contains("47.4.28") && message.contains("47.1.0"),
                    "要点名不一致的字段与两侧的值：" + message);
            assertFalse(message.contains("身份 minecraft"),
                    "只许点名真正不一致的字段；把一致的那条也列出来，读的人会去查一个没坏的地方：" + message);
        }
    }

    @Test
    void twoCopiesThatOnlyDifferInFormattingAreNotADrift(@TempDir Path repository, @TempDir Path shipped)
            throws IOException {
        writeTable(repository, """
                {"identities":[{"id":"minecraft","version":"1.20.1"},{"id":"forge","version":"47.4.28"}]}
                """);
        writeTable(shipped, """
                {
                  "identities" : [
                    { "version" : "47.4.28", "id" : "forge" },
                    { "version" : "1.20.1", "id" : "minecraft" }
                  ]
                }
                """);
        try (URLClassLoader classpath = classpathOf(shipped)) {
            Versions.Snapshot snapshot = Versions.resolve(Optional.of(repository), classpath);
            assertEquals("1.20.1", snapshot.identities().get("minecraft"),
                    "排版与键序不同不是「两份表分叉」，比的是解析后的身份，不是字节");
        }
    }

    @Test
    void aDisagreeingBucketIsAlsoNamed(@TempDir Path repository, @TempDir Path shipped) throws IOException {
        writeTable(repository, """
                {"identities":[{"id":"minecraft","version":"1.20.1"}],
                 "buckets":{"1.21.1":{"minecraft":"1.21.1","forge":"52.1.20"}}}
                """);
        writeTable(shipped, """
                {"identities":[{"id":"minecraft","version":"1.20.1"}],
                 "buckets":{"1.21.1":{"minecraft":"1.21.1","forge":"52.0.0"}}}
                """);
        try (URLClassLoader classpath = classpathOf(shipped)) {
            IllegalStateException refused = assertThrows(IllegalStateException.class,
                    () -> Versions.resolve(Optional.of(repository), classpath));
            assertTrue(refused.getMessage().contains("桶「1.21.1」的身份 forge"),
                    "桶里的值分叉同样要点名到桶：" + refused.getMessage());
            assertTrue(refused.getMessage().contains("52.0.0"), "还要给两侧的值：" + refused.getMessage());
        }
    }

    private static void writeTable(Path root, String json) throws IOException {
        Path file = Files.createDirectories(root.resolve("contracts")).resolve("version-identity.json");
        Files.writeString(file, json, StandardCharsets.UTF_8);
    }

    private static URLClassLoader classpathOf(Path root) throws IOException {
        return new URLClassLoader(new URL[] {root.toUri().toURL()}, null);
    }

    private static ClassLoader bareClasspath() {
        return new ClassLoader(null) {};
    }
}
