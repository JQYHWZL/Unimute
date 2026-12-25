package dev.unimute.preflight.version;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import org.objectweb.asm.Opcodes;

/**
 * 转换层四档：一条符号要求该走哪一档，凭什么，指向哪里。
 *
 * <h2>判定的输入只有三类</h2>
 *
 * <p>源版本符号表、目标版本符号表、原版更改账（可选）。**语料引用面一律不进判据**——这条由
 * {@link TierInputs} 在构造时执行，白名单外的输入带码拒绝，不静默放行。
 *
 * <h2>判据链（顺序不许换，判据只在这一处）</h2>
 *
 * <pre>
 *  0. 源表里没有这个符号 &amp; 源侧覆盖完整 ........ MOD_DEFECT（模组在它自己声明的版本里就写错了）
 *     源侧这一格核不到 ......................... UNPROVEN
 *  1. 目标表里 Present：
 *       declaredIn 就是请求的类 且 static 位没变 ... CARRY
 *       声明处搬到了父类/接口 .................... SEMI_INCREMENT（机械适配：改 owner 常量）
 *       static 位翻转 ........................... SEMI_INCREMENT（机械适配：补/去 receiver）
 *  2. 目标表里 Absent：
 *       同类里同 (kind, descriptor) 唯一改名候选 .. INCREMENT
 *       同类里同签名 ≥2 个候选 ................... UNMAPPABLE / NOT_UNIQUE
 *       同名但描述符变了 ......................... UNMAPPABLE / UNSIGNED（要一条签字行才许适配）
 *       原版更改账里有一条 ....................... VANILLA_CHANGE（带来源：哪版哪份映射、指纹）
 *       都没有 ................................... UNMAPPABLE / NO_VANILLA_ROW
 * </pre>
 *
 * <h2>为什么「同签名唯一」算增量、「同名换描述符」不算</h2>
 *
 * <p>前者形状逐字节不变（kind + descriptor），只需要把名字换掉，JVM 链接语义不变；
 * 后者是要么加参数、要么换类型，**新参数填什么必须有人签字**——自动补 {@code 0}/{@code null}
 * 会把一个语义问题变成一个运行期错值，那比判「不可映射」坏得多。
 */
public final class ConversionTierJudge {

    /** 一条符号要求：{@code kind} 取 {@link ArtifactScan#KIND_CLASS} / {@code METHOD} / {@code FIELD}。 */
    public record Demand(String kind, String owner, String name, String descriptor, String where) {
        public Demand {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(owner, "owner");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(descriptor, "descriptor");
            Objects.requireNonNull(where, "where");
        }

        public String symbol() {
            return ArtifactScan.KIND_CLASS.equals(kind) ? owner : owner + "#" + name + descriptor;
        }

        static Demand of(ArtifactScan.Ref ref) {
            return new Demand(ref.kind(), ref.owner(), ref.member(), ref.descriptor(), ref.where());
        }
    }

    private final TierInputs inputs;

    public ConversionTierJudge(TierInputs inputs) {
        this.inputs = Objects.requireNonNull(inputs, "inputs");
    }

    /** 一条要求的档位。 */
    public TierVerdict classify(Demand demand) {
        Objects.requireNonNull(demand, "demand");
        if (ArtifactScan.KIND_CLASS.equals(demand.kind())) {
            return classifyClass(demand);
        }
        return classifyMember(demand);
    }

    // ---------------------------------------------------------------- 类

