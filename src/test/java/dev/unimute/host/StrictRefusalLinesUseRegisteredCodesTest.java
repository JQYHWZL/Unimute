package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * 严格档的判决行只许用**登记在册的码**，`tally` 的 `total` 必须是各桶之和（逻辑审计 D-16）。
 *
 * <p>缺陷形态：`LoaderMain` 的严格档印过 `refusal STRICT/UNMAPPED_DEBT detail=…` 与
 * `refusal STRICT/INJECTION_REFUSED count=…`——两个名字在四张码表里都不存在，于是报表按码聚合时
 * 凭空多出两栏「未登记码」；同一行的 `tally … CAPABILITY_GAP=N … total=0` 又是两个互斥的口径
 * （按 total 求和的人读到 0）。
 *
 * <p>为什么做成源码闸门：走一遍严格档要一整套真实装配（转换 → 预检 → 注入 → 宿主加载），
 * 而这条错的性质是「产出点自己拼了码串」，源码里就能判死。同族判据（`RefusalTableAlignmentGuardTest`、
 * `StaticCheckRulesTest`）也都是这个形态。
 *
 * <p>能红的读法：把严格档那两行改回 `refusal STRICT/UNMAPPED_DEBT …`，第一条断言即红。
 */
class StrictRefusalLinesUseRegisteredCodesTest {

    private static final Path LOADER_MAIN = Path.of("src/main/java/dev/unimute/host/LoaderMain.java");

    @Test
    void theStrictPathNeverPrintsACodeThatIsNotRegistered() throws IOException {
        String source = stripComments(Files.readString(LOADER_MAIN, StandardCharsets.UTF_8));

        assertFalse(source.contains("UNMAPPED_DEBT"),
                "`UNMAPPED_DEBT` 不在任何码表里：严格档要印就印 `UNMAPPED_DECLARATIONS`（登记在册的那一枚）");
        assertFalse(source.contains("INJECTION_REFUSED\""),
                "`INJECTION_REFUSED` 不在任何码表里：注入被拒只报数，不造码");
        assertFalse(source.contains("\"refusal STRICT/"),
                "判决行一律走 `RefusalLine` 的唯一拼法（行头是「桶/码」、字段由它拼），不许自己拼");
    }

    @Test
    void theTallyLineDoesNotHardcodeATotalThatContradictsItsBuckets() throws IOException {
        String source = stripComments(Files.readString(LOADER_MAIN, StandardCharsets.UTF_8));

        assertFalse(source.contains("total=0（严格档"),
                "`total` 是各桶之和：写死 0 与同一行的 `CAPABILITY_GAP=N` 互斥，按 total 求和的脚本会读到 0");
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
