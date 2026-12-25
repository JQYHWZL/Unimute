package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.gametest.BootstrappedGameTest;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 命令注册派发点的去重与留痕：同一个分发器实例只投一次事件，第二次要留下一行可追溯的痕迹。
 *
 * <p>为什么这条在 {`src/gameTest`}：它要**真的 fire 一次分发器**，而它会顺着 Forge shim 走到原版注册表的
 * 静态初始化（TPSCommand.register → class_2181.&lt;clinit&gt; → class_1937 → class_7924 →
 * class_7923.&lt;clinit&gt;），没 bootstrap 时原版自己抛 {`IllegalArgumentException: Not bootstrapped`}。
 * 仓库规矩写在 build.gradle 的 test 源集那段：{`src/test`} 用例不许触发注册表 &lt;clinit&gt;，需要注册表对象的
 * 用例走 {`src/gameTest`}。环境由 {@link BootstrappedGameTest} 在 {`@BeforeAll`} 里先 tryDetectVersion
 * 再 bootStrap；这一步**必须在抓 stdout 之前**——bootstrap 会把 System.out/err 换成日志流。
 */
class CommandRegisterDispatchGameTest extends BootstrappedGameTest {

    @Test
    void theSameDispatcherIsDispatchedOnlyOnceAndLeavesATrace() throws ClassNotFoundException {
        // 分发器按反射造：brigadier 在产品 classpath 上（运行时由宿主 jar 提供），但不在测试编译类路径上。
        // 这里要验的是「同一个实例只投一次」，用的就是分发器实例本身，不必把那个类型拖进测试编译面。
        // 先把「原版类型解析到哪份字节」说出来：这条用例此前红在一句
        // `NoSuchMethodError: 'class_2350[] class_2350.values()'`——根因是 `src/test/java/net/minecraft/class_2350.java`
        // 那个空占位桩**影子掉**了原版 jar 里的真类（测试输出目录排在依赖之前），而原版
        // `class_8235.<clinit>` 在静态初始化里就调 `values()`。桩已删；这条断言把同一形态变成一句人话，
        // 而不是一条指不到这里的 NoSuchMethodError。
        // **不初始化**：`Class.forName` 带 initialize=true 会拉起整条原版静态初始化链
        // （class_2350.<clinit> → class_2351.<clinit> → class_5699.<clinit> → 需要 org.joml.Vector3f）。
        // 这里只问「这个名字解析到哪个类、它有没有 values()」，不碰静态状态。
        Class<?> direction =
                Class.forName("net.minecraft.class_2350", false, CommandRegisterDispatchGameTest.class.getClassLoader());
        assertTrue(
                java.util.Arrays.stream(direction.getDeclaredMethods())
                        .anyMatch(method -> method.getName().equals("values")),
                "class_2350 必须解析到原版 jar 里那个枚举（它有编译器合成的 values()）；"
                        + "解析到测试源里的占位桩时，原版类的 <clinit> 会抛 NoSuchMethodError。来源="
                        + direction.getProtectionDomain().getCodeSource());
        Object dispatcher = newDispatcher();
        // 这条用例走的是**真**的 Forge 命令树：`ForgeCommand.install` → `TPSCommand.register` 会拉起
        // 原版 `Commands`/`Level`/`Registries` 的静态初始化，而它们要求原版先 bootstrap
        // （否则 `Bootstrap.checkBootstrapCalled` 抛 `IllegalArgumentException: Not bootstrapped`）。
        // 正常由 `Main` 做这两步；这里由 BootstrappedGameTest 的 @BeforeAll 补上，且**必须在抓 stdout 之前**——
        // bootstrap 会把 System.out/err 换成日志流，抓完之后再换就把这次捕获丢了。
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream stdout = System.out;
        try {
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            CommandRegisterDispatch.fire(dispatcher, null, null);
            CommandRegisterDispatch.fire(dispatcher, null, null);
        } finally {
            System.setOut(stdout);
        }

        List<String> lines = captured.toString(StandardCharsets.UTF_8).lines().toList();
        assertEquals(1,
                lines.stream().filter(line -> line.startsWith("command-register point=")).count(),
                "同一个分发器只许投一次事件（第二次会被 /forge 的安装方有意抛 already-registered）：" + lines);
        List<String> skipped = lines.stream()
                .filter(line -> line.startsWith("forge-command already-installed dispatcher="))
                .toList();
        assertEquals(1, skipped.size(), "第二次要留一行痕迹，否则「跳过」在日志里看不出来：" + lines);
        assertTrue(skipped.get(0).matches("forge-command already-installed dispatcher=[0-9a-f]+"),
                "痕迹要带分发器身份：" + skipped.get(0));
    }

    private static Object newDispatcher() {
        try {
            return Class.forName("com.mojang.brigadier.CommandDispatcher").getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException unavailable) {
            throw new AssertionError("测试运行期拿不到 brigadier 的 CommandDispatcher："
                    + "这条用例要的正是分发器实例本身", unavailable);
        }
    }
}
