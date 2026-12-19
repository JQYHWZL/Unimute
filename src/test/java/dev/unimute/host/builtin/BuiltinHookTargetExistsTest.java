package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 内置注入源声明的**目标类**与**注入方法（名 + 描述符）**必须真的存在于编译视图里。
 *
 * <h2>它补的那个洞</h2>
 *
 * <p>写这条用例的直接原因是一次真实事故：两个已经合进主线的钩子（重生复制、断线）把 {@code @Mixin} 目标写成了
 * {@code net.minecraft.server.level.class_3222} / {@code net.minecraft.server.players.class_3324}，
 * 而我们的编译视图与运行期都是**扁平**的 intermediary 名（{@code net.minecraft.class_3222}）。
 * 引擎按名字解析站点，解析不到就按缺席记账（`builtin-site … state=absent`）——
 * **游戏照样起，那两条事件永远不发，而「已投递」表上写着我们派发。**
 *
 * <p><b>为什么这类错误比编译错危险一个量级</b>：mapped 名（mojmap 带包层级）与 intermediary 扁平名混用，
 * 在源码里长得完全正常——编译通过、其它用例全绿，只有真启动才看得出来；而真启动在本项目里是稀缺资源。
 * 方法这一层同理：名字少一个字母、描述符里少一个参数，同样只是静默 absent。
 *
 * <p>所以两样都判，且都拿**编译视图 jar 里的原文**比（不手算、不凭印象）：
 * <ol>
 *   <li>目标类在 {@code libs/minecraft-1.20.1-intermediary.jar} 里存在；</li>
 *   <li>该类声明了钩子写的那个 {@code 名 + 描述符}（用 ASM 读真字节，不看源码字符串）。</li>
 * </ol>
 *
 * <p>下限断言：扫到的目标 / 选择器太少就判假绿——枚举走空了，这条用例什么都没验。
 */
class BuiltinHookTargetExistsTest {

    private static final Path HOOKS = Path.of("src/main/java/dev/unimute/host/builtin");

    /** 编译视图：与运行期同一套扁平 intermediary 名（{@code net/minecraft/class_XXXX}）。 */
    private static final Path CLIENT_JAR = Path.of("libs/minecraft-1.20.1-intermediary.jar");

    private static final Pattern MIXIN_TARGET =
            Pattern.compile("@Mixin\\(targets\\s*=\\s*\"([^\"]+)\"");

    @Test
    void everyBuiltinHookTargetsAClassThatExistsInTheCompileView() throws IOException {
        Map<String, Set<String>> methods = compileViewMethods();
        assertTrue(!methods.isEmpty(), "编译视图 jar 读出来是空的：" + CLIENT_JAR);

        List<String> problems = new ArrayList<>();
        int targets = 0;
        for (Path source : hookSources()) {
            String text = Files.readString(source, StandardCharsets.UTF_8);
            Matcher matcher = MIXIN_TARGET.matcher(text);
            while (matcher.find()) {
                targets++;
                String target = matcher.group(1);
                if (!methods.containsKey(target)) {
                    problems.add(source.getFileName() + " -> " + target
                            + "：编译视图里没有这个类。运行期站点解析会按缺席记账（builtin-site state=absent），"
                            + "事件永远不发，而「已投递」表上写着已派发。intermediary 名是扁平的"
                            + "（net.minecraft.class_XXXX），不要带 mojmap 的包层级");
                }
            }
        }
        assertTrue(targets >= 10,
                "扫到的 @Mixin 目标太少（" + targets + "）：枚举走空了这条用例就是假绿");
        assertTrue(problems.isEmpty(), "内置钩子的目标类必须存在：" + problems);
    }

