package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Fabric 的**模型 API** 那一族由 `fabric-api` 模组自己提供，我们一个类都不垫。
 *
 * <p><b>为什么要有这条守卫</b>：同一个 FQN 两份定义是这个仓里最贵的一类缺陷——模组字节码在宿主加载器里
 * 解析到我们那份、模组自己的那份被拒绝，症状是链接期 {@code NoClassDefFoundError} 或
 * {@code instanceof} 静默为假。批 45 已经把 {@code net/fabricmc/fabric/api/event/**} 那 36 个类撤干净，
 * 但 {@code api/client/model/loading/v1/ModelModifier} 漏了下来：它没人引用、编译期不报、运行期才炸。
 * 所以判据不能是「有没有人引用」，只能是「这个目录下有没有类」。
 *
 * <p><b>为什么只锁模型那一族</b>：{@code net/fabricmc/fabric/**} 下还剩几十个别的族的垫片（网络/渲染/查找…），
 * 它们按 lifecycle / networking / rendering / screen 分模块逐批撤，各有各的批次。这里只锁本批的命名空间，
 * 免得下一个人再往 {@code api/client/model/**} 加回一个「反正没人引用」的类。
 *
 * <p><b>判据在哪一类输入上会红</b>：
 * <ul>
 *   <li>{@code src/main/java/net/fabricmc/fabric/api/client/model/**} 下出现任何 {@code .java} → 红；</li>
 *   <li>仓库根指错（那里没有 {@code src/main/java/net/fabricmc/fabric}）→ 红（不是跳过）：
 *       否则「模型目录不存在」会被当成合格，这条判据就永远绿。</li>
 * </ul>
 */
class NoFabricModelApiShimTest {

    /** 本批锁定的命名空间：Fabric 模型 API 那一族。 */
    private static final String MODEL_API = "src/main/java/net/fabricmc/fabric/api/client/model";

    /**
     * 根证明：它必须存在，用来区分「这棵树里确实没有模型族的类」与「仓库根指错了」。
     *
     * <p>取 `net/fabricmc` 这一级而不是 `net/fabricmc/fabric`：后者在 fabric-api 垫片整体退役后
     * **整棵目录都不存在了**（`fix/retire-fabric-api-shims`），拿它当根证明会让这条判据永远红——
     * 而它要守的是「模型族不许有类」，不是「fabric 垫片树还在」。
     */
    private static final String FABRIC_NAMESPACE = "src/main/java/net/fabricmc";

    @Test
    void noClassSurvivesUnderTheFabricModelApiNamespace() throws Exception {
        Path root = repoRoot();
        assertTrue(
                Files.isDirectory(root.resolve(FABRIC_NAMESPACE)),
                () -> "找不到 " + FABRIC_NAMESPACE + "：仓库根指错了（root=" + root
                        + "）。此时「模型目录不存在」不能算合格，否则这条判据会永远绿");
        Path model = root.resolve(MODEL_API);
        if (!Files.isDirectory(model)) {
            return;
        }
        List<String> survivors;
        try (Stream<Path> walk = Files.walk(model)) {
            survivors = walk.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".java"))
                    .map(path -> root.relativize(path).toString().replace('\\', '/'))
                    .sorted()
                    .toList();
        }
        assertTrue(
                survivors.isEmpty(),
                () -> "Fabric 模型 API 由 fabric-api 模组提供，我们不许垫同名类。这些文件必须删掉，"
                        + "而不是等运行期撞上两份定义：" + survivors);
    }

    /**
     * 仓库根：取 Gradle 测试的工作目录（默认就是工程根），再叠一层属性覆盖给命令行用。
     *
     * <p>不做「找不到就过」的兜底：CWD 不是仓库根时，下面那条 {@code src/main/java/net/fabricmc/fabric}
     * 存在性断言会直接红，而不是把「模型目录不存在」当成合格。
     */
    private static Path repoRoot() {
        String forwarded = System.getProperty("unimute.repoRoot");
        return forwarded == null ? Path.of("").toAbsolutePath() : Path.of(forwarded).toAbsolutePath();
    }
}
