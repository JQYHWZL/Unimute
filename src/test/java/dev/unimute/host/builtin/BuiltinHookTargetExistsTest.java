package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

/**
 * 内置注入源的 {@code @Mixin(targets = …)} 必须指向**编译视图里真的存在**的类。
 *
 * <h2>它补的那个洞</h2>
 *
 * <p>写这条用例的直接原因是一次真实事故：两个已经合进主线的钩子（重生复制、断线）
 * 把目标写成了 {@code net.minecraft.server.level.class_3222} / {@code net.minecraft.server.players.class_3324}，
 * 而我们的编译视图与运行期都是**扁平**的 intermediary 名（{@code net.minecraft.class_3222}）。
 * 引擎的站点解析按名字查，查不到就按「缺席」记账（`builtin-site … state=absent`）——游戏照样起，
 * 那两条事件永远不发，而「已投递」表上写着我们派发。
 *
 * <p><b>为什么必须是用例而不是约定</b>：这个错误在源码里长得完全正常（包名看起来像 mojmap），
 * 编译通过、其它用例全绿，只有真启动才看得出来；而真启动在本项目里是稀缺资源。
 * 这条用例把「名字指的东西存在」变成构建期可判的事。
 *
 * <p><b>覆盖范围</b>：只判「目标类存在」，不判注入方法是否存在（那里还有描述符匹配，
 * 由 {@code ForgeTickHookWiringTest} 对六条 tick 钩子逐条核对）。两处判据重叠的部分不冲突。
 */
class BuiltinHookTargetExistsTest {

    private static final Path HOOKS = Path.of("src/main/java/dev/unimute/host/builtin");

    /** 编译视图：与运行期同一套扁平 intermediary 名（`net/minecraft/class_XXXX`）。 */
    private static final Path CLIENT_JAR = Path.of("libs/minecraft-1.20.1-intermediary.jar");

    private static final Pattern MIXIN_TARGET =
            Pattern.compile("@Mixin\\(targets\\s*=\\s*\"([^\"]+)\"");

    @Test
    void everyBuiltinHookTargetsAClassThatExistsInTheCompileView() throws IOException {
        Set<String> present = new LinkedHashSet<>();
        try (ZipFile zip = new ZipFile(CLIENT_JAR.toFile())) {
            zip.stream()
                    .map(entry -> entry.getName())
                    .filter(name -> name.endsWith(".class"))
                    .forEach(name -> present.add(name.substring(0, name.length() - ".class".length()).replace('/', '.')));
        }
        assertTrue(!present.isEmpty(), "编译视图 jar 读出来是空的：" + CLIENT_JAR);

        List<String> problems = new ArrayList<>();
        int hooks = 0;
        for (Path source : hookSources()) {
            String text = Files.readString(source, StandardCharsets.UTF_8);
            Matcher matcher = MIXIN_TARGET.matcher(text);
            while (matcher.find()) {
                hooks++;
                String target = matcher.group(1);
                if (!present.contains(target)) {
                    problems.add(source.getFileName() + " -> " + target
                            + "：编译视图里没有这个类。运行期站点解析会按缺席记账（builtin-site state=absent），"
                            + "事件永远不发，而「已投递」表上写着已派发。intermediary 名是扁平的"
                            + "（net.minecraft.class_XXXX），不要带 mojmap 的包层级");
                }
            }
        }
        assertTrue(hooks >= 10,
                "扫到的 @Mixin 目标太少（" + hooks + "）：枚举走空了这条用例就是假绿");
        assertTrue(problems.isEmpty(), "内置钩子的目标类必须存在：" + problems);
    }

    private static List<Path> hookSources() throws IOException {
        try (Stream<Path> files = Files.list(HOOKS)) {
            return files.filter(path -> path.getFileName().toString().endsWith(".java")).sorted().toList();
        } catch (UncheckedIOException broken) {
            throw broken.getCause();
        }
    }
}
