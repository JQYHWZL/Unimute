package dev.unimute.paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「仓库根在哪」只有一处实现（{@link RepositoryRoot}），标记文件也只有一处（{@link RepositoryRoot#CONTRACT_MARKER}）。
 *
 * <h2>此前是几处</h2>
 *
 * <p>{@code ClauseRegistry} 自己找一遍（标记 = {@code contracts/clauses.json} **文件**，含代码来源那一档），
 * {@code Versions} 自己找一遍（标记 = {@code contracts/} **目录**，只有两档），
 * {@code RepositoryRoot} 又是一份。三份判据在「目录在、清单不在」这一格上给出不同答案，
 * 而那一格正是仓被改坏（或 {@code -Dunimute.repoRoot} 指到半拷贝）时的形态。
 *
 * <p>这一组钉两件事：属性那一档「显式给了就是它、给错就不算」（三档不许互相冒充），
 * 以及 {@code Versions} 里那份手写的向上搜索**已经没有了**（再写回来就红）。
 */
class RepositoryRootSingleImplementationTest {

    @Test
    void propertyTierIsExplicitAndNotBackfilledFromCwd(@TempDir Path root) throws IOException {
        Path marked = Files.createDirectories(root.resolve("marked").resolve("contracts"));
        Files.writeString(marked.resolve("clauses.json"), "{}", StandardCharsets.UTF_8);

        RepositoryRoot.Found found = RepositoryRoot.find(RepositoryRoot.CONTRACT_MARKER).orElseThrow();
        // 不设属性时靠 cwd 向上找；本仓库根一定带这个标记，所以这里只验「找得到」。
        assertTrue(Files.isRegularFile(found.root().resolve(RepositoryRoot.CONTRACT_MARKER)), found.root().toString());

        System.setProperty(RepositoryRoot.PROPERTY, root.resolve("marked").toString());
        try {
            RepositoryRoot.Found fromProperty = RepositoryRoot.find(RepositoryRoot.CONTRACT_MARKER).orElseThrow();
            assertEquals(root.resolve("marked").toAbsolutePath().normalize(), fromProperty.root());
            assertTrue(fromProperty.source().startsWith("property:"), fromProperty.source());
        } finally {
            System.clearProperty(RepositoryRoot.PROPERTY);
        }
    }

    @Test
    void propertyPointingAtADirectoryWithoutTheMarkerIsNotTreatedAsTheRoot(@TempDir Path root) throws IOException {
        Path bare = Files.createDirectories(root.resolve("bare").resolve("contracts"));
        Files.writeString(bare.resolve("other.json"), "{}", StandardCharsets.UTF_8);

        System.setProperty(RepositoryRoot.PROPERTY, root.resolve("bare").toString());
        try {
            RepositoryRoot.Found found = RepositoryRoot.find(RepositoryRoot.CONTRACT_MARKER).orElseThrow();
            assertFalse(found.source().startsWith("property:"),
                    "属性指到没有标记文件的目录时不许算数（否则「根找到了」与「找错了」分不开）: "
                            + found.source());
        } finally {
            System.clearProperty(RepositoryRoot.PROPERTY);
        }
    }

    @Test
    void layoutDepthHasOneAnswer() throws IOException {
        assertEquals(6, RepositoryRoot.LAYOUT_DEPTH,
                "缺省深度是「够到 build/judge-reports/runs/batch、又不满盘找」那个数；改了要一起改文档");
        for (String relative : List.of("src/main/java/dev/unimute/convert/SrgMapping.java",
                "src/main/java/dev/unimute/preflight/host/MappingTables.java")) {
            Path file = RepositoryRoot.find(RepositoryRoot.CONTRACT_MARKER).orElseThrow().root().resolve(relative);
            StringBuilder code = new StringBuilder();
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) {
                    continue;
                }
                code.append(line).append('\n');
            }
            assertTrue(code.toString().contains("RepositoryRoot.LAYOUT_DEPTH"),
                    relative + " 必须从 RepositoryRoot 取缺省深度（两处各写一个数会分叉）");
        }
    }

    @Test
    void noSecondUpwardSearchRemainsInVersions() throws IOException {
        Path source = RepositoryRoot.find(RepositoryRoot.CONTRACT_MARKER).orElseThrow().root()
                .resolve("src/main/java/dev/unimute/versions/Versions.java");
        List<String> lines = Files.readAllLines(source, StandardCharsets.UTF_8);
        StringBuilder body = new StringBuilder();
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) {
                continue;
            }
            body.append(line).append('\n');
        }
        String code = body.toString();
        assertFalse(code.contains("current.getParent()"),
                "Versions 里不许再有手写的向上搜索：仓库根判据只在 RepositoryRoot 一处");
        assertTrue(code.contains("RepositoryRoot"), "Versions 必须经 RepositoryRoot 取根");
    }
}