    private TierVerdict classifyClass(Demand demand) {
        SymbolTable.ClassStatus inSource =
                inputs.source().classStatus(inputs.source().canonicalClass(demand.owner()));
        if (inSource instanceof SymbolTable.ClassStatus.Absent) {
            if (inputs.sourcePatches().isPresent()) {
                java.util.Optional<PatchLedger.Entry> patched =
                        inputs.sourcePatches().get().classEntry(demand.owner());
                if (patched.isPresent()) {
                    return classifyPatchClass(demand, patched.get());
                }
            } else if (inputs.patchLedgerRequested()) {
                return new TierVerdict(PatchTierCodes.PATCH_SOURCE_UNCOVERED, PatchTierCodes.PATCH_SOURCE_UNCOVERED,
                        "类 " + demand.owner() + " 在源版本 " + sourceName() + " 的类表里查不到，而本次没给源版本补丁台账："
                                + "补丁成员要查台账才知道在不在，不直接判模组缺陷", "", "");
            }
            return new TierVerdict(TierCodes.MOD_DEFECT, XVersionCodes.CALL_CLASS_ABSENT,
                    "类 " + demand.owner() + " 在源版本 " + sourceName() + " 的类表里也查不到："
                            + "模组在它自己声明的版本里就写了个不存在的类", "", "");
        }
        if (!(inSource instanceof SymbolTable.ClassStatus.Present)) {
            return new TierVerdict(TierCodes.UNPROVEN, TierCodes.SOURCE_UNCOVERED,
                    "类 " + demand.owner() + " 在源版本 " + sourceName() + " 这一格核不到（缺表或前缀未覆盖）", "", "");
        }
        String owner = inputs.target().canonicalClass(demand.owner());
        SymbolTable.ClassStatus inTarget = inputs.target().classStatus(owner);
        if (inTarget instanceof SymbolTable.ClassStatus.Present) {
            return new TierVerdict(TierCodes.CARRY, TierCodes.CARRY,
                    "类 " + owner + " 在目标版本 " + targetName() + " 里还是它", "", "");
        }
        if (!(inTarget instanceof SymbolTable.ClassStatus.Absent)) {
            return new TierVerdict(TierCodes.UNPROVEN, TierCodes.TARGET_UNCOVERED,
                    "类 " + owner + " 在目标版本 " + targetName() + " 这一格核不到", "", "");
        }
        TreeSet<String> sameSimpleName = new TreeSet<>();
        String simple = simpleName(demand.owner());
        for (String candidate : inputs.target().classNames()) {
            if (simpleName(candidate).equals(simple) && !candidate.equals(owner)) {
                sameSimpleName.add(candidate);
            }
        }
        if (sameSimpleName.size() == 1) {
            String to = sameSimpleName.first();
            return new TierVerdict(TierCodes.INCREMENT, TierCodes.INCREMENT,
                    "类 " + owner + " 在目标版本里查不到，但同类简单名下唯一候选是 " + to
                            + "（目标侧唯一 ⇒ 挪包/改名）", to, "");
        }
        if (sameSimpleName.size() > 1) {
            return new TierVerdict(TierCodes.UNMAPPABLE, TierCodes.NOT_UNIQUE,
                    "类 " + owner + " 在目标版本里有 " + sameSimpleName.size() + " 个同名候选：" + String.join(" | ", sameSimpleName)
                            + "——挑一个就是把错误钉进读数", "", "");
        }
        Optional<TierVerdict> fromLedger = ledgerVerdict(demand);
        if (fromLedger.isPresent()) {
            return fromLedger.get();
        }
        return new TierVerdict(TierCodes.UNMAPPABLE, TierCodes.NO_VANILLA_ROW,
                "类 " + owner + " 在目标版本 " + targetName() + " 里查不到，原版更改账里也没有这一条", "", "");
    }

    // ---------------------------------------------------------------- 成员

    private TierVerdict classifyMember(Demand demand) {
        String sourceOwner = inputs.source().canonicalClass(demand.owner());
        SymbolTable.MemberStatus inSource =
                inputs.source().memberStatus(demand.kind(), sourceOwner, demand.name(), demand.descriptor());
        if (inSource instanceof SymbolTable.MemberStatus.Absent) {
            if (inputs.sourcePatches().isPresent()) {
                java.util.Optional<PatchLedger.Entry> patched = inputs.sourcePatches().get()
                        .member(demand.kind(), sourceOwner, demand.name(), demand.descriptor());
                if (patched.isPresent()) {
                    return classifyPatchMember(demand, patched.get());
                }
            } else if (inputs.patchLedgerRequested()) {
                return new TierVerdict(PatchTierCodes.PATCH_SOURCE_UNCOVERED, PatchTierCodes.PATCH_SOURCE_UNCOVERED,
                        nameOf(demand, sourceOwner) + " 在源版本 " + sourceName() + " 的原版表里查不到，"
                                + "而本次没给源版本补丁台账：补丁成员要查台账才知道在不在，不直接判模组缺陷", "", "");
            }
            return new TierVerdict(TierCodes.MOD_DEFECT, XVersionCodes.CALL_MEMBER_ABSENT,
                    nameOf(demand, sourceOwner) + " 在源版本 " + sourceName() + " 里沿 super/interfaces 也查不到："
                            + "模组在它自己声明的版本里就写错了", "", "");
        }
        if (!(inSource instanceof SymbolTable.MemberStatus.Present presentInSource)) {
            return new TierVerdict(TierCodes.UNPROVEN, TierCodes.SOURCE_UNCOVERED,
                    nameOf(demand, sourceOwner) + " 在源版本 " + sourceName() + " 这一格核不到", "", "");
        }
        String targetOwner = inputs.target().canonicalClass(demand.owner());
        SymbolTable.MemberStatus inTarget =
                inputs.target().memberStatus(demand.kind(), targetOwner, demand.name(), demand.descriptor());
        if (inTarget instanceof SymbolTable.MemberStatus.Present presentInTarget) {
            return classifyPresent(demand, presentInSource, presentInTarget, targetOwner);
        }
        if (!(inTarget instanceof SymbolTable.MemberStatus.Absent)) {
            return new TierVerdict(TierCodes.UNPROVEN, TierCodes.TARGET_UNCOVERED,
                    nameOf(demand, targetOwner) + " 在目标版本 " + targetName() + " 这一格核不到", "", "");
        }
        return classifyGoneMember(demand, targetOwner);
    }

