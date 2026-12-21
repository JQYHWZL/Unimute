package dev.unimute.preflight.host;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * 版本 json 的库规则求值：**一份实现，两处调用**（{@code LoaderMain} 与 {@code HostIndexJarMain}）。
 *
 * <p>为什么必须只有一份：库清单的「声明几条」会直接决定 coverage 能不能说 COMPLETE。两处各写一份规则，
 * 症状会是「生成索引时算 126、运行期算 150」，而那正好让 coverage 永远 INCOMPLETE——把它记成加载器自己的问题。
 *
 * <p>口径（Mojang 启动器）：{@code rules} 缺席 = 适用；在场按顺序求值，**最后一条命中的规则说了算**，
 * 一条都没命中 = 不适用。只看 {@code os.name} / {@code os.arch} / {@code features}；我们不提供任何
 * features，所以「特性为真才适用」的规则一律不命中（不命中是安全方向：宁可少算一条库，
 * 也不把它算成本版本必须要有）。
 */
public final class LibraryApplicability {

    private LibraryApplicability() {}

    /** 这条库在本平台适不适用。 */
    public static boolean appliesOnThisPlatform(JsonNode library) {
        JsonNode rules = library.path("rules");
        if (!rules.isArray() || rules.isEmpty()) {
            return true;
        }
        boolean applicable = false;
        for (JsonNode rule : rules) {
            if (!matchesPlatform(rule)) {
                continue;
            }
            applicable = "allow".equals(rule.path("action").asText(""));
        }
        return applicable;
    }

    /**
     * 这条库是不是**我们要并进索引的那一件 artifact**：平台适用 **且** 它是主 artifact，不是分类器变体。
     *
     * <p>为什么分母要按它算：vanilla 1.20.1 的 `libraries[]` 有 88 条，其中 42 条是 `:natives-*` 分类器变体——
     * 它们不带 `downloads.artifact`，只有 `classifiers`。旧口径把它们的坐标按 maven 布局拼成
     * `…-natives-windows.jar` 再计入 `declared`，于是「这一版不需要它」被写成「我们缺件」：
     * 实测 `coverage=HOST_INCOMPLETE libs=64 declared=86 resolved=64 missing=22`，而那 22 条里绝大多数是这一类。
     *
     * <p>判据两面都守住：**有** `downloads.artifact.path` 的一律算（哪怕是分类器拼写，只要声明了 artifact 就是我们的目标）；
     * **没有** artifact 段时只认三列坐标（`group:artifact:version`）——四列是分类器变体，不并。
     */
    public static boolean isMergeableArtifact(JsonNode library) {
        if (!appliesOnThisPlatform(library)) {
            return false;
        }
        String artifactPath = library.path("downloads").path("artifact").path("path").asText("");
        if (!artifactPath.isBlank()) {
            return true;
        }
        return library.path("name").asText("").split(":").length == 3;
    }

    private static boolean matchesPlatform(JsonNode rule) {
        JsonNode os = rule.path("os");
        if (os.isObject()) {
            String name = os.path("name").asText("");
            if (!name.isEmpty() && !name.equalsIgnoreCase(currentOsName())) {
                return false;
            }
            String arch = os.path("arch").asText("");
            if (!arch.isEmpty() && !arch.equalsIgnoreCase(System.getProperty("os.arch", ""))) {
                return false;
            }
        }
        JsonNode features = rule.path("features");
        if (features.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = features.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                if (entry.getValue().asBoolean(false)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** 版本 json 里的 {@code os.name} 拼写：windows / osx / linux。 */
    public static String currentOsName() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.startsWith("win")) {
            return "windows";
        }
        if (os.contains("mac") || os.contains("darwin")) {
            return "osx";
        }
        return "linux";
    }
}
