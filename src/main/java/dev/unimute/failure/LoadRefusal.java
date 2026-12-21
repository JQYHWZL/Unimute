package dev.unimute.failure;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * 一次拒绝加载的结构化记录。构造即校验：拒绝理由不得空泛，必须引用真实条款，
 * 且归因标签必须与证据形态一致。
 *
 * <p>理由本身再过一遍规范化（{@link #normalizeDetail}）：不含运行时异常类名，长度不超过
 * {@value #MAX_DETAIL_CHARS} 字符。这两条是记录级不变量，不在各个调用点重复实现——理由要进入交付、
 * 统计与重生成指令，一条带堆栈残片或上万字的理由会把这些下游全部拖坏。
 */
public record LoadRefusal(
        String code,
        String subject,
        String clause,
        String detail,
        Attribution attribution,
        boolean residualAttribution) {

    private static final int MIN_DETAIL_LENGTH = 16;

    /** 单条拒绝理由的字符上限；超长时截断并在末尾标注截去的字节数。 */
    public static final int MAX_DETAIL_CHARS = 2000;


    /**
     * JVM 自带的异常消息形态：{@code Index 1 out of bounds for length 1}、
     * {@code String index out of range: -1}、{@code invalid distance too far back} 之类。
     *
     * <p>类名去掉之后，消息文本仍然是从 JVM 里抄出来的堆栈残片：它只说明「在哪里炸的」，
     * 说明不了我们的判据，而且把 JDK 的内部用词写进了交付物。这里一律换成形态描述，
     * 细节留在诊断输出里（stderr），不进拒绝记录。
     */
    private static final Pattern JVM_MESSAGE_SHAPE = Pattern.compile(
            "(?i)(?:index\\s+-?\\d+\\s+out\\s+of\\s+bounds\\s+for\\s+length\\s+\\d+"
                    + "|string\\s+index\\s+out\\s+of\\s+range\\s*:?\\s*-?\\d+"
                    + "|(?:source|destination)\\s+array\\s+of\\s+type\\s+.*"
                    + "|arraycopy:.*|negative\\s+array\\s+size"
                    + "|(?:invalid|unknown)\\s+(?:entry|distance|code|codes|compression|stored)\\s+.*"
                    + "|unexpected\\s+end\\s+of\\s+(?:ZIP|ZLIB|stream|file).*"
                    + "|invalid\\s+or\\s+corrupt\\s+jarfile.*)");

    private static final String JVM_MESSAGE_PLACEHOLDER = "字节码或压缩流形态非法（细节见诊断输出）";

    public LoadRefusal {
        code = requireText(code, "code");
        subject = requireText(subject, "subject");
        clause = requireText(clause, "clause");
        detail = normalizeDetail(requireText(detail, "detail"));
        if (attribution == null) {
            throw new IllegalArgumentException("拒绝记录必须携带归因证据，禁止无证据定责: " + code);
        }
        if (detail.length() < MIN_DETAIL_LENGTH) {
            throw new IllegalArgumentException(
                    "拒绝理由过短，属于空泛理由（需 ≥ " + MIN_DETAIL_LENGTH + " 字符）: " + detail);
        }
        // 条款核对：能拿到登记表就严格核（引用不存在的条款必须抛），拿不到就只留一条缺口。
        // 这里绝不能因为「条款表取不到」而让整个拒绝记录构造失败——那样一次真实的制品级失败会被
        // 换成一条加载器错，模组的失败就永久消失了。
        String clauseId = clause;
        dev.unimute.contract.ClauseRegistry.tryGetInstance().ifPresent(registry -> registry.require(clauseId));
    }

    public FailureKind kind() {
        return attribution.kind();
    }

    /**
     * 一行拒绝文本。开头那个桶名**必须查表得出**，不许在这里自己按 {@link #kind()} 推。
     *
     * <p>踩过的坑：`kind()` 只看归因形态，而统计桶还要看「这个码是不是已登记的能力缺口」。
     * 两处各自推导时，`create` 那 75 条缺口在行头被印成 `LOADER_DEFECT/…`、在 tally 里算进
     * `CAPABILITY_GAP=75`——数字一致、结论相反。报表读起来就是「75 个模组缺陷」，而实际是
     * 「75 笔我们的债」。所以桶名只有一个来源：{@link RefusalTally#bucketOf}。
     */
    @Override
    public String toString() {
        // 五格由 RefusalLine 独占：code 与 clause/reason 一起取自码表（这里用记录自己的 clause 覆盖，
        // 它已在构造时对过条款登记表），subject/detail 由本条记录提供。此前这里只拼 clause/subject/detail，
        // 于是同一条拒绝在宿主面没有 code=、在引导链面有——两个面各按自己那一套解析，读的人拿到的是空的。
        RefusalLine.Fields fields = RefusalLine.fieldsFor(code).clause(clause).subject(subject);
        // 缺口行多一格 family：那是「这笔债归哪一栏修」，由 CapabilityGapCodes 的家族表给；
        // 后面挂上归口泳道，读者不必再去查族表才知道该派给谁。
        CapabilityGapCodes.familyOf(code)
                .ifPresent(family -> fields.family(family.name() + ":" + CapabilityGapCodes.laneOf(family)));
        return RefusalLine.head(RefusalTally.bucketOf(this).name(), code) + " "
                + fields.detail(detail).render();
    }

    /**
     * 理由的两条规范化规则，顺序固定：先去类名，再压长度。
     *
     * <ol>
     *   <li><b>异常类名不脱敏</b>（主导者 2026-11-29 裁决）：{@code java.lang.IllegalStateException}
     *       这类二进制名不可能承载注入物，而「入口点抛了什么」往往是这条拒绝里最有用的证据。
     *       曾经把它替换成「运行时异常（类名已省略）」，结果模组抛了什么无从判断——脱敏脱掉了证据，只剩安慰。</li>
     *       {@code e.getClass().getSimpleName()} 拼进理由，理由是给复查者读的判据，不是堆栈摘要；</li>
     *   <li>超过 {@value #MAX_DETAIL_CHARS} 字符时截断，并在末尾写明原文长度与被截去的字节数——
     *       截断必须留痕，否则「理由被砍掉一半」这件事本身不可见。</li>
     * </ol>
     */
    /** 会打断「一行一条」的字符：换行、回车、制表、以及 Unicode 的行/段分隔符。 */
    private static final java.util.regex.Pattern CONTROL_FOLD =
            java.util.regex.Pattern.compile("[\r\n\t\u2028\u2029]+");

    private static String normalizeDetail(String detail) {
        String sanitized = detail;
        // 换行/回车/制表先折成空格：detail 会被整段拼进判决行（`REFUSED <artifact> … detail=…`），
        // 而判决行是按「行首词」取数的。模组随手一句多行异常消息（`boom` 后跟一行 `PASS sodium.jar`）
        // 就会在 stdout 上**多出一行**以 `PASS` 开头的文本——那不是攻击，是我们把别人给的文本原样拼进了判决通道。
        sanitized = CONTROL_FOLD.matcher(sanitized).replaceAll(" ");
        sanitized = JVM_MESSAGE_SHAPE.matcher(sanitized).replaceAll(JVM_MESSAGE_PLACEHOLDER);
        if (sanitized.length() <= MAX_DETAIL_CHARS) {
            return sanitized;
        }
        String removed = sanitized.substring(MAX_DETAIL_CHARS);
        String note = "……（理由超过 " + MAX_DETAIL_CHARS + " 字符已截断：原文 " + sanitized.length() + " 字符，截去 "
                + removed.getBytes(StandardCharsets.UTF_8).length + " 字节）";
        return sanitized.substring(0, MAX_DETAIL_CHARS - note.length()) + note;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("拒绝记录字段不得为空: " + field);
        }
        return value;
    }
}