    private TierVerdict classifyPresent(Demand demand, SymbolTable.MemberStatus.Present inSource,
            SymbolTable.MemberStatus.Present inTarget, String targetOwner) {
        String declaredIn = inTarget.declaredIn();
        if (!declaredIn.equals(targetOwner)) {
            return new TierVerdict(TierCodes.SEMI_INCREMENT_MECHANICAL, TierCodes.SEMI_INCREMENT_MECHANICAL,
                    nameOf(demand, targetOwner) + " 的声明处从 " + targetOwner + " 变成 " + declaredIn
                            + "（沿 super/interfaces 解析到）：名字与描述符不变，只需把 owner 常量换过去",
                    declaredIn + "#" + demand.name() + demand.descriptor(), "");
        }
        if (((inSource.access() ^ inTarget.access()) & Opcodes.ACC_STATIC) != 0) {
            return new TierVerdict(TierCodes.SEMI_INCREMENT_MECHANICAL, TierCodes.SEMI_INCREMENT_MECHANICAL,
                    nameOf(demand, targetOwner) + " 的 static 位变了（源 access=" + inSource.access()
                            + " 目标 access=" + inTarget.access() + "）：调用形态要补/去 receiver",
                    targetOwner + "#" + demand.name() + demand.descriptor(), "");
        }
        return new TierVerdict(TierCodes.CARRY, TierCodes.CARRY,
                nameOf(demand, targetOwner) + " 在目标版本 " + targetName() + " 里还是它（声明处与 static 位都没变）",
                "", "");
    }

    private TierVerdict classifyGoneMember(Demand demand, String targetOwner) {
        TreeSet<String> sameSignature = new TreeSet<>();
        TreeSet<String> sameNameOtherDescriptor = new TreeSet<>();
        for (SymbolTable.MemberFacts member : inputs.target().memberFactsOf(targetOwner)) {
            if (!member.kind().equals(demand.kind())) {
                continue;
            }
            if (member.descriptor().equals(demand.descriptor())) {
                if (!member.name().equals(demand.name())) {
                    sameSignature.add(member.name());
                }
            } else if (member.name().equals(demand.name())) {
                sameNameOtherDescriptor.add(member.descriptor());
            }
        }
        java.util.Optional<TierVerdict> fromLedger = ledgerVerdict(demand);
        if (fromLedger.isPresent()) {
            return fromLedger.get();
        }
        if (sameSignature.size() == 1) {
            String to = sameSignature.first();
            return new TierVerdict(TierCodes.INCREMENT, TierCodes.INCREMENT,
                    nameOf(demand, targetOwner) + " 在目标版本里查不到，但同类里同 (kind, descriptor) 的唯一改名候选是 "
                            + to + demand.descriptor() + "：形状逐字节不变，按改名处理",
                    targetOwner + "#" + to + demand.descriptor(), "");
        }
        if (sameSignature.size() > 1) {
            return new TierVerdict(TierCodes.UNMAPPABLE, TierCodes.NOT_UNIQUE,
                    nameOf(demand, targetOwner) + " 在目标版本里有 " + sameSignature.size()
                            + " 个同签名候选：" + String.join(" | ", sameSignature) + "——不挑",
                    "", "");
        }
        // 账本先于「同名换描述符」这一档：账本的行是**权威证据**，而「名字还在、描述符变了」只是形态观察。
        // 把启发式放在权威证据前面，会让有账可查的改动永远落不到 T3（真数据上第一行就被挡住了）。
        if (!sameNameOtherDescriptor.isEmpty()) {
            return new TierVerdict(TierCodes.UNMAPPABLE, TierCodes.UNSIGNED,
                    nameOf(demand, targetOwner) + " 名字还在但描述符变了（目标侧：" + String.join(" | ", sameNameOtherDescriptor)
                            + "）：新参数填什么必须有人签字，不许自动补默认值",
                    "", "");
        }
        return new TierVerdict(TierCodes.UNMAPPABLE, TierCodes.NO_VANILLA_ROW,
                demand.symbol() + " 在目标版本 " + targetName() + " 里查不到，原版更改账里也没有这一条", "", "");
    }

