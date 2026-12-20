package dev.unimute.depend;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * 缺依赖的「照装清单」：把 {@code DEPENDENCY_MISSING} 那些判决行翻成一条一条**能照着装**的条目。
 *
 * <p>为什么需要一个专门的类型：判决行说得出「needy 要 nowhere，范围 {@code >=1.0}」，说不出玩家真正需要的那四样——
 * 版本建议、从哪拿（站点 + 项目 id + 版本 id）、该比对的哈希、放进哪个目录。少了这四样，
 * 那句「缺依赖」只能靠玩家自己猜仓库，而猜错的那一半会回来报「你们的加载器坏了」。
 *
 * <p>三条设计约束，与 {@code docs/dependency-supply.md} 一一对应：
 *
 * <ol>
 *   <li><b>纯本地</b>：本类只读判决记录、本次转换结果与一份静态清单，<b>不发起任何网络访问</b>。
 *       缺依赖报告必须在断网机器上算得出来，否则「先说清缺什么」会被「能不能连上」绑架。</li>
 *   <li><b>不编字段</b>：来源清单没有收录时，「来源」一栏写「未收录」并写出这一栏本应是什么，
 *       不推导 URL、不猜项目号、不猜版本号。猜出来的项目 id 指向别的模组时，玩家点进去看到的是别人的页面，
 *       而我们收不到任何反馈。</li>
 *   <li><b>不改变判定</b>：本类只消费 {@link Attribution.EnvironmentFact} 这一种已经归因好的事实，
 *       判决与归因仍由 {@link DependencyGraph} / {@code FailureClassifier} 唯一产出。报表精确化不许顺手改判据。</li>
 * </ol>
 *
 * <p>同一件缺失由多个制品声明时合并成一条：分开列会给出两条互相矛盾的安装指令（各按自己声明的范围给建议版本），
 * 而玩家只能装一份。
 */
public final class MissingDependencyPlan {

    /** 目标目录的相对形态：由调用方从 {@code --gameDir} 取，取不到就是这个相对写法，不替玩家猜绝对路径。 */
    public static final String DEFAULT_MODS_DIRECTORY = "mods/";

    /** 取不到制品名时的可读形态：写清楚「没取到」，不是留空，也不是编一个文件名。 */
    public static final String UNRESOLVED_ARTIFACT = "（未取到制品名）";

    private MissingDependencyPlan() {}

