package dev.unimute.contract;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.CodeLabels;
import dev.unimute.failure.LedgerCodes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * {@code docs/refusal-codes.json} 的唯一生成点：机器可读码表。
 *
 * <p>为什么要有它：IDE 侧与启动器要按「码表版本」显示中文提示，而码的中文文案只存在一处——
 * {@link CodeLabels} 那张表。任何第二份词表都会与它分叉，分叉之后同一条拒绝在界面上是一种说法、
 * 在日志里是另一种说法，读的人无从判断谁是对的。所以这份 JSON <b>只从表生成</b>，不手写、不抄。
 *
 * <p><b>两向可核对</b>：{@code RefusalCodesExportTest} 同时钉住两个方向——
 * 表里每个码都出现在 JSON 里、JSON 里每个码都能在表里查到；再用「生成结果与仓内文件逐字节相同」
 * 把第三条路堵死（改了表却忘了重新生成，构建就红）。
 *
 * <p><b>记账事件码不进这张表</b>：{@code EventCodes} 不是拒绝，它进统计会把通过率的分母判死
 * （见 {@code EventCodes} 类注释）。它由 {@code EventCodes} 自己那条线承载，这里只声明这条边界。
 *
 * <p><b>三族分开，不混</b>：{@code kind} 取 {@code refusal}（拒绝/缺陷/冲突/环境）、
 * {@code gap}（能力缺口，属于我方债）或 {@code ledger}（注入台账码：一条注入计划没按原样执行的原因，
 * 不参与判决、不进通过率分母）。三族的字段集不同，这是它们本来的样子：前两族来自 {@link CodeLabels}，
 * 有归属方（{@code category}）与契约条款（{@code clause}）；台账码来自 {@link LedgerCodes}，
 * <b>没有归属方、也没有条款</b>——给它编一个「归属」就是在报表里替一条放弃编造责任方。
 *
 * <p>字段：{@code code} 稳定码名、{@code kind} 三族之一、{@code category} 取 {@link CodeLabels.Owner}
 * 的枚举名（仅前两族）、{@code clause} 契约条款号（仅前两族）、{@code zh_hint} 给玩家的一句话
 * （仅前两族，与日志里那句同源）、{@code detail} 这一条的人话说明（仅台账族，取
 * {@link LedgerCodes#describe(String)}）。
 *
 * <p><b>台账码的说明不叫 {@code zh_hint}</b>：那个字段的含义是「玩家读到的那句话」，它后面站着第三方口吻
 * 的闸门；台账码的说明是给我们与开发者读的（「目标成员命中多条，无法判定落点」），借那个字段名等于
 * 把开发者措辞摊到玩家面前。字段名不同，闸门的扫描域也就自然不同，不需要在闸门里加例外。
 *
 * <p>顺序按 {@code code} 升序，输出只由三张表的内容决定——同一份登记两次生成必然逐字节相同。
 */
public final class RefusalCodesExport {

    /** 产物路径（相对仓库根）：release 打包按这个路径收进发行包。 */
    public static final String PATH = "docs/refusal-codes.json";

    /**
     * 产物版本。三族分开是结构性改动：只认旧字段的消费方（按 {@code reportVersion} 判断）应当看得见它，
     * 而不是拿少了一半字段的条目继续跑。
     */
    static final int REPORT_VERSION = 2;

    /** 表头说明：IDE 侧靠它判断这份文件的翻译从哪来、边界在哪。 */
    static final String NOTE =
            "由 CodeLabels 与 LedgerCodes 两张单一来源生成；翻译取 zh_hint，不许在别处另写一套。"
            + "kind 分三族：refusal（拒绝/缺陷/冲突/环境）、gap（能力缺口，我方债）、"
            + "ledger（注入台账码，不参与判决）。前两族带 category / clause / zh_hint，"
            + "台账码没有归属方与条款，说明写在 detail 里。"
            + "记账事件码（EventCodes）不进本表。";

    /**
     * 本表只收**拒绝码**：判据是「这个名字有声明处」（{@code Refusals.declaredCodes()} ∪
     * {@code CapabilityGapCodes.all()}），可判定、不需要名单。
     *
     * <p>为什么要有这一道：事件码与装配期崩溃标记**不产出拒绝判决**，它们一旦出现在按码聚合的拒绝表里，
     * 读的人会把一次崩溃算成一次拒绝——那是「exit=1 与拒绝同形」的第二版。判据写成结构式的（有没有声明处），
     * 而不是「不许出现某某名字」的黑名单：名单半年后没人敢删，而「有没有声明处」永远查得出来。
     *
     * <p>越界即抛：不在两张码表里的名字出现在 {@code CodeLabels} 里，说明有人在表外造了词，本该在登记那一步就炸。
     */
    private static void requireRefusalCode(Set<String> refusalCodes, String code) {
        if (!refusalCodes.contains(code)) {
            throw new IllegalStateException(
                    "码表里出现了不属于拒绝码的名字：" + code
                            + "——本表只导出拒绝码/缺口码（有声明处的那些），事件码与崩溃标记不许进按码聚合的拒绝表");
        }
    }

    private RefusalCodesExport() {}

    /** 一整条记录，按 {@code code} 升序排；三族在同一个数组里，靠 {@code kind} 分开筛。 */
    private record Entry(String code, String kind, String category, String clause, String text) {
        boolean labelled() {
            return category != null;
        }
    }

    /** 生成整份 JSON 文本（UTF-8 文本，LF 换行，末尾带一个换行）。 */
    public static String json() {
        Set<String> gaps = new HashSet<>();
        for (CapabilityGapCodes.Code code : CapabilityGapCodes.Code.values()) {
            gaps.add(code.code());
        }
        List<CodeLabels.Label> labels = new ArrayList<>();
        Set<String> refusalCodes = new HashSet<>(dev.unimute.failure.Refusals.declaredCodes());
        // 缺口码的声明处是枚举本身：`all()` 已排除了「不算缺口」的那几个（它们仍是枚举成员、仍有拒绝文案）。
        for (CapabilityGapCodes.Code code : CapabilityGapCodes.Code.values()) {
            refusalCodes.add(code.code());
        }
        for (String code : CodeLabels.all()) {
            requireRefusalCode(refusalCodes, code);
            labels.add(CodeLabels.require(code));
        }
        List<String> ledgerCodes = LedgerCodes.all();
        Set<String> labelled = new HashSet<>(CodeLabels.all());
        // 有一批码同时是「标签表里的缺口码」与「台账码」——那不是重复登记，是同一件事的两面：
        // 缺口说明我们没做到什么，台账记下这次具体放弃了哪一条。它们按标签族导出（带归属方与条款），
        // 名字列在 overlap 里，这样「ledger 一族少了谁」查得出来，而不是看着少几个号猜。
        List<String> ledgerAlsoLabelled = new ArrayList<>();
        for (String code : ledgerCodes) {
            if (labelled.contains(code)) {
                ledgerAlsoLabelled.add(code);
            }
        }

        List<Entry> entries = new ArrayList<>();
        for (CodeLabels.Label label : labels) {
            // 归属那一栏是 Optional：empty 表示按定义算不出（本地表不折第二份）。导出的是**这份表的事实**，
            // 所以照实留空——折成某一个 Owner 等于在产物里伪造一个归属。
            entries.add(new Entry(label.code(), gaps.contains(label.code()) ? "gap" : "refusal",
                    label.owner().map(CodeLabels.Owner::name).orElse(null), label.clause(), label.player()));
        }
        for (String code : ledgerCodes) {
            if (labelled.contains(code)) {
                // 已在标签族里导出（带归属方与条款），这里不重复：一个码两条记录，按 kind 筛出来的
                // 两个集合都会各多一件，而两边都看不出多的那条是从哪来的。
                continue;
            }
            String hint = LedgerCodes.describe(code).orElseThrow(() -> new IllegalStateException(
                    "台账码没有说明文案：" + code + "——台账里的每一条都要能对玩家说清楚放弃了什么"));
            entries.add(new Entry(code, "ledger", null, null, hint));
        }
        entries.sort(Comparator.comparing(Entry::code));

        StringBuilder out = new StringBuilder();
        out.append("{\n");
        out.append("  \"reportVersion\": ").append(REPORT_VERSION).append(",\n");
        out.append("  \"tables\": [\"dev.unimute.failure.CodeLabels\", \"dev.unimute.failure.LedgerCodes\"],\n");
        out.append("  \"note\": ").append(quote(NOTE)).append(",\n");
        out.append("  \"overlap\": {\"ledgerAlsoLabelled\": [");
        for (int index = 0; index < ledgerAlsoLabelled.size(); index++) {
            out.append(quote(ledgerAlsoLabelled.get(index)));
            out.append(index + 1 < ledgerAlsoLabelled.size() ? ", " : "");
        }
        out.append("]},\n");
        out.append("  \"entries\": [\n");
        for (int index = 0; index < entries.size(); index++) {
            Entry entry = entries.get(index);
            out.append("    {\"code\": ").append(quote(entry.code()));
            out.append(", \"kind\": ").append(quote(entry.kind()));
            if (entry.labelled()) {
                out.append(", \"category\": ").append(quote(entry.category()));
                out.append(", \"clause\": ").append(quote(entry.clause()));
            }
            // 台账码的说明走 detail，不走 zh_hint：zh_hint 是「玩家读到的那句话」的字段，
            // 它有第三方口吻的闸门（PlayerFacingCopyVoiceTest）；台账码的说明是给我们与开发者读的
            // （「目标成员命中多条，无法判定落点」这类），混进 zh_hint 等于把开发者措辞摊到玩家面前。
            out.append(", ").append(entry.labelled() ? "\"zh_hint\": " : "\"detail\": ")
                    .append(quote(entry.text()));
            out.append('}');
            out.append(index + 1 < entries.size() ? ",\n" : "\n");
        }
        out.append("  ]\n");
        out.append("}\n");
        return out.toString();
    }

    /** JSON 字符串字面量。非 ASCII 原样输出（文件本身就是 UTF-8），只转义引号、反斜杠与控制字符。 */
    static String quote(String value) {
        StringBuilder out = new StringBuilder(value.length() + 2);
        out.append('"');
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (character < 0x20) {
                        out.append(String.format("\\u%04x", (int) character));
                    } else {
                        out.append(character);
                    }
                }
            }
        }
        out.append('"');
        return out.toString();
    }
}
