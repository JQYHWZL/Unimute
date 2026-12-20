package dev.unimute.alias;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * 每一行别名的<b>依据都回到仓里的那一格常量上</b>，由用例打开文件逐条核。
 *
 * <p>这是别名表唯一防得住「查到了错的那一对」的手段：两个本来不同的语义被并成一个时，玩家的配方会把铁锭当金锭，
 * 而这种错在表里长得和正确行一样。所以表不许只写「两者同义」，必须写清「哪个文件的哪个字段、常量值是什么」，
 * 并且这里真的去把那个字段与那个值读出来。
 *
 * <p>三条判据：
 * <ol>
 *   <li>{@code evidence} 里点名的文件存在，且该文件里确有那个字段，字面值就是行里那个写法（Fabric 侧 {@code c:}、
 *       Forge 侧 {@code forge:} 前缀加上常量值）；</li>
 *   <li>Fabric 侧的标签路径必须等于字段名的小写形态——convention 命名就是这么定的，不一致说明抄错了行；</li>
 *   <li>只有一侧登记的「单边」行，必须能在对方常量表里证明<b>逐字段没有同词集</b>的字段：
 *       否则它该是一条正常的配对，写成单边就是在制造假的「没有对应写法」。</li>
 * </ol>
 */
class AliasEvidenceTest {

    private static final Path FABRIC_DIR = Path.of("retired/fabric-api-shims/net/fabricmc/fabric/api/tag/convention/v1");

    private static final Path FORGE_SOURCE = Path.of("src/main/java/net/minecraftforge/common/Tags.java");

    /**
     * 证据串里的锚：{@code <文件>: … 字段 FIELD = register|tag(…, "path")}。
     *
     * <p>两个根都收：Forge 侧是产品代码（{@code src/main/java/}），Fabric 侧是**退役存档**
     * （{@code retired/fabric-api-shims/}）——fabric-api 现在是独立模组，它的类不进我们的产物，
     * 但那份常量面仍是「上游写了什么」的证据，所以表引用存档、不引用产品路径。
     */
    private static final Pattern ANCHOR = Pattern.compile(
            "((?:retired/fabric-api-shims/|src/main/java/)[^:：]+):(?:[^\n]*?)字段 "
                    + "([A-Z0-9_]+) = (register|tag)\\(…, \"([^\"]+)\"\\)");

    private static final Pattern FABRIC_FIELD = Pattern.compile(
            "class_6862<[^>]+> ([A-Z0-9_]+) = register\\([^,]+, \"([^\"]+)\"\\)");

    private static final Pattern FORGE_FIELD = Pattern.compile(
            "class_6862<[^>]+> ([A-Z0-9_]+) = tag\\([^,]+, \"([^\"]+)\"\\)");

    private static final Pattern FORGE_INNER = Pattern.compile("public static final class (\\w+)");

    @Test
    void everyRowNamesARealFieldWhoseValueIsTheSpelling() throws IOException {
        AliasTable table = AliasTable.catalog();
        assertFalse(table.rows().isEmpty(), "表不许是空的");
        for (AliasRow row : table.rows()) {
            if (row.kind() == SemanticKind.CLASS) {
                verifyClassAnchor(row);
                continue;
            }
            Matcher anchor = ANCHOR.matcher(row.basis().evidence());
            assertTrue(anchor.find(), "依据里没有可复核的锚（文件 + 字段 + 常量值）：" + row);
            String file = anchor.group(1);
            String field = anchor.group(2);
            String path = anchor.group(4);
            Path source = Path.of(file);
            assertTrue(Files.exists(source), "依据点名的文件不存在：" + file + "（行：" + row.spelling() + "）");
            String text = Files.readString(source, StandardCharsets.UTF_8);
            assertTrue(text.contains(field), "依据点名的字段在文件里不存在：field=" + field + " file=" + file);
            assertTrue(text.contains("\"" + path + "\""),
                    "依据里的常量值在文件里不存在：path=" + path + " file=" + file);

            String expected = switch (row.notation()) {
                case FABRIC -> "c:" + path;
                case FORGE -> "forge:" + path;
            };
            String actual = row.kind() == SemanticKind.MEMBER
                    ? row.spelling().substring(row.spelling().indexOf('#') + 1)
                    : row.spelling();
            if (row.kind() == SemanticKind.MEMBER) {
                assertEquals("#" + field, "#" + actual, "成员行指向的字段名必须就是依据里那个字段：" + row);
                assertTrue(row.spelling().startsWith(row.notation() == AliasNotation.FABRIC
                        ? "net/fabricmc/" : "net/minecraftforge/"), "成员行的 owner 必须属于它的写法体系：" + row);
            } else {
                assertEquals(expected, actual, "行里的写法必须由依据里的常量值推出来：" + row);
            }
        }
    }

