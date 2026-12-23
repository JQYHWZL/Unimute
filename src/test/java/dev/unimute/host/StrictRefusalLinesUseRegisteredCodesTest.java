package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 产品代码里不许**往码表外造词**（逻辑审计 D-16 的闸门）。
 *
 * <p>缺陷形态：`LoaderMain` 印过 `refusal STRICT/UNMAPPED_DEBT detail=…`（两处：单批装配与 keep-going）
 * 与 `reportDefect(…, "ASSEMBLE_ONLY_SINGLE_ARTIFACT_THREW", …)` ——三个名字在四张码表里都不存在，
 * 于是报表按码聚合时凭空多出「未登记码」栏；同一行的 `tally … CAPABILITY_GAP=N … total=0` 又是互斥口径。
 *
 * <p>为什么做成源码闸门：走一遍严格档要一整套真实装配（转换 → 预检 → 注入 → 宿主加载），
 * 而这条错的性质是「产出点自己拼了码串」，源码里就能判死。同族判据（`RefusalTableAlignmentGuardTest`、
 * `StaticCheckRulesTest`）也都是这个形态。**扫描面是整个 `src/main/java/dev/unimute`**，不是单个文件——
 * 这条错的第二处就在同文件的另一个分支里，只扫一个方法会漏。
 *
 * <p>更一般的「码形态字面量必须在码表里」由 `CodeTableReconciliation` 的「三类」判据承担（它按拒绝汇实参位置扫），
 * 这里只钉这三枚已确认的造词，避免手写一条会误伤 `"FULLY_EFFECTIVE"` 这类非码字面量的宽正则。
 *
 * <p>能红的读法：把任意一处改回上面那三个名字，对应的断言即红。
 */
class StrictRefusalLinesUseRegisteredCodesTest {

    /** 源码根：整个产品代码，不是一个文件。 */
    private static final Path SOURCES = Path.of("src/main/java/dev/unimute");

    /** 已确认「码表里没有」的造词：出现在产出点即红。 */
    private static final List<String> INVENTED = List.of(
            "UNMAPPED_DEBT",
            "INJECTION_REFUSED\"",
            "ASSEMBLE_ONLY_SINGLE_ARTIFACT_THREW");

    @Test
    void noProductFilePrintsACodeThatIsNotRegistered() throws IOException {
        List<String> offenders = new ArrayList<>();
        int scanned = 0;
        for (Path file : javaFiles()) {
            scanned++;
            String source = stripComments(Files.readString(file, StandardCharsets.UTF_8));
            for (String invented : INVENTED) {
                if (source.contains(invented)) {
                    offenders.add(SOURCES.relativize(file) + ": " + invented);
                }
            }
            if (source.contains("\"refusal STRICT/")) {
                offenders.add(SOURCES.relativize(file) + ": 手拼的 `refusal STRICT/`（判决行一律走 RefusalLine）");
            }
            if (source.contains("total=0（严格档")) {
                offenders.add(SOURCES.relativize(file) + ": `tally total` 写死 0 与各桶之和互斥");
            }
        }
        assertTrue(scanned >= 300, "只扫到 " + scanned + " 个产品文件，判据大概取错了根目录");
        assertTrue(offenders.isEmpty(), "产品代码里出现了码表外的码名或互斥的 tally 口径：\n  "
                + String.join("\n  ", offenders));
    }

    private static List<Path> javaFiles() throws IOException {
        try (Stream<Path> walk = Files.walk(SOURCES)) {
            return walk.filter(path -> path.toString().endsWith(".java")).sorted().toList();
        }
    }

    /** 剥掉注释，保留字符串与字符字面量：判据看的是「产出点写了什么」，注释里提到旧码名不算。 */
    private static String stripComments(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int index = 0;
        int length = text.length();
        while (index < length) {
            char current = text.charAt(index);
            if (current == '"' || current == '\'') {
                char quote = current;
                out.append(current);
                index++;
                while (index < length) {
                    char inner = text.charAt(index);
                    out.append(inner);
                    if (inner == '\\' && index + 1 < length) {
                        out.append(text.charAt(index + 1));
                        index += 2;
                        continue;
                    }
                    index++;
                    if (inner == quote) {
                        break;
                    }
                }
                continue;
            }
            if (current == '/' && index + 1 < length && text.charAt(index + 1) == '/') {
                int end = text.indexOf('\n', index);
                index = end < 0 ? length : end;
                continue;
            }
            if (current == '/' && index + 1 < length && text.charAt(index + 1) == '*') {
                int end = text.indexOf("*/", index + 2);
                index = end < 0 ? length : end + 2;
                continue;
            }
            out.append(current);
            index++;
        }
        return out.toString();
    }
}
