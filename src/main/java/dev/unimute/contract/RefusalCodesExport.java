package dev.unimute.contract;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.CodeLabels;
import dev.unimute.failure.LedgerCodes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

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
 * {@code gap}（能力缺口，属于加载器自己的问题）或 {@code ledger}（注入记录表码：一条注入计划没按原样执行的原因，
 * 不参与判决、不进通过率分母）。三族的字段集不同，这是它们本来的样子：前两族来自 {@link CodeLabels}，
 * 有归属方（{@code category}）与契约条款（{@code clause}）；记录码来自 {@link LedgerCodes}，
 * <b>没有归属方、也没有条款</b>——给它编一个「归属」就是在报表里替一条放弃编造责任方。
 *
 * <p>字段：{@code code} 稳定码名、{@code kind} 三族之一、{@code category} 取 {@link CodeLabels.Owner}
 * 的枚举名（仅前两族）、{@code clause} 契约条款号（仅前两族）、{@code zh_hint} 给玩家的一句话
 * （仅前两族，与日志里那句同源）、{@code detail} 这一条的人话说明（仅台账族，取
 * {@link LedgerCodes#describe(String)}）。
 *
 * <p><b>记录码的说明不叫 {@code zh_hint}</b>：那个字段的含义是「玩家读到的那句话」，它后面站着第三方口吻
 * 的闸门；记录码的说明是给我们与开发者读的（「目标成员命中多条，无法判定落点」），借那个字段名等于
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
    static final int REPORT_VERSION = 3;

    /** 表头说明：IDE 侧靠它判断这份文件的翻译从哪来、边界在哪。 */
    static final String NOTE =
            "由 Refusals / CapabilityGapCodes / HostCodes / LedgerCodes 四张单一来源生成；翻译取 zh_hint，"
            + "不许在别处另写一套。kind 分四族：refusal（拒绝/缺陷/冲突/环境）、gap（能力缺口，加载器侧的债）、"
            + "crash（加载器崩溃/运行期自报，归因写在 detail）、ledger（注入台账码，不参与判决）。"
            + "拒绝/缺口两族来自 CodeLabels，带 category / clause / zh_hint；崩溃码来自 HostCodes，"
            + "带 zh_hint 与 detail；台账码来自 LedgerCodes，说明写在 detail 里、没有归属方与条款。"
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
    /**
     * 这个名字属于哪一族。**四族的分区判据只此一处**，导出与用例都问它。
     *
     * <p>顺序即优先级：一个码可能同时是「标签表里的缺口码」与「记录码」——那不是重复登记，是同一件事的两面
     * （缺口说明我们没做到什么，台账记下这次具体放弃了哪一条）。一条记录一个 kind，按下面的顺序取第一个命中，
     * 谁也不靠遍历顺序说话。
     *
     * <p>四族之外的名字一律抛：那份名单是「有人在表外造了词」，本该在登记那一步就炸。
     */
    /**
     * 这个码属于哪一族。**分区判据只此一处**：导出、字段判据、用例都问它，谁也不许自己反推
     * （「记录码 − 标签码」那类反推是第二份判据，两边一旦分叉就会互相告状）。
     */
    public static String kindOf(String code) {
        // 引导链的拒绝码与 Refusals 同族：两者都是「带码拒绝 + 非零退出」，只是印的地方不同
        // （引导链在失败窗口上，Refusals 在拒绝行里）。分成两族会让报表把同一件事拆成两栏。
        if (dev.unimute.failure.Refusals.declaredCodes().contains(code) || bootCodes().contains(code)) {
            return "refusal";
        }
        // 用 `all()` 而不是 `values()`：`all()` 已经排除了「枚举里有、但按判据是模组的事」的那几个码
        // （`NOT_A_CAPABILITY_GAP`）。用 `values()` 会把它们当缺口导出——产物里于是出现
        // `kind=gap` 而 `category=MOD_DEFECT/OBSERVATION` 的行，按 kind 聚合就把模组缺陷算成我方缺口
        // （逻辑审计 D-05）。
        if (CapabilityGapCodes.all().contains(code)) {
            return "gap";
        }
        if (dev.unimute.failure.HostCodes.isRegistered(code)) {
            return "crash";
        }
        // 「既在标签表里、又是记录码」的码按标签族导出（带归属方与条款）：台账记的是这次具体放弃了哪一条，
        // 标签说的是我们没做到什么——同一件事的两面，产出面只给它一条记录，归属那一面优先。
        if (CodeLabels.of(code).isPresent()) {
            return "refusal";
        }
        if (LedgerCodes.isLedgerCode(code)) {
            return "ledger";
        }
        throw new IllegalStateException(
                "码表里出现了不属于四族任何一族的名字：" + code
                        + "——本表只导出拒绝码、缺口码、崩溃码、台账码（都有声明处的那四张表），表外造词在这里就炸");
    }

    private RefusalCodesExport() {}

    /** 一整条记录，按 {@code code} 升序排；三族在同一个数组里，靠 {@code kind} 分开筛。 */
    /**
     * 一条导出记录。{@code zhHint} 与 {@code detail} 互斥地由族决定：
     * 玩家能读到的那句话进 {@code zh_hint}（拒绝/缺口两族与崩溃族），给我们与开发者读的进 {@code detail}
     * （台账族与崩溃族的归因那一行）。
     */
    private record Entry(String code, String kind, String category, String clause, String zhHint, String detail) {
    }

    /** 生成整份 JSON 文本（UTF-8 文本，LF 换行，末尾带一个换行）。 */
    public static String json() {
        Set<String> gaps = new HashSet<>();
        for (CapabilityGapCodes.Code code : CapabilityGapCodes.Code.values()) {
            gaps.add(code.code());
        }
        Set<String> refusalCodes = new HashSet<>(dev.unimute.failure.Refusals.declaredCodes());
        // 缺口码的声明处是枚举本身：`all()` 已排除了「不算缺口」的那几个（它们仍是枚举成员、仍有拒绝文案）。
        for (CapabilityGapCodes.Code code : CapabilityGapCodes.Code.values()) {
            refusalCodes.add(code.code());
        }
        // CodeLabels 里同时坐着四族的名字（拒绝码、缺口码、崩溃码，以及与台账重叠的那几个）。
        // 这里不再「遇到非拒绝码就抛」：导出面是**四族的并集**，抛在这里等于把三族的文案挡在产物外。
        for (String code : CodeLabels.all()) {
            kindOf(code);
        }
        List<String> ledgerCodes = LedgerCodes.all();
        Set<String> labelled = new HashSet<>(CodeLabels.all());
        // 有一批码同时是「标签表里的缺口码」与「记录码」——那不是重复登记，是同一件事的两面：
        // 缺口说明我们没做到什么，台账记下这次具体放弃了哪一条。它们按标签族导出（带归属方与条款），
        // 名字列在 overlap 里，这样「ledger 一族少了谁」查得出来，而不是看着少几个号猜。
        List<String> ledgerAlsoLabelled = new ArrayList<>();
        for (String code : ledgerCodes) {
            if (labelled.contains(code)) {
                ledgerAlsoLabelled.add(code);
            }
        }

        // 导出的是**四族的并集**：一个码一条记录，不许因为「它同时属于两族」而漏掉，也不许一个码两条
        // （两条会让按 kind 筛出来的两个集合各多一件，而两边都看不出多的那条是从哪来的）。
        // 归属优先级写死在 {@link #kindOf(String)} 里，唯一确定，不依赖遍历顺序。
        Set<String> union = new TreeSet<>();
        union.addAll(refusalCodes);
        // 标签表里有、但不在上面四张表里的名字（引导链那一族里已登记文案的几条）：它们有玩家文案，
        // 也该出现在产物里；没有文案的引导链码不进并集——给它们现编一句就是伪造。
        union.addAll(CodeLabels.all());
        union.addAll(gaps);
        union.addAll(dev.unimute.failure.HostCodes.all());
        union.addAll(ledgerCodes);

        List<Entry> entries = new ArrayList<>();
        for (String code : union) {
            String kind = kindOf(code);
            switch (kind) {
                case "refusal", "gap" -> {
                    // 归属那一栏是 Optional：empty 表示按定义算不出（本地表不折第二份）。导出的是这份表的事实，
                    // 所以照实留空——折成某一个 Owner 等于在产物里伪造一个归属。
                    CodeLabels.Label label = CodeLabels.require(code);
                    entries.add(new Entry(code, kind,
                            label.owner().map(CodeLabels.Owner::name).orElse(null),
                            label.clause(), label.player(), null));
                }
                case "crash" -> {
                    // 崩溃码的玩家文案与归因在 HostCodes 自己那张表里（它本来就按「玩家看到什么 / 归因」登记）。
                    // 不走 CodeLabels：那张表的闸门是第三方口吻的玩家文案，崩溃归因是开发者措辞。
                    String player = dev.unimute.failure.HostCodes.describe(code).orElseThrow(
                            () -> new IllegalStateException("崩溃码没有玩家文案：" + code));
                    String attribution = dev.unimute.failure.HostCodes.attribution(code).orElseThrow(
                            () -> new IllegalStateException("崩溃码没有归因：" + code));
                    entries.add(new Entry(code, kind, null, null, player, attribution));
                }
                default -> {
                    String hint = LedgerCodes.describe(code).orElseThrow(() -> new IllegalStateException(
                            "台账码没有说明文案：" + code + "——台账里的每一条都要能对玩家说清楚放弃了什么"));
                    entries.add(new Entry(code, kind, null, null, null, hint));
                }
            }
        }
        entries.sort(Comparator.comparing(Entry::code));

        StringBuilder out = new StringBuilder();
        out.append("{\n");
        out.append("  \"reportVersion\": ").append(REPORT_VERSION).append(",\n");
        out.append("  \"tables\": [\"dev.unimute.failure.Refusals\", \"dev.unimute.failure.CapabilityGapCodes\","
                + " \"dev.unimute.failure.HostCodes\", \"dev.unimute.failure.LedgerCodes\","
                + " \"dev.unimute.failure.CodeLabels\"],\n");
        out.append("  \"note\": ").append(quote(NOTE)).append(",\n");
        out.append("  \"overlap\": {\"ledgerAlsoLabelled\": [");
        for (int index = 0; index < ledgerAlsoLabelled.size(); index++) {
            out.append(quote(ledgerAlsoLabelled.get(index)));
            out.append(index + 1 < ledgerAlsoLabelled.size() ? ", " : "");
        }
        out.append("]},\n");
        // 按定义**算不出归属**的码单独列出来：条目里的 category 为空时分不清「按定义为空」与「我们没算」，
        // 这是两个不同的结论，产物里必须能分开。名单的唯一来源是 CodeLabels#emptyOwnerCodes（它把
        // 「谁留了空」钉在标签自己身上），这里不再抄一份码名。
        List<String> deliberatelyOwnerless = new ArrayList<>(CodeLabels.emptyOwnerCodes());
        out.append("  \"deliberatelyOwnerless\": [");
        for (int index = 0; index < deliberatelyOwnerless.size(); index++) {
            out.append(quote(deliberatelyOwnerless.get(index)));
            out.append(index + 1 < deliberatelyOwnerless.size() ? ", " : "");
        }
        out.append("],\n");
        out.append("  \"entries\": [\n");
        for (int index = 0; index < entries.size(); index++) {
            Entry entry = entries.get(index);
            out.append("    {\"code\": ").append(quote(entry.code()));
            out.append(", \"kind\": ").append(quote(entry.kind()));
            // category 与 clause 各按自己的有无导出，不绑在一起：有一档码按定义算不出归属（category 为空）
            // 却仍然带着契约条款——绑在一起会把它的 clause 一起吞掉，产物就比表少一列。
            if (entry.category() != null) {
                out.append(", \"category\": ").append(quote(entry.category()));
            }
            if (entry.clause() != null) {
                out.append(", \"clause\": ").append(quote(entry.clause()));
            }
            // 记录码的说明走 detail，不走 zh_hint：zh_hint 是「玩家读到的那句话」的字段，
            // 它有第三方口吻的闸门（PlayerFacingCopyVoiceTest）；记录码的说明是给我们与开发者读的
            // （「目标成员命中多条，无法判定落点」这类），混进 zh_hint 等于把开发者措辞摊到玩家面前。
            // 崩溃码两个字段都有：玩家那句进 zh_hint，归因（「我方缺陷 / 模组或我方按首帧分」）进 detail。
            if (entry.zhHint() != null) {
                out.append(", \"zh_hint\": ").append(quote(entry.zhHint()));
            }
            if (entry.detail() != null) {
                out.append(", \"detail\": ").append(quote(entry.detail()));
            }
            out.append('}');
            out.append(index + 1 < entries.size() ? ",\n" : "\n");
        }
        out.append("  ]\n");
        out.append("}\n");
        return out.toString();
    }

    /** 引导链那一族的码名（枚举常量名即码名）：它们与 {@link Refusals} 同族，见 {@link #kindOf(String)}。 */
    static Set<String> bootCodes() {
        Set<String> codes = new TreeSet<>();
        for (dev.unimute.boot.BootCode code : dev.unimute.boot.BootCode.values()) {
            codes.add(code.name());
        }
        return codes;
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