    // ---------------------------------------------------------------- 补丁成员（第二类垫片）

    private TierVerdict classifyPatchClass(Demand demand, PatchLedger.Entry sourceEntry) {
        String owner = inputs.target().canonicalClass(demand.owner());
        SymbolTable.ClassStatus inTarget = inputs.target().classStatus(owner);
        if (inTarget instanceof SymbolTable.ClassStatus.Present) {
            return new TierVerdict(PatchTierCodes.PATCH_NOW_VANILLA, PatchTierCodes.PATCH_NOW_VANILLA,
                    "补丁类 " + owner + " 已被原版吸收：" + targetName() + " 原版表里就有它"
                            + canonical(sourceEntry, null), owner, "");
        }
        if (!(inTarget instanceof SymbolTable.ClassStatus.Absent)) {
            return new TierVerdict(PatchTierCodes.PATCH_TARGET_UNCOVERED, PatchTierCodes.PATCH_TARGET_UNCOVERED,
                    "补丁类 " + owner + " 在目标版本这一格核不到", "", "");
        }
        if (inputs.targetPatches().isEmpty()) {
            return new TierVerdict(PatchTierCodes.PATCH_TARGET_UNCOVERED, PatchTierCodes.PATCH_TARGET_UNCOVERED,
                    "补丁类 " + owner + " 在目标原版表里查不到，而本次没给目标版本补丁台账", "", "");
        }
        PatchLedger targetLedger = inputs.targetPatches().get();
        java.util.Optional<PatchLedger.Entry> exact = targetLedger.classEntry(owner);
        if (exact.isPresent()) {
            return new TierVerdict(PatchTierCodes.PATCH_CARRY, PatchTierCodes.PATCH_CARRY,
                    "补丁类 " + owner + " 在目标版本补丁台账里还是它：" + targetLedger.describe()
                            + canonical(sourceEntry, exact.get()), owner, "");
        }
        java.util.Optional<TierVerdict> fromLedger = ledgerVerdict(demand);
        if (fromLedger.isPresent()) {
            TierVerdict verdict = fromLedger.get();
            return new TierVerdict(PatchTierCodes.PATCH_VANILLA_CHANGE, PatchTierCodes.PATCH_VANILLA_CHANGE,
                    verdict.evidence() + canonical(sourceEntry, null), verdict.target(), verdict.mappingSource());
        }
        return new TierVerdict(PatchTierCodes.PATCH_UNMAPPABLE, TierCodes.NO_VANILLA_ROW,
                "补丁类 " + owner + " 在目标版本的原版表、补丁台账与原版更改账里都没有对应"
                        + canonical(sourceEntry, null), "", "");
    }

