package dev.unimute.preflight.version;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 判据的输入白名单——{@code docs} 里那条规矩的执行器，不是注释。
 *
 * <h2>为什么要有执行器</h2>
 *
 * <p>规矩是「T1–T4 的判定输入只许是上游表 + 原版更改账；语料只用来挑用例」。写在纸上的规矩会被绕过，
 * 而绕过它的写法从来不长成「我在用语料」，它长成「这件模组在我们手上就是这么写的」「真实制品里没人这么用」——
 * 读起来像证据，实际上是**我们手上有什么**，不是**上游有什么**。
 *
 * <p>所以这里把「输入是哪一类」变成类型：只有 {@link Source#SYMBOL_TABLE}、{@link Source#VANILLA_CHANGE_LEDGER}、
 * {@link Source#SIGNED_ROW} 三类能进判据，其余五类**一律带码拒绝**（{@link TierCodes#INPUT_NOT_WHITELISTED}），
 * 不静默放行、不降级成「照判但不计」。
 *
 * <h2>每条输入都要带指纹</h2>
 *
 * <p>{@link Input#sha256()} 是<b>未压缩内容</b>的指纹，与 {@code VersionTables} 的口径一致。
 * 没有指纹的输入不许当证据：换一棵树、换一套表，数字就不能比——这条在本仓已经写成读数抬头的一部分。
 */
public final class TierInputs {

    /** 输入的种类。{@code permitted} 是白名单本体：改这里就是改判据的边界，必须是显式决定。 */
    public enum Source {
        /** 上游符号表（原版 / forge / neoforge / fabric）。 */
        SYMBOL_TABLE(true),
        /** 原版更改账的行（带证据文件与指纹）。 */
        VANILLA_CHANGE_LEDGER(true),
        /** 人工签字过的映射行：它是**决定**不是证据，且它指的目标必须重新在上游表里核过。 */
        SIGNED_ROW(true),
        /** 补丁台账：某版本里原版表没有、由 Forge/NeoForge 补丁补上去的成员（第二类垫片）。 */
        PATCH_LEDGER(true),
        /** 语料里「有没有模组这样引用」——不许当证据。 */
        CORPUS_REFERENCES(false),
        /** 语料通过率——不许当证据。 */
        CORPUS_PASS_RATE(false),
        /** 从语料反推的阈值——阈值可以是决定，但不许拿语料拟合当理由。 */
        CORPUS_DERIVED_THRESHOLD(false),
        /** 我们自己的源码里写了哪些常量（缺口清单，不是上游事实）。 */
        OUR_SOURCE_CONSTANTS(false),
        /** 日志里的一行。 */
        LOG_LINE(false);

        private final boolean permitted;

        Source(boolean permitted) {
            this.permitted = permitted;
        }

        public boolean permitted() {
            return permitted;
        }
    }

    /**
     * 一条输入。
     *
     * @param what   它是谁（{@code source symbol table} / {@code vanilla change ledger} …）
     * @param source 种类，必须在白名单内
     * @param file   它从哪来（版本键、表文件、账本路径）
     * @param sha256 未压缩内容的指纹，64 位小写十六进制
     */
    public record Input(String what, Source source, String file, String sha256) {
        public Input {
            Objects.requireNonNull(what, "what");
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(file, "file");
            Objects.requireNonNull(sha256, "sha256");
            if (what.isBlank()) {
                throw new IllegalArgumentException("输入的 what 不得为空白");
            }
            if (file.isBlank()) {
                throw new IllegalArgumentException("输入的 file 不得为空白");
            }
            if (!sha256.matches("[0-9a-f]{64}")) {
                throw new IllegalArgumentException("输入指纹必须是 64 位小写十六进制 sha256，实际是「" + sha256 + "」");
            }
        }

        public String describe() {
            return what + " [" + source + "] " + file + "@" + sha256.substring(0, 8);
        }
    }

    /**
     * 输入不合格：带码，不静默。
     *
     * <p>它是 {@link RuntimeException} 而不是受检异常，理由是调用点已经在一个「读表/读账本」的失败汇里：
     * 那里的每一种失败都要变成一行带码的判决，多一个受检异常只会让调用方再包一层 try。
     */
    public static final class Rejected extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private final String code;
        private final String detail;

        Rejected(String code, String detail) {
            super(code + ": " + detail);
            this.code = code;
            this.detail = detail;
        }

        public String code() {
            return code;
        }

        public String detail() {
            return detail;
        }
    }

    private final List<Input> inputs;
    private final SymbolTable source;
    private final SymbolTable target;
    private final VanillaChangeLedger ledger;
    private final PatchLedger sourcePatches;
    private final PatchLedger targetPatches;

    private TierInputs(List<Input> inputs, SymbolTable source, SymbolTable target, VanillaChangeLedger ledger,
            PatchLedger sourcePatches, PatchLedger targetPatches) {
        this.inputs = List.copyOf(inputs);
        this.source = source;
        this.target = target;
        this.ledger = ledger;
        this.sourcePatches = sourcePatches;
        this.targetPatches = targetPatches;
    }

    /**
     * 生产路径的入口：两张表（+ 可选账本）。
     *
     * <p>指纹取自表自己的自述（{@code SymbolTable.Identity#sha256}），不另算——表在装载时已经按字节核过一次。
     */
    public static TierInputs of(SymbolTable source, SymbolTable target, VanillaChangeLedger ledger) {
        return of(source, target, ledger, null, null);
    }

    /**
     * 带补丁台账的入口（第二类垫片）：两侧台账都可缺——缺哪侧就由判据回答 PATCH_*_UNCOVERED，
     * 不因为缺台账就把补丁成员判成模组缺陷。
     */
    public static TierInputs of(SymbolTable source, SymbolTable target, VanillaChangeLedger ledger,
            PatchLedger sourcePatches, PatchLedger targetPatches) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(target, "target");
        VanillaChangeLedger effective = ledger == null ? VanillaChangeLedger.empty() : ledger;
        List<Input> declared = new ArrayList<>();
        declared.add(table("source symbol table", source));
        declared.add(table("target symbol table", target));
        declared.add(effective.input());
        if (sourcePatches != null) {
            declared.add(patchLedger("source patch ledger", sourcePatches));
        }
        if (targetPatches != null) {
            declared.add(patchLedger("target patch ledger", targetPatches));
        }
        return from(declared, source, target, effective, sourcePatches, targetPatches);
    }

    /**
     * 白名单的执行器本体：任何一条输入的白名单外种类都在这里被拒。
     *
     * <p>它同时是**唯一**能往判据里塞额外输入的入口，所以「这条判据到底读了什么」永远有一份可打印的清单：
     * {@link #describe()}。
     */
    public static TierInputs from(List<Input> declared, SymbolTable source, SymbolTable target,
            VanillaChangeLedger ledger) {
        return from(declared, source, target, ledger, null, null);
    }

    public static TierInputs from(List<Input> declared, SymbolTable source, SymbolTable target,
            VanillaChangeLedger ledger, PatchLedger sourcePatches, PatchLedger targetPatches) {
        Objects.requireNonNull(declared, "declared");
        for (Input input : declared) {
            if (!input.source().permitted()) {
                throw new Rejected(TierCodes.INPUT_NOT_WHITELISTED,
                        "四档判据收到白名单外的输入：" + input.describe()
                                + "——语料引用面 / 通过率 / 从语料反推的阈值 / 加载器自己的常量都不许当证据；"
                                + "本次声明的输入共 " + declared.size() + " 条：" + inventory(declared));
            }
        }
        if (source == null || target == null) {
            throw new Rejected(TierCodes.INPUT_INCOMPLETE,
                    "四档判据要两侧都有表：源表=" + (source == null ? "缺" : "有")
                            + " 目标表=" + (target == null ? "缺" : "有") + "——缺一侧就谈不上跨版本，不许猜；"
                            + "本次声明的输入共 " + declared.size() + " 条：" + inventory(declared));
        }
        VanillaChangeLedger effective = ledger == null ? VanillaChangeLedger.empty() : ledger;
        List<Input> all = new ArrayList<>(declared);
        String sourceKey = source.identity().version() + "/" + source.identity().namespace();
        String targetKey = target.identity().version() + "/" + target.identity().namespace();
        if (sourceKey.equals(targetKey)) {
            throw new Rejected(TierCodes.INPUT_INCOMPLETE,
                    "源表与目标表是同一张（" + sourceKey + "）：同版本之间没有跨版本可言，四档不该产出任何结论");
        }
        return new TierInputs(all, source, target, effective, sourcePatches, targetPatches);
    }

    /** 输入清单，一行一条：报表带着它走，读的人能复核「这次判据到底看了什么」。 */
    public List<String> describe() {
        List<String> lines = new ArrayList<>();
        for (Input input : inputs) {
            lines.add("tier-input " + input.describe());
        }
        return List.copyOf(lines);
    }

    public SymbolTable source() {
        return source;
    }

    public SymbolTable target() {
        return target;
    }

    /**
     * 原版更改账；没有账本时是 {@link VanillaChangeLedger#empty()}（0 行），不是 {@code null}。
     *
     * <p>T3 因此在「没账本」时必然落不可映射（no vanilla row）——那是诚实的缺席，不是一个 null。
     */
    public VanillaChangeLedger ledger() {
        return ledger;
    }

    /** 源版本补丁台账；没给就是空（{@link Optional#empty()}），不是「没有补丁成员」。 */
    public java.util.Optional<PatchLedger> sourcePatches() {
        return java.util.Optional.ofNullable(sourcePatches);
    }

    /** 目标版本补丁台账；没给就是空。 */
    public java.util.Optional<PatchLedger> targetPatches() {
        return java.util.Optional.ofNullable(targetPatches);
    }

    /**
     * 本次调用**有没有要求做补丁判定**（任一侧给了台账）。
     *
     * <p>没有给会保留旧判据的逐字节行为（冻结用例里没有补丁台账，来自 {@code of} 的三参旧签名）；
     * 给了却缺源侧，就答 PATCH_SOURCE_UNCOVERED 而不是 MOD_DEFECT。
     */
    public boolean patchLedgerRequested() {
        return sourcePatches != null || targetPatches != null;
    }

    /**
     * 被拒时把**每一条声明过的输入**都印出来（带「允许 / 拒绝」）。
     *
     * <p>只印那一条越界的输入，对账时看不出「这次到底还带了什么」——而白名单这条规矩要防的正是
     * 「混进来一条谁都没注意的语料统计」。整份清单是可复核的最小凭据。
     */
    private static String inventory(List<Input> declared) {
        StringBuilder text = new StringBuilder();
        for (Input input : declared) {
            if (text.length() > 0) {
                text.append("；");
            }
            text.append(input.source().permitted() ? "允许 " : "拒绝 ").append(input.describe());
        }
        return text.length() == 0 ? "（一条都没有）" : text.toString();
    }

    private static Input table(String what, SymbolTable table) {
        SymbolTable.Identity identity = table.identity();
        return new Input(what, Source.SYMBOL_TABLE,
                identity.version() + "/" + identity.namespace(), identity.sha256());
    }

    private static Input patchLedger(String what, PatchLedger ledger) {
        return new Input(what, Source.PATCH_LEDGER, ledger.describe(), ledger.sha256());
    }
}