    @Test
    void everyInjectionSelectorMatchesARealMethodInTheCompileView() throws IOException {
        Map<String, Set<String>> methods = compileViewMethods();
        List<String> problems = new ArrayList<>();
        int selectors = 0;
        for (Path source : hookSources()) {
            String text = Files.readString(source, StandardCharsets.UTF_8);
            Matcher targetMatcher = MIXIN_TARGET.matcher(text);
            if (!targetMatcher.find()) {
                continue;
            }
            String target = targetMatcher.group(1);
            Set<String> declared = methods.get(target);
            if (declared == null) {
                continue;
            }
            for (String block : injectBlocks(text)) {
                String selector = methodSelector(block);
                if (selector == null) {
                    continue;
                }
                selectors++;
                if (!declared.contains(selector)) {
                    problems.add(source.getFileName() + " -> " + target + "#" + selector
                            + "：编译视图里没有这个 名+描述符。缺一个参数或多一个参数，引擎都按零匹配记 absent"
                            + "——事件不发，而看起来一切正常");
                }
            }
        }
        assertTrue(selectors >= 10,
                "扫到的注入选择器太少（" + selectors + "）：枚举走空了这条用例就是假绿");
        assertTrue(problems.isEmpty(), "内置钩子的注入点必须真的存在：" + problems);
    }

    /** 编译视图里每个类的 {@code 名+描述符} 集合（含构造器，按 ASM 读到的原文）。 */
    private static Map<String, Set<String>> compileViewMethods() throws IOException {
        Map<String, Set<String>> methods = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(CLIENT_JAR.toFile())) {
            List<? extends ZipEntry> entries = zip.stream()
                    .filter(entry -> entry.getName().endsWith(".class"))
                    .toList();
            for (ZipEntry entry : entries) {
                String className = entry.getName()
                        .substring(0, entry.getName().length() - ".class".length())
                        .replace('/', '.');
                Set<String> found = new LinkedHashSet<>();
                try (InputStream in = zip.getInputStream(entry)) {
                    new ClassReader(in.readAllBytes()).accept(new ClassVisitor(Opcodes.ASM9) {
                        @Override
                        public MethodVisitor visitMethod(int access, String methodName, String descriptor,
                                String signature, String[] exceptions) {
                            found.add(methodName + descriptor);
                            return null;
                        }
                    }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                }
                methods.put(className, found);
            }
        }
        return methods;
    }

    /** 源码里每一个 {@code @Inject(...)} 的参数块（按括号配对切，能跨行与字符串拼接）。 */
    private static List<String> injectBlocks(String text) {
        List<String> blocks = new ArrayList<>();
        int from = 0;
        while (true) {
            int start = text.indexOf("@Inject(", from);
            if (start < 0) {
                return blocks;
            }
            int index = start + "@Inject(".length();
            int depth = 1;
            while (index < text.length() && depth > 0) {
                char ch = text.charAt(index);
                if (ch == '(') {
                    depth++;
                } else if (ch == ')') {
                    depth--;
                }
                index++;
            }
            blocks.add(text.substring(start, index));
            from = index;
        }
    }

    /**
     * 注解里的 {@code method = "…"}：把拼接的字符串片段接起来，按第一个逗号截断。
     *
     * <p>JVM 方法描述符里不会出现逗号，所以「切到第一个逗号」不会切坏选择器；
     * {@code method} 写在 {@code at} 之后时，右侧没有别的元素，截断也照样正确。
     */
    private static String methodSelector(String block) {
        int at = block.indexOf("method");
        if (at < 0) {
            return null;
        }
        int assign = block.indexOf('=', at);
        if (assign < 0) {
            return null;
        }
        int end = block.indexOf(',', assign);
        String segment = end < 0 ? block.substring(assign) : block.substring(assign, end);
        String[] quoted = segment.split("\"");
        StringBuilder joined = new StringBuilder();
        for (int i = 1; i < quoted.length; i += 2) {
            joined.append(quoted[i]);
        }
        return joined.isEmpty() ? null : joined.toString();
    }

    private static List<Path> hookSources() throws IOException {
        try (Stream<Path> files = Files.list(HOOKS)) {
            return files.filter(path -> path.getFileName().toString().endsWith(".java")).sorted().toList();
        }
    }
}