    /**
     * 谁在依赖它：一条依赖声明（不是一件制品——同一件制品可以就同一个 id 声明两次，范围不同）。
     *
     * @param artifact 制品文件名（玩家在 mods 目录里看到的那个名字）
     * @param modId    声明方 modId
     * @param version  声明方版本
     * @param kind     依赖性质（缺失这一档只可能是 {@code REQUIRED}）
     * @param range    声明的版本范围原文；未声明为空串的 {@link Optional}
     * @param pointer  声明在制品里的位置，例如 {@code fabric.mod.json#/depends/cloth-config}
     */
    public record Requirer(
            String artifact, String modId, String version, String kind, Optional<String> range, String pointer) {

        public Requirer {
            requireText(artifact, "requirer.artifact");
            requireText(modId, "requirer.modId");
            requireText(kind, "requirer.kind");
            requireText(pointer, "requirer.pointer");
            Objects.requireNonNull(range, "requirer.range");
        }

        /** 「谁在依赖它」那一段：制品名 + id + 版本，加上声明位置与范围。 */
        public String describe() {
            String declaredBy = version == null || version.isBlank()
                    ? modId
                    : modId + " " + version;
            return artifact + "（" + declaredBy + "）声明 " + kind + "，范围" + rangePhrase() + "，位置 " + pointer;
        }

        /** 范围那一小块：没写范围时必须说「未声明」，不许印 {@code null} 也更不许印空串。 */
        public String rangePhrase() {
            return range.map(text -> " \"" + text + "\"").orElse(" 未声明（不限定版本）");
        }

        private static void requireText(String value, String field) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("照装条目缺字段: " + field);
            }
        }
    }

    /**
     * 一条缺失的完整照装信息。
     *
     * @param missingModId     缺的是哪个 id
     * @param requiredBy       谁在依赖它（按制品名 + 位置排序）
     * @param suggestedVersion 建议装的版本：清单命中就写具体版本，否则写「满足 X 的任一版本」——不编具体号
     * @param versionBasis     上面那个建议是怎么来的（一句可复核的说明）
     * @param supply           来源清单里的那一条（站点 + 项目 id + 版本 id + sha256 + 字节数）
     * @param supplyNote       没有来源条目时说明缺的是哪一栏；有条目时说明为什么是这一条
     * @param targetDirectory  装进哪个目录
     */
    public record Need(
            String missingModId,
            List<Requirer> requiredBy,
            String suggestedVersion,
            String versionBasis,
            Optional<DependencySupplyIndex.Entry> supply,
            String supplyNote,
            String targetDirectory) {

        public Need {
            requireText(missingModId, "need.missingModId");
            requiredBy = List.copyOf(Objects.requireNonNull(requiredBy, "need.requiredBy"));
            if (requiredBy.isEmpty()) {
                throw new IllegalArgumentException("一条缺失必须说清谁在依赖它: " + missingModId);
            }
            requireText(suggestedVersion, "need.suggestedVersion");
            requireText(versionBasis, "need.versionBasis");
            Objects.requireNonNull(supply, "need.supply");
            requireText(supplyNote, "need.supplyNote");
            requireText(targetDirectory, "need.targetDirectory");
        }

        /** 「照装」那一行：一句话说清拿什么、从哪拿、比什么、放哪。 */
        public String installLine() {
            String where = supply
                    .map(entry -> "（" + entry.describe() + " 文件 " + entry.fileName() + " " + entry.sizeBytes()
                            + " 字节），核 sha256=" + entry.sha256())
                    .orElse("（来源清单未收录，需手工取，取到后在页面核对哈希）");
            return "照装: 取 " + missingModId + " " + suggestedVersion + where + "，放进 " + targetDirectory
                    + "；" + missingModId + " 与本件模组必须同时出现在同一个加载集合里";
        }

        /**
         * 给 {@link dev.unimute.failure.RefusalLine} 的「指路」段：
         * 环境类的指路必须点出装/升级/对齐哪一个，这里的形状是「装 X 的 Y 进 mods/」。
         */
        public String fixText() {
            String where = supply
                    .map(entry -> "（" + entry.describe() + "，sha256=" + entry.sha256() + "）")
                    .orElse("（来源清单未收录，需手工取）");
            return "装 " + missingModId + " " + suggestedVersion + "，放进 " + targetDirectory + where
                    + "；模组本身没有写错——声明必需依赖是正常写法，装齐后重新启动即可";
        }

        /** 多行渲染：每个字段单独一行，便于玩家照着抄、也便于脚本按前缀切栏。 */
        public List<String> lines() {
            List<String> lines = new ArrayList<>();
            lines.add("need=" + missingModId);
            for (Requirer requirer : requiredBy) {
                lines.add("  谁在依赖它: " + requirer.describe());
            }
            lines.add("  建议版本: " + suggestedVersion + " —— " + versionBasis);
            lines.add("  来源: " + supplyNote);
            lines.add(supply
                    .map(entry -> "  校验和: sha256=" + entry.sha256() + "（" + entry.fileName() + "，"
                            + entry.sizeBytes() + " 字节；下载后核对，不符即删）")
                    .orElse("  校验和: 未收录（没有哈希就无法安全下载，本件只能手工取并在页面核对）"));
            lines.add("  目标目录: " + targetDirectory);
            lines.add("  " + installLine());
            return List.copyOf(lines);
        }

        private static void requireText(String value, String field) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("照装条目缺字段: " + field);
            }
        }
    }

    /**
     * 从判决记录里拼出照装清单。
     *
     * @param refusals       判决记录原样（只消费 {@link Attribution.EnvironmentFact} 那一种）
     * @param loaded         本次转换出来的全部制品：用来取制品名、版本、声明范围与声明位置
     * @param index          离线供应清单（可以是 {@link DependencySupplyIndex#empty()}）
     * @param modsDirectory  目标目录；调用方从 {@code --gameDir} 取，取不到传默认值
     * @return 按 {@code missingModId} 排序的条目；没有任何缺件时是空表（空表不等于报告缺席）
     */
    public static List<Need> of(
            List<LoadRefusal> refusals,
            List<UmIr.Mod> loaded,
            DependencySupplyIndex index,
            String modsDirectory) {
        Objects.requireNonNull(refusals, "refusals");
        Objects.requireNonNull(loaded, "loaded");
        Objects.requireNonNull(index, "index");
        if (modsDirectory == null || modsDirectory.isBlank()) {
            throw new IllegalArgumentException(
                    "目标目录不得为空：照装条目少这一栏，玩家不知道该往哪儿放");
        }
        Map<String, Map<String, Requirer>> grouped = new TreeMap<>();
        for (LoadRefusal refusal : refusals) {
            if (!(refusal.attribution() instanceof Attribution.EnvironmentFact environment)) {
                continue;
            }
            List<Requirer> requiredBy = requireRsOf(environment, loaded);
            Map<String, Requirer> bucket = grouped.computeIfAbsent(environment.missingModId(), ignored ->
                    new LinkedHashMap<>());
            for (Requirer requirer : requiredBy) {
                bucket.putIfAbsent(requirer.modId() + "|" + requirer.kind() + "|" + requirer.pointer(), requirer);
            }
        }
        List<Need> needs = new ArrayList<>();
        grouped.forEach((missingModId, requiredBy) -> needs.add(needOf(
                missingModId, List.copyOf(requiredBy.values()), index, modsDirectory)));
        return List.copyOf(needs);
    }

    /** 默认目标目录形式：只给相对路径，绝不替玩家猜绝对位置。 */
    public static List<Need> of(List<LoadRefusal> refusals, List<UmIr.Mod> loaded, DependencySupplyIndex index) {
        return of(refusals, loaded, index, DEFAULT_MODS_DIRECTORY);
    }

    /** 整段文本：没有缺件时给空串（调用方据此决定印不印这一节，而不是印一个空标题）。 */
    public static String render(List<Need> needs) {
        Objects.requireNonNull(needs, "needs");
        if (needs.isEmpty()) {
            return "";
        }
        List<String> lines = new ArrayList<>();
        lines.add("缺少 " + needs.size() + " 件必需依赖（逐条可照装；模组本身没有写错）：");
        for (Need need : needs) {
            lines.addAll(need.lines());
        }
        return String.join(System.lineSeparator(), lines);
    }

    /**
     * 一件缺失建议装哪个版本。
     *
     * <p>判据只有一条：清单里的候选版本**要在全部声明范围里都确定成立**。判不了（{@code UNCERTAIN}）
     * 不算成立——把「我们判不了」当成「可以装」，等于让玩家装上去之后在运行期撞一个更难查的错。
     */
    private static Need needOf(
            String missingModId,
            List<Requirer> requiredBy,
            DependencySupplyIndex index,
            String modsDirectory) {
        List<Requirer> sorted = new ArrayList<>(requiredBy);
        sorted.sort(java.util.Comparator.comparing(Requirer::artifact).thenComparing(Requirer::pointer));
        List<Optional<String>> ranges = declaredRangesOf(sorted);
        List<DependencySupplyIndex.Entry> candidates = index.find(missingModId);
        Optional<DependencySupplyIndex.Entry> chosen = candidates.stream()
                .filter(entry -> ranges.stream().allMatch(range -> satisfies(range, entry.version())))
                .findFirst();
        if (chosen.isPresent()) {
            DependencySupplyIndex.Entry entry = chosen.orElseThrow();
            return new Need(
                    missingModId,
                    sorted,
                    entry.version(),
                    "供应清单命中的那一版，在全部 " + ranges.size() + " 条声明范围里都确定成立",
                    chosen,
                    "来源清单条目：" + entry.describe(),
                    modsDirectory);
        }
        boolean noneDeclared = ranges.stream().allMatch(Optional::isEmpty);
        String wanted = noneDeclared
                ? "任一版本"
                : "满足 " + ranges.stream()
                        .map(range -> range.map(text -> "\"" + text + "\"").orElse("未声明（不限定版本）"))
                        .collect(Collectors.joining("、"))
                        + " 的任一版本";
        String basis;
        String note;
        if (candidates.isEmpty()) {
            basis = "本地供应清单未收录 " + missingModId + "，我们不代填版本号";
            note = "未收录 " + missingModId + "：这一栏本应写 "
                    + "modrinth|curseforge 的 project id 与 version id、文件字节数与 sha256；"
                    + "没有条目时写「未收录」而不是编一个项目号";
        } else {
            basis = "清单里收录的版本（" + candidates.stream()
                    .map(DependencySupplyIndex.Entry::version)
                    .collect(Collectors.joining("、")) + "）都不落在声明范围里，或范围我们判不了";
            note = "清单有 " + missingModId + " 的 " + candidates.size() + " 条版本，但没有一条通过范围求值："
                    + "换一版再试，或在清单里补一条落在范围内的版本";
        }
        return new Need(missingModId, sorted, wanted, basis, Optional.empty(), note, modsDirectory);
    }

    /** 一个候选版本过不过一条声明范围；未声明范围（空）恒成立，与 {@link DependencyGraph} 同一口径。 */
    private static boolean satisfies(Optional<String> range, String version) {
        return range
                .filter(VersionRange::declaresRange)
                .map(text -> VersionRange.evaluate(text, version) == VersionRange.Match.MATCHES)
                .orElse(true);
    }

    private static List<Optional<String>> declaredRangesOf(List<Requirer> requiredBy) {
        Set<Optional<String>> ranges = new LinkedHashSet<>();
        for (Requirer requirer : requiredBy) {
            ranges.add(requirer.range());
        }
        List<Optional<String>> sorted = new ArrayList<>(ranges);
        sorted.sort(java.util.Comparator.comparing(range -> range.orElse("")));
        return List.copyOf(sorted);
    }

    /**
     * 判决记录说「{@code fromModId} 缺 {@code missingModId}」，回到制品里把那几条声明取出来。
     *
     * <p>取不到声明时不许丢这一条：那会让一批缺失在报表上整行消失。此时用归因里已经写好的安装侧事实当位置，
     * 制品名写 {@link #UNRESOLVED_ARTIFACT}——「没取到」是要写出来的事实，不是可以静默补一个空的地方。
     */
    private static List<Requirer> requireRsOf(Attribution.EnvironmentFact environment, List<UmIr.Mod> loaded) {
        List<Requirer> found = new ArrayList<>();
        for (UmIr.Mod mod : loaded) {
            if (!mod.mod().id().equals(environment.modId())) {
                continue;
            }
            for (UmIr.Dependency dependency : mod.dependencies()) {
                if (!dependency.modId().equals(environment.missingModId())
                        || dependency.kind() != UmIr.DependencyKind.REQUIRED) {
                    continue;
                }
                found.add(new Requirer(
                        mod.artifact().fileName(),
                        mod.mod().id(),
                        mod.mod().version(),
                        dependency.kind().name(),
                        Optional.ofNullable(dependency.versionRange()).filter(text -> !text.isBlank()),
                        dependency.origin().path() + "#" + dependency.origin().pointer()));
            }
        }
        if (!found.isEmpty()) {
            return found;
        }
        return List.of(new Requirer(
                UNRESOLVED_ARTIFACT,
                environment.modId(),
                "",
                UmIr.DependencyKind.REQUIRED.name(),
                Optional.empty(),
                environment.installSide()));
    }
}
