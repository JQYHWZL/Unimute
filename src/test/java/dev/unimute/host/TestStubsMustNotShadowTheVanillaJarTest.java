package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

/**
 * 测试源里的 {@code net/minecraft/**} 占位类**不许影子掉**测试运行期真有的那个类。
 *
 * <p>事故（2026-12-19，CI 3519/5 之一）：{@code src/test/java/net/minecraft/class_2350.java} 是当年「测试 JVM 里
 * 一个 MC 类都没有」时留下的空占位，只为让反射读得出描述符。后来 {@code build.gradle} 把
 * {@code libs/minecraft-1.20.1-intermediary.jar} 加进了 {@code testImplementation}（`CommandRegisterHookTest`
 * 需要真的命令分发器实例），测试源被编进 {@code build/classes/java/test}，**排在依赖之前**——
 * 于是 {@code class_2350} 解析到那个空占位，真原版类 {@code class_8235.<clinit>} 调
 * {@code class_2350.values()} 时炸 {@code NoSuchMethodError}。判据不是「这行代码写错了」，
 * 而是**同一个 FQN 在测试运行期有两份定义，影子那份缺少真类的方法**。
 *
 * <p>所以这条闸：扫 {@code src/test/java/net/minecraft/**} 的每个类，凡是它在测试运行期的原版 jar 里也有的，
 * 就必须出现在 {@link #ACCEPTED} 里，并写清理由与撤销条件。**不许静默容忍**——影子桩缺一个方法，
 * 症状会出现在调用它的原版类身上，而栈里一个字都不会提到测试桩。
 */
class TestStubsMustNotShadowTheVanillaJarTest {

    /** 测试运行期的那份原版 jar（`build.gradle` 的 `testImplementation` 同一份）。 */
    private static final Path VANILLA_JAR = Path.of("libs/minecraft-1.20.1-intermediary.jar");

    private static final Path TEST_SOURCES = Path.of("src/test/java/net/minecraft");

    /**
     * 还留着的影子桩：FQN → 为什么暂时留着、什么时候撤。**每撤一条都必须是因为桩真的删了。**
     *
     * <p>它们与 {@code class_2350} 是同一个形态（测试源里有一份、原版 jar 里也有一份），
     * 只是目前没有原版代码在测试里调用到它们缺的那些成员——这是运气，不是安全。
     */
    private static final Map<String, String> ACCEPTED = Map.of(
            "net.minecraft.class_2248",
            "测试用它构造假方块（`new class_2248(class_2689)`），真类没有这个构造器——换成真类要重写用它的用例；"
                    + "风险：它排在 classpath 前面，只在「测试不触碰真类成员」的路径上安全。撤销条件：那些用例改用真类或改写构造方式。",
            "net.minecraft.class_2487",
            "空占位（私有构造器），只为让签名里出现 `class_2487` 的地方反射读得出描述符；真类构造器完全不同。"
                    + "撤销条件：相关反射断言改成按名字读描述符。",
            "net.minecraft.class_2689",
            "与 class_2248 同族：测试构造 `new class_2689(Collection)` 喂给假方块，真类没有这个构造器。"
                    + "撤销条件：同上。",
            "net.minecraft.class_2769",
            "抽象假属性：测试实现它的三个方法当夹具，真类是接口且成员面不同。撤销条件：夹具改实现真接口。",
            "net.minecraft.class_2960",
            "测试用 `new class_2960(String)` 造标识符，真类没有这个构造器（是 `(String,String)`/`parse`）。"
                    + "撤销条件：用例改调真类的工厂方法。");

    @Test
    void noTestStubShadowsAClassTheRuntimeJarAlsoProvides() throws IOException {
        assertTrue(Files.isRegularFile(VANILLA_JAR),
                "测试运行期的原版 jar 不在（" + VANILLA_JAR.toAbsolutePath() + "）：这条闸问的就是「影子桩有没有盖住它」，"
                        + "没有它这条用例什么也证明不了");
        Set<String> jarClasses = jarClasses();
        List<String> shadowing = new ArrayList<>();
        for (String name : testStubClasses()) {
            if (jarClasses.contains(name) && !ACCEPTED.containsKey(name)) {
                shadowing.add(name);
            }
        }
        assertTrue(shadowing.isEmpty(),
                () -> "测试源里的 net/minecraft 占位类影子掉了测试运行期真有这个类："
                        + shadowing.stream().sorted().toList()
                        + " —— 影子那份排在 classpath 前面，原版代码调它缺的成员时会 NoSuchMethodError/NoSuchFieldError，"
                        + "而栈里只会指到调用它的原版类。删掉桩，或在 ACCEPTED 里写明理由与撤销条件。");
    }

    /** 原版 jar 里全部类（内部名形态）。 */
    private static Set<String> jarClasses() throws IOException {
        Set<String> names = new TreeSet<>();
        try (ZipFile zip = new ZipFile(VANILLA_JAR.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!entry.isDirectory() && name.endsWith(".class")) {
                    names.add(name.substring(0, name.length() - ".class".length()).replace('/', '.'));
                }
            }
        }
        return names;
    }

    /** 测试源里的占位类（点分名）：路径即包名，文件名即类名（含嵌套类由 {@code $} 表达，这里只看源文件）。 */
    private static List<String> testStubClasses() throws IOException {
        List<String> names = new ArrayList<>();
        if (!Files.isDirectory(TEST_SOURCES)) {
            return names;
        }
        try (var files = Files.walk(TEST_SOURCES)) {
            for (Path file : files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".java"))
                    .sorted()
                    .toList()) {
                String relative = TEST_SOURCES.relativize(file).toString().replace(java.io.File.separatorChar, '.');
                names.add("net.minecraft." + relative.substring(0, relative.length() - ".java".length()));
            }
        }
        return names;
    }

    /** 记录故意留着的桩时用：把源文件里声明的类型名读出来（包名 + 文件名就是 FQN，这里只做载体校验）。 */
    static Map<String, String> accepted() {
        return new TreeMap<>(ACCEPTED);
    }

    /** 让「桩文件确实存在」也被看见：ACCEPTED 里列了却不存在的条目就是过期登记。 */
    @Test
    void acceptedStubsStillExistSoTheListCannotRot() throws IOException {
        Set<String> present = new TreeSet<>(testStubClasses());
        List<String> vanished = ACCEPTED.keySet().stream().filter(name -> !present.contains(name)).toList();
        assertTrue(vanished.isEmpty(), () -> "ACCEPTED 里登记了已经不存在的影子桩，删掉这些条目：" + vanished);
        assertNonEmptyWhenListed();
    }

    private static void assertNonEmptyWhenListed() {
        // 登记表为空时这条注释就是它的全部：留桩必须有理由，理由不能是空串。
        accepted().values().forEach(reason -> assertTrue(reason != null && reason.length() > 10,
                "ACCEPTED 的每一条都要写清理由与撤销条件"));
    }

    /** 本文件的说明文本也钉一下编码，免得将来被写成非 UTF-8 后中文注释变问号。 */
    @Test
    void theRuleIsWrittenInUtf8() throws IOException {
        String self = Files.readString(Path.of("src/test/java/dev/unimute/host/TestStubsMustNotShadowTheVanillaJarTest.java"),
                StandardCharsets.UTF_8);
        assertTrue(self.contains("影子桩"), "规则正文必须是 UTF-8 中文（本仓库的注释规约）");
    }
}
