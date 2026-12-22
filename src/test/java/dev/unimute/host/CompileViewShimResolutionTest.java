package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 编译视图「表里这个接口我们有吗」的两向用例。
 *
 * <p>它存在的理由是一条实测读数：{@code build/at-view/*.jar} 里 {@code net/minecraftforge/**} 有 0 项，
 * 同一份日志里 {@code interface-injection gap … reason=interface-shim-absent} 53 行、{@code applied} 2 行，
 * 而被点名的接口在 {@code src/main/java} 下**全都在**。根因是判据只问了本进程 classpath，而生成编译视图的
 * {@code atgen} source set 的 classpath 上没有本工程主输出——「我们有」被答成「我们没有」。
 *
 * <h2>为什么正例要造源码根，而不是直接问仓库</h2>
 *
 * <p>测试进程的 classpath 上有主输出，直接问仓库会两条来源一起命中，测不出「源码那条路」有没有接上。
 * 所以正例把源码根换成一个临时目录，里面只放一个假接口：classpath 上没有它，只有源码这一路能答「有」。
 *
 * <h2>为什么还要一条表与源码的对账</h2>
 *
 * <p>表里任何一行点名的接口，我们都得真的定义它——否则编译视图会把它写进 {@code interfaces}，javac 直接
 * 编不过。这条对账把「表里加了新接口、源码里没跟上」变成本地可见的红，而不是等到统一构建。
 */
class CompileViewShimResolutionTest {

    private static final Path TABLE =
            Path.of("src", "main", "resources", "dev", "unimute", "host", "forge-interface-injection.tsv");

    /** 判据是静态的：每条用例自己换源码根，用完换回仓库布局，免得后一条读到前一条的临时目录。 */
    @AfterEach
    void restoreRepositoryLayout() {
        CompileView.shimSource(Path.of("src", "main", "java"));
    }

    @Test
    void anInterfaceThatOnlyExistsInOurOwnSourcesCountsAsSupplied(@TempDir Path root) throws IOException {
        Path file = root.resolve("net").resolve("minecraftforge").resolve("common").resolve("IForgeOnlyHere.java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "package net.minecraftforge.common; public interface IForgeOnlyHere {}\n",
                StandardCharsets.UTF_8);

        CompileView.shimSource(root);

        assertTrue(CompileView.suppliesInCompileView("net/minecraftforge/common/IForgeOnlyHere"),
                "源码里定义了这个接口，编译视图就该认为「我们有它」——否则接口注入在编译期被静默跳过、"
                        + "运行期却生效，两套视图对同一个类落出不同的 interfaces 集合");
        assertFalse(CompileView.suppliesInCompileView("net/minecraftforge/common/IForgeNotWrittenYet"),
                "源码里没有这个接口，就不能把它写进 interfaces：javac 会直接编不过");
    }

    @Test
    void aMissingShimSourceRootIsRefusedInsteadOfSilentlyNarrowing(@TempDir Path root) {
        CompileView.shimSource(root.resolve("no-such-directory"));

        // 名字必须**在 classpath 上也不存在**，否则 `classPresent || sourceDefines` 的短路会在第一路就返回，
        // 这条用例就测不到源码根那一侧（第一版挑的 IForgeLivingEntity 在主输出里，正好被短路掉）。
        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> CompileView.suppliesInCompileView("net/minecraftforge/common/IForgeNothingAtAllInAnyJar"),
                "源码根不在时必须带码拒：退回「只看 classpath」正是这条判据要修的那个静默形态");
        assertTrue(refused.getMessage().startsWith("COMPILE_VIEW_SHIM_SOURCE_ABSENT"),
                "拒绝要带码，读日志的人据此知道是用法问题而不是「我们少一个垫片」：" + refused.getMessage());
    }

    @Test
    void everyInterfaceTheTableNamesIsDefinedByUsOrByTheJdk() throws IOException {
        assertTrue(Files.isRegularFile(TABLE), "接口注入表不在：" + TABLE.toAbsolutePath());

        Set<String> wanted = new LinkedHashSet<>();
        for (String line : Files.readAllLines(TABLE, StandardCharsets.UTF_8)) {
            if (line.startsWith("#") || line.isBlank()) {
                continue;
            }
            String[] columns = line.split("\t", -1);
            if (columns.length < 3) {
                continue;
            }
            for (String name : columns[2].split(",")) {
                String trimmed = name.trim();
                if (!trimmed.isEmpty()) {
                    wanted.add(trimmed.replace('.', '/'));
                }
            }
        }
        assertFalse(wanted.isEmpty(), "表里一个接口都没解析出来：表格式变了，这条对账就失效了");

        List<String> unsupplied = wanted.stream()
                .filter(name -> !CompileView.suppliesInCompileView(name))
                .sorted()
                .toList();
        assertTrue(unsupplied.isEmpty(),
                "表里点了名、但我们既没有源码也没有 classpath 上的定义：" + unsupplied
                        + "——补一个接口 InjectionInfo 级别的垫片，或者从表里删掉那一行；"
                        + "留着会让编译视图写出 javac 解析不了的 interfaces");
    }
}