    /** 类行的锚是「哪个文件里有这个类（Forge 还要有那个内部类）」。 */
    private static void verifyClassAnchor(AliasRow row) throws IOException {
        String owner = row.spelling();
        String file = switch (row.notation()) {
            case FABRIC -> "retired/fabric-api-shims/" + owner + ".java";
            case FORGE -> "src/main/java/" + owner.substring(0, owner.indexOf('$')) + ".java";
        };
        Path source = Path.of(file);
        assertTrue(Files.exists(source), "类行点名的文件不存在：" + file + "（行：" + owner + "）");
        String text = Files.readString(source, StandardCharsets.UTF_8);
        if (owner.indexOf('$') >= 0) {
            String inner = owner.substring(owner.indexOf('$') + 1);
            assertTrue(text.contains("class " + inner),
                    "Forge 侧的类名指向内部类 " + inner + "，但 " + file + " 里没有它");
        }
        assertTrue(row.basis().evidence().contains(file),
                "类行的依据要指向它自己的文件：" + row.basis().evidence());
    }

    @Test
    void fabricTagPathsAreTheLowerCaseOfTheirFieldNames() throws IOException {
        Map<String, String> paths = fabricFields();
        for (AliasRow row : AliasTable.catalog().rows(SemanticKind.TAG)) {
            if (row.notation() != AliasNotation.FABRIC) {
                continue;
            }
            String path = row.spelling().substring("c:".length());
            String field = path.toUpperCase(java.util.Locale.ROOT);
            assertEquals(path, paths.get(field),
                    "Fabric convention 的标签路径就是字段名的小写形态；对不上说明这一行抄错了：" + row);
        }
    }

    @Test
    void singleSidedRowsCanProveTheOtherSideHasNoFieldOfTheSameWordSet() throws IOException {
        Map<String, String> fabricByField = fabricFields();
        Map<String, String> forgeByField = forgeFields();
        Set<String> fabricWords = wordSets(fabricByField.keySet());
        Set<String> forgeWords = wordSets(forgeByField.keySet());

        int singleSided = 0;
        for (AliasRow row : AliasTable.catalog().rows(SemanticKind.TAG)) {
            if (!row.basis().evidence().contains("只有这一侧登记")) {
                continue;
            }
            singleSided++;
            Matcher anchor = ANCHOR.matcher(row.basis().evidence());
            assertTrue(anchor.find(), row.toString());
            String field = anchor.group(2);
            Set<String> target = row.notation() == AliasNotation.FABRIC ? forgeWords : fabricWords;
            assertFalse(target.contains(words(field)),
                    "单边行声称对方没有对应写法，但对方常量表里有同词集的字段：" + field + "（行：" + row.spelling() + "）");
        }
        assertTrue(singleSided > 0,
                "「没有对应写法」这一档必须真的产得出来：表里至少要有一条单边行，否则那条未命中永远是纸上分支");
    }

    /** {@code <字段名> → 常量值}；Fabric 侧按文件顺序扫（同一注册表族一个文件）。 */
    private static Map<String, String> fabricFields() throws IOException {
        Map<String, String> fields = new LinkedHashMap<>();
        try (var files = Files.list(FABRIC_DIR)) {
            for (Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                if (!name.endsWith("Tags.java")) {
                    continue;
                }
                Matcher matcher = FABRIC_FIELD.matcher(Files.readString(file, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    fields.put(matcher.group(1), matcher.group(2));
                }
            }
        }
        return fields;
    }

    /** {@code <字段名> → 常量值}；Forge 侧一棵文件里五个内部类，字段名跨内部类唯一到足以比对同词集。 */
    private static Map<String, String> forgeFields() throws IOException {
        Map<String, String> fields = new LinkedHashMap<>();
        String inner = "";
        for (String line : Files.readAllLines(FORGE_SOURCE, StandardCharsets.UTF_8)) {
            Matcher innerMatcher = FORGE_INNER.matcher(line);
            if (innerMatcher.find()) {
                inner = innerMatcher.group(1);
            }
            Matcher matcher = FORGE_FIELD.matcher(line);
            if (matcher.find()) {
                fields.put(matcher.group(1), inner + ":" + matcher.group(2));
            }
        }
        return fields;
    }

    private static Set<String> wordSets(Set<String> fieldNames) {
        Set<String> sets = new LinkedHashSet<>();
        for (String field : fieldNames) {
            sets.add(words(field));
        }
        return sets;
    }

    private static String words(String field) {
        List<String> parts = new TreeSet<>(List.of(field.split("_"))).stream().toList();
        return String.join("+", parts);
    }
}
