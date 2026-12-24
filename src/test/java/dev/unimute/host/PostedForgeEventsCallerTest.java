package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 「已投递表」的第二个判据：**投递点必须可达**。
 *
 * <h2>它补的那个洞</h2>
 *
 * <p>{@code PostedForgeEventsDriftTest} 只查「表里每一行都能在源码里找到 {@code post(new …)}」，
 * 而审计（UNIM-227）挖出来的形态是：{@code post} 调用**写在** {@code ForgeHooks#onLivingTick} /
 * {@code ForgeEventFactory#onPlayerClone} / {@code onStartEntityTracking} 里，而这三个方法在整棵树上
 * **零调用方**——真正该调它们的是原版方法的注入点，我们没接上。于是订阅扫描打一行
 * {@code EVENT_DISPATCHED_BY_SHIM} 就放行：日志说「已派发」，玩家永远收不到。
 *
 * <p>所以现在两个方向都钉住：
 * <ul>
 *   <li>{@link PostedForgeEvents#posted()} 里每一行的投递方法，必须在**别的文件**里有调用方；</li>
 *   <li>{@link PostedForgeEvents#notPostedByUs()} 里每一条，必须**仍然**没有调用方——
 *       哪天接上了，这条红，提示把它移回上面那张表。</li>
 * </ul>
 *
 * <p>反射投递那一行（{@code RegistryBridge#postCommonSetup}）不走前一条判据：它的调用方是通过
 * {@code HostLauncher} 的入口点钩子调的，方法名与类名不同名，逐条列出更可靠。
 */
class PostedForgeEventsCallerTest {

    /** 反射/间接投递：事件 → 真正发起投递的那个方法名（调用方在别的文件里）。 */
    private static final Map<String, String> INDIRECT = Map.of(
            "net/minecraftforge/fml/event/lifecycle/FMLCommonSetupEvent", "postCommonSetup",
            "net/minecraftforge/event/entity/EntityAttributeCreationEvent", "postEntityAttributeCreation");

    private static final Pattern POST = Pattern.compile("EVENT_BUS\\.post\\(\\s*new\\s+([A-Za-z0-9_$.]+)");

    private static final Pattern METHOD_DECL =
            Pattern.compile("^\\s*(?:public|private|protected)\\s+static\\s+[\\w<>\\[\\], .]+?\\s(\\w+)\\s*\\(");

    @Test
    void everyRowInThePostedTableHasACallerOutsideItsOwnFile() throws IOException {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> row : PostedForgeEvents.posted().entrySet()) {
            String event = row.getKey();
            String expected = INDIRECT.get(event);
            String method = expected != null ? expected : enclosingMethod(row.getValue());
            if (method == null) {
                problems.add(event + "：" + row.getValue() + " 找不到包住它的 static 方法");
                continue;
            }
            String siteFile = row.getValue().substring(0, row.getValue().indexOf(':'));
            if (!hasCallerOutside(method, siteFile)) {
                problems.add(event + " 的投递方法 " + method + "() 在 " + siteFile
                        + " 之外的任何文件里都没有调用方——表里写着「已派发」，实际永远收不到");
            }
        }
        assertTrue(problems.isEmpty(), "已投递表的每一行都必须有可达的投递点：" + problems);
    }

    @Test
    void theNotPostedTableStillHasNoCaller() throws IOException {
        assertFalse(PostedForgeEvents.notPostedByUs().isEmpty(), "这张表不许空着：它就是审计挖出来的那三条的落点");
        List<String> problems = new ArrayList<>();
        for (String event : PostedForgeEvents.notPostedByUs().keySet()) {
            if (PostedForgeEvents.posted().containsKey(event)) {
                problems.add(event + " 同时出现在两张表里：一张说我们投递、一张说我们不投递");
                continue;
            }
            String method = postingMethodOf(event);
            if (method == null) {
                problems.add(event + " 在源码里找不到它的 post(new …) 调用与方法名");
                continue;
            }
            if (hasCallerAnywhere(method, null)) {
                problems.add(event + " 的投递方法 " + method + "() 已经有调用方了：把它移回已投递表，"
                        + "否则我们会继续对一个已经能派发的事件记缺口");
            }
        }
        assertTrue(problems.isEmpty(), "「我们不代投递」这张表必须一直为真：" + problems);
    }

    /** 表里 {@code file:line} 上方最近的 {@code public static T name(} 的方法名。 */
    private static String enclosingMethod(String site) throws IOException {
        Path file = Path.of(site.substring(0, site.indexOf(':')));
        int line = Integer.parseInt(site.substring(site.indexOf(':') + 1));
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int index = Math.min(line, lines.size()) - 1; index >= 0; index--) {
            Matcher matcher = METHOD_DECL.matcher(lines.get(index));
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return null;
    }

    /** 在源码里找 {@code post(new <Event>…)} 并把它的包住方法名取出来。 */
    private static String postingMethodOf(String event) throws IOException {
        String simple = event.substring(event.lastIndexOf('/') + 1).replace('$', '.');
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int index = 0; index < lines.size(); index++) {
                    Matcher matcher = POST.matcher(lines.get(index));
                    if (!matcher.find()) {
                        continue;
                    }
                    if (!matcher.group(1).equals(simple)) {
                        continue;
                    }
                    for (int back = index; back >= 0; back--) {
                        Matcher declaration = METHOD_DECL.matcher(lines.get(back));
                        if (declaration.find()) {
                            return declaration.group(1);
                        }
                    }
                }
            }
        }
        return null;
    }

    private static boolean hasCallerOutside(String method, String siteFile) throws IOException {
        return hasCallerAnywhere(method, siteFile);
    }

    /**
     * {@code method(} 是否被调用过。
     *
     * @param exclude 排除这个文件（投递点自己那条声明不算调用方）；{@code null} 表示排除同名声明行即可
     */
    private static boolean hasCallerAnywhere(String method, String exclude) throws IOException {
        Pattern call = Pattern.compile("\\b" + Pattern.quote(method) + "\\s*\\(");
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                if (!call.matcher(text).find()) {
                    continue;
                }
                if (exclude != null && file.toString().replace('\\', '/').endsWith(exclude.replace('\\', '/'))) {
                    continue;
                }
                for (String line : text.split("\n")) {
                    if (!call.matcher(line).find()) {
                        continue;
                    }
                    // 声明行不算调用：方法名前面紧跟类型/修饰符的那一行。
                    if (METHOD_DECL.matcher(line).find()) {
                        continue;
                    }
                    return true;
                }
            }
        }
        return false;
    }
}