    private TierVerdict classifyPatchMember(Demand demand, PatchLedger.Entry sourceEntry) {
        String targetOwner = inputs.target().canonicalClass(demand.owner());
        SymbolTable.MemberStatus inTarget =
                inputs.target().memberStatus(demand.kind(), targetOwner, demand.name(), demand.descriptor());
        if (inTarget instanceof SymbolTable.MemberStatus.Present) {
            return new TierVerdict(PatchTierCodes.PATCH_NOW_VANILLA, PatchTierCodes.PATCH_NOW_VANILLA,
                    "补丁成员 " + nameOf(demand, targetOwner) + " 已被原版吸收：" + targetName() + " 原版表里就有它"
                            + canonical(sourceEntry, null),
                    targetOwner + "#" + demand.name() + demand.descriptor(), "");
        }
        if (!(inTarget instanceof SymbolTable.MemberStatus.Absent)) {
            return new TierVerdict(PatchTierCodes.PATCH_TARGET_UNCOVERED, PatchTierCodes.PATCH_TARGET_UNCOVERED,
                    "补丁成员 " + nameOf(demand, targetOwner) + " 在目标版本这一格核不到", "", "");
        }
        if (inputs.targetPatches().isEmpty()) {
            return new TierVerdict(PatchTierCodes.PATCH_TARGET_UNCOVERED, PatchTierCodes.PATCH_TARGET_UNCOVERED,
                    nameOf(demand, targetOwner) + " 在目标原版表里查不到，而本次没给目标版本补丁台账："
                            + "补丁成员要查台账才知道在不在，不判无解", "", "");
        }
        PatchLedger targetLedger = inputs.targetPatches().get();
        java.util.Optional<PatchLedger.Entry> exact =
                targetLedger.member(demand.kind(), targetOwner, demand.name(), demand.descriptor());
        if (exact.isPresent()) {
            return new TierVerdict(PatchTierCodes.PATCH_CARRY, PatchTierCodes.PATCH_CARRY,
                    "补丁成员 " + nameOf(demand, targetOwner) + " 在目标版本补丁台账里同名同形："
                            + targetLedger.describe() + canonical(sourceEntry, exact.get()),
                    targetOwner + "#" + demand.name() + demand.descriptor(), "");
        }
        TreeSet<String> sameSignature = new TreeSet<>();
        TreeSet<String> sameNameOtherDescriptor = new TreeSet<>();
        for (PatchLedger.Entry entry : targetLedger.membersOf(demand.kind(), targetOwner)) {
            if (entry.descriptor().isEmpty()) {
                continue;
            }
            if (entry.descriptor().equals(demand.descriptor())) {
                if (!entry.name().equals(demand.name())) {
                    sameSignature.add(entry.name());
                }
            } else if (entry.name().equals(demand.name())) {
                sameNameOtherDescriptor.add(entry.descriptor());
            }
        }
        for (SymbolTable.MemberFacts member : inputs.target().memberFactsOf(targetOwner)) {
            if (!member.kind().equals(demand.kind())) {
                continue;
            }
            if (member.descriptor().equals(demand.descriptor())) {
                if (!member.name().equals(demand.name())) {
                    sameSignature.add(member.name());
                }
            } else if (member.name().equals(demand.name())) {
                sameNameOtherDescriptor.add(member.descriptor());
            }
        }
        if (sameSignature.size() == 1) {
            String to = sameSignature.first();
            return new TierVerdict(PatchTierCodes.PATCH_INCREMENT, PatchTierCodes.PATCH_INCREMENT,
                    nameOf(demand, targetOwner) + " 在目标补丁台账/原版表里有同 (kind, descriptor) 的唯一改名候选 "
                            + to + demand.descriptor() + canonical(sourceEntry, null),
                    targetOwner + "#" + to + demand.descriptor(), "");
        }
        if (sameSignature.size() > 1) {
            return new TierVerdict(PatchTierCodes.PATCH_UNMAPPABLE, TierCodes.NOT_UNIQUE,
                    "补丁成员 " + nameOf(demand, targetOwner) + " 在目标版本里有 " + sameSignature.size()
                            + " 个同签名候选：" + String.join(" | ", sameSignature) + "——不挑", "", "");
        }
        java.util.Optional<TierVerdict> fromLedger = ledgerVerdict(demand);
        if (fromLedger.isPresent()) {
            TierVerdict verdict = fromLedger.get();
            return new TierVerdict(PatchTierCodes.PATCH_VANILLA_CHANGE, PatchTierCodes.PATCH_VANILLA_CHANGE,
                    verdict.evidence() + canonical(sourceEntry, null), verdict.target(), verdict.mappingSource());
        }
        if (!sameNameOtherDescriptor.isEmpty()) {
            return new TierVerdict(PatchTierCodes.PATCH_UNMAPPABLE, TierCodes.UNSIGNED,
                    "补丁成员 " + nameOf(demand, targetOwner) + " 名字还在但描述符变了（目标侧："
                            + String.join(" | ", sameNameOtherDescriptor)
                            + "）：新参数填什么必须有人签字，不许自动补默认值", "", "");
        }
        return new TierVerdict(PatchTierCodes.PATCH_UNMAPPABLE, TierCodes.NO_VANILLA_ROW,
                "补丁成员 " + demand.symbol() + " 在目标版本 " + targetName()
                        + " 的原版表与补丁台账里都没有对应，原版更改账里也没有这一条"
                        + canonical(sourceEntry, null), "", "");
    }

