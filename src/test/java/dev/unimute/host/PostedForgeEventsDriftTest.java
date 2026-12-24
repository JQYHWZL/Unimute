package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 「已投递表」（{@link PostedForgeEvents}）不许漂：表里每一行都必须指到一个**真实的投递点**。
 *
 * <p>这是 {@code PostedForgeEvents} 类注释里承诺的那个执行器（{@code PostedForgeEventsDriftTest}）。
 * 它防的形态很具体：**表里写了、但没人投递**——那时候订阅会被判成「已派发」而实际永远收不到，
 * 比记缺口更糟（缺口至少是诚实的）。
 *
 * <h2>两个方向，边界不同（这是刻意的）</h2>
 *
 * <ul>
 *   <li><b>表 → 源码</b>：每一行都要能在源码里找到投递点（`EVENT_BUS.post(new …)`），
 *       或者属于**已登记的反射投递**（{@code RegistryBridge#postCommonSetup} 那种 grep 不到 `post(new` 的形态，
 *       它在 {@link #REFLECTIVE} 里逐条列明并给出证据文件）。这是硬断言；</li>
 *   <li><b>源码 → 表</b>：只断言「表是已投递集合的子集」，**不**断言二者相等——
 *       仓库里投递的 Forge 事件有几十种，表只收「不改就会被记成假缺口」的那几行；
 *       把「源码投了但表里没有」判成漂，会把这张表逼成全量清单，那是另一种走样。</li>
 * </ul>
 */
class PostedForgeEventsDriftTest {

    /** 反射投递的条目：类名 → 证据文件（该文件里必须有这个类名的字面量）。 */
    private static final Map<String, String> REFLECTIVE = Map.of(
            "net/minecraftforge/fml/event/lifecycle/FMLCommonSetupEvent",
            "src/main/java/dev/unimute/host/RegistryBridge.java",
            "net/minecraftforge/event/entity/EntityAttributeCreationEvent",
            "src/main/java/dev/unimute/host/RegistryBridge.java");

    private static final Pattern POST = Pattern.compile("EVENT_BUS\\.post\\(\\s*new\\s+([A-Za-z0-9_$.]+)");

    @Test
    void everyTableEntryHasARealPostSite() throws IOException {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> entry : PostedForgeEvents.posted().entrySet()) {
            String event = entry.getKey();
            String site = entry.getValue();
            if (REFLECTIVE.containsKey(event)) {
                Path evidence = Path.of(REFLECTIVE.get(event));
                String text = Files.readString(evidence, StandardCharsets.UTF_8);
                String simple = event.substring(event.lastIndexOf('/') + 1);
                if (!text.contains(simple)) {
                    problems.add("反射投递条目没有证据：" + event + "（" + evidence + " 里没有 " + simple + "）");
                }
                continue;
            }
            Path file = Path.of(site.substring(0, site.indexOf(':')));
            if (!Files.isRegularFile(file)) {
                problems.add("投递点文件不存在：" + event + " -> " + site);
                continue;
            }
            String text = Files.readString(file, StandardCharsets.UTF_8);
            String simple = event.substring(event.lastIndexOf('/') + 1).replace('$', '.');
            if (!text.contains("post(new " + simple) && !text.contains("post(new " + simple.replace('.', '$'))) {
                problems.add("投递点文件里没有这条 post：" + event + " -> " + site);
            }
        }
        assertTrue(
                problems.isEmpty(),
                "已投递表的每一行都必须指到真实投递点（表里写了、没人派发比记缺口更糟）：" + problems);
    }

    @Test
    void theTableIsASubsetOfWhatTheCodeActuallyPosts() throws IOException {
        Set<String> posted = postedSimpleNames();
        assertFalse(posted.isEmpty(), "源码里一条 EVENT_BUS.post(new …) 都没扫到：判据本身失效了，不是「没人投递」");

        List<String> problems = new ArrayList<>();
        for (String event : PostedForgeEvents.posted().keySet()) {
            String simple = event.substring(event.lastIndexOf('/') + 1);
            if (REFLECTIVE.containsKey(event) || posted.contains(simple)) {
                continue;
            }
            problems.add(event + "（归一后 " + simple + "）不在已投递集合里");
        }
        assertTrue(problems.isEmpty(), "表里出现了源码从没投递过的类型：" + problems);
    }

    /** 源码里 {@code EVENT_BUS.post(new X)} 的类型名，归一成 {@code Owner$Nested} 形态。 */
    private static Set<String> postedSimpleNames() throws IOException {
        Set<String> names = new LinkedHashSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                Matcher matcher = POST.matcher(Files.readString(file, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    names.add(normalize(matcher.group(1)));
                }
            }
        }
        return names;
    }

    /** {@code TickEvent.ClientTickEvent} → {@code TickEvent$ClientTickEvent}；裸名原样返回。 */
    private static String normalize(String token) {
        int first = token.indexOf('.');
        if (first < 0) {
            return token;
        }
        return token.substring(0, first) + "$" + token.substring(first + 1);
    }
}
