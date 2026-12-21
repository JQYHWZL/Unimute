package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 「外部输入的定位点」不许再把开发机目录写进代码：这份名单上的文件只许经唯一定位点取输入。
 *
 * <h2>为什么是一条读源码的用例</h2>
 *
 * <p>第五节修的十一处里，Java 侧有一类只有这一种验法：那几处不是「算错了」，而是「默认值里藏了
 * 另一台机器的目录」。{@code System.getProperty("user.home") + "/.capy/work/corpus1201/..."} 在任何
 * 带家目录的机器上都能求值，行为测试测不出差别——它只在这台机器上命中、在别的机器上落空，而两边
 * 的结论（「语料没到」）读起来一样。所以判据只能落在**代码文本**上：这些文件里，注释之外不许出现
 * 本机路径。
 *
 * <p>名单是显式的（不是全仓扫描）：全仓扫描会把测试夹具里那些**故意**写出来的绝对路径
 * （{@code C:/game/...} 这类正被测的形态）一起判死。名单上每加一个文件，就是又一处「外部输入的
 * 唯一定位点」；加错文件会在第一次跑时红，不会静默放过。
 */
class ExternalInputLocatorsTest {

    /**
     * 本机路径特征。判的是**定位**，不是文案：{@code user.home} 拼出来的目录、盘符字面量、{@code Path.home()}。
     *
     * <p>拒绝行里写「语料通常落在 {@code $HOME/.capy/work/corpus1201}」是**取法说明**（照做就能有输入），
     * 与「没给输入就默认去那里读」是两件事：前者不改，后者必须清零。
     */
    private static final List<String> BANNED = List.of("user.home", "Path.home()",
            "D:/Minecraft", "D:\\\\Minecraft", "C:/Users", "C:\\\\Users", "/Users/");

    /** 名单：每一个都是「外部输入该从哪来」的唯一定位点或其消费者。 */
    private static final List<String> FILES = List.of(
            "src/test/java/dev/unimute/host/RealHostInputs.java",
            "src/test/java/dev/unimute/corpus/RealCorpus.java",
            "src/test/java/dev/unimute/convert/Corpus1201ProductionPathTest.java",
            "src/test/java/dev/unimute/convert/DependenciesReconcileRealArtifactTest.java",
            "src/test/java/dev/unimute/convert/NestedModulesRecursiveTest.java",
            "src/test/java/dev/unimute/convert/TinyNamespaceGuardTest.java",
            "src/test/java/dev/unimute/host/arbitration/DomainLedgerContractTest.java");

    @Test
    void noInputLocatorStillCarriesADevMachinePath() throws IOException {
        Path root = RealHostInputs.repoRoot();
        List<String> problems = new ArrayList<>();
        for (String relative : FILES) {
            Path file = root.resolve(relative);
            assertTrue(Files.isRegularFile(file), () -> "名单上的文件不在（改名单要同时说清为什么）: " + relative);
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (int index = 0; index < lines.size(); index++) {
                String code = stripComment(lines.get(index));
                for (String token : BANNED) {
                    if (code.contains(token)) {
                        problems.add(relative + ":" + (index + 1) + " 代码里出现本机路径特征 " + token
                                + " —— " + lines.get(index).trim());
                    }
                }
            }
        }
        assertEquals(List.of(), problems, "外部输入的定位点不许带开发机路径：");
    }

    /**
     * 抹掉行内注释与整行注释（`//`、`*`、`/*` 开头的 javadoc 行），保留字符串原文。
     *
     * <p>注释里出现开发机路径是**证据**（「此前这里是 D:/…」），不是依赖；把它一起判死会逼着后来者
     * 把证据删掉。只抹注释的边界，不试图解析 Java——这条用例要的是「代码里没有」，不是词法正确。
     */
    private static String stripComment(String line) {
        String trimmed = line.trim();
        if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) {
            return "";
        }
        int marker = line.indexOf("//");
        return marker >= 0 ? line.substring(0, marker) : line;
    }
}