    private static String canonical(PatchLedger.Entry source, PatchLedger.Entry target) {
        StringBuilder text = new StringBuilder();
        if (source != null && !source.canonicalPatchId().isEmpty()) {
            text.append(" canonical_patch_id=").append(source.canonicalPatchId());
        }
        if (target != null && !target.canonicalPatchId().isEmpty()
                && (source == null || !source.canonicalPatchId().equals(target.canonicalPatchId()))) {
            text.append(" target_canonical_patch_id=").append(target.canonicalPatchId());
        }
        return text.toString();
    }

    // ---------------------------------------------------------------- 原版更改账

    /** T3 的唯一入口：账本里有一行，且那一行的目标**重新在目标表里核过存在**。 */
    private Optional<TierVerdict> ledgerVerdict(Demand demand) {
        VanillaChangeLedger ledger = inputs.ledger();
        return ledger.lookup(demand.kind(), demand.owner(), demand.name(), demand.descriptor())
                .flatMap(row -> ledgerVerdictFor(demand, row));
    }

    private Optional<TierVerdict> ledgerVerdictFor(Demand demand, VanillaChangeLedger.Row row) {
        String toOwner = inputs.target().canonicalClass(row.toOwner());
        SymbolTable.MemberStatus landed = ArtifactScan.KIND_CLASS.equals(row.toKind())
                ? classOutcome(toOwner)
                : inputs.target().memberStatus(row.toKind(), toOwner, row.toName(), row.toDescriptor());
        if (!(landed instanceof SymbolTable.MemberStatus.Present)) {
            throw new TierInputs.Rejected(TierCodes.LEDGER_STALE,
                    "原版更改账这条指向的目标在目标版本里不存在：" + row.describe()
                            + "（账本与表对不上：是加载器自己的账坏了，不是模组的问题）");
        }
        String target = ArtifactScan.KIND_CLASS.equals(row.toKind())
                ? toOwner
                : toOwner + "#" + row.toName() + row.toDescriptor();
        return Optional.of(new TierVerdict(TierCodes.VANILLA_CHANGE, TierCodes.VANILLA_CHANGE,
                demand.symbol() + " 在目标版本里查不到，由原版改动账对上：" + row.describe(),
                target, row.mappingSource()));
    }

    /**
     * 类目标的存在性，折成与成员同一个类型：账本既要能指类，也要能指成员，两处判据必须同一句。
     *
     * <p>{@code Present} 用一个空描述的成员占位——这里只回答「在不在」，不回答「哪个成员」。
     */
    private SymbolTable.MemberStatus classOutcome(String owner) {
        SymbolTable.ClassStatus status = inputs.target().classStatus(owner);
        if (status instanceof SymbolTable.ClassStatus.Present) {
            return new SymbolTable.MemberStatus.Present(owner, 0);
        }
        if (status instanceof SymbolTable.ClassStatus.Absent) {
            return new SymbolTable.MemberStatus.Absent(owner);
        }
        return new SymbolTable.MemberStatus.Unchecked(owner, "类这一格核不到");
    }

    // ---------------------------------------------------------------- 小工具

    private String nameOf(Demand demand, String owner) {
        return demand.kind() + " " + owner + "#" + demand.name() + demand.descriptor();
    }

    private String sourceName() {
        SymbolTable.Identity identity = inputs.source().identity();
        return identity.version() + "/" + identity.namespace() + "@" + identity.sha256().substring(0, 8);
    }

    private String targetName() {
        SymbolTable.Identity identity = inputs.target().identity();
        return identity.version() + "/" + identity.namespace() + "@" + identity.sha256().substring(0, 8);
    }

    private static String simpleName(String internalName) {
        int slash = internalName.lastIndexOf('/');
        return slash < 0 ? internalName : internalName.substring(slash + 1);
    }
}
