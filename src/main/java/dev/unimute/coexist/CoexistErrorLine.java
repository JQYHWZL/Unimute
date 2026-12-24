package dev.unimute.coexist;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.merge.MergeFinding;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

/**
 * 冲突停止时的**结构化错误行**：码、双方、冲突键、最小见证，一行可机检。
 *
 * <p>游戏侧拿这一行弹窗；脚本按 {@code field=value} 取数。末段 {@code detail=} 是人话
 * （已由 {@link MergeFinding#detail()} 提供，里面没有换行），其余字段里含空格的键值一律
 * {@link URLEncoder} 编码，避免解析时被空格切断。
 *
 * <p>格式（字段顺序固定）：
 *
 * <pre>
 * COEXIST_CONFLICT code=… kind=… clause=… key=… parties=a,b minimal=a,b
 *                   singleton=a=true,b=true witnessed=true detail=…
 * </pre>
 */
public final class CoexistErrorLine {

    /** 结构化错误行的行首。 */
    public static final String PREFIX = "COEXIST_CONFLICT";

    private CoexistErrorLine() {}

    public static String render(MergeFinding finding, LoadRefusal refusal) {
        Map<String, Boolean> singletons = new TreeMap<>(finding.singletonVerdicts());
        StringBuilder line = new StringBuilder(PREFIX);
        line.append(" code=").append(refusal.code());
        line.append(" kind=").append(refusal.kind().name());
        line.append(" clause=").append(refusal.clause());
        line.append(" key=").append(encode(finding.target()));
        line.append(" parties=").append(String.join(",", finding.minimalSet()));
        line.append(" minimal=").append(String.join(",", finding.minimalSet()));
        line.append(" singleton=");
        boolean first = true;
        for (Map.Entry<String, Boolean> entry : singletons.entrySet()) {
            if (!first) {
                line.append(',');
            }
            line.append(entry.getKey()).append('=').append(entry.getValue());
            first = false;
        }
        line.append(" witnessed=").append(finding.witnessed());
        line.append(" detail=").append(finding.detail());
        return line.toString();
    }

    public static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    public static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
