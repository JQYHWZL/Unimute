package dev.unimute.host;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.plan.PlanUniqueness;
import dev.unimute.plan.RegistrationFact;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 注册项唯一性的事实源：**入口点跑完之后**从运行期读回，判「同一格有没有两个声称者」。
 *
 * <h2>为什么这一档从计划期挪到了这里</h2>
 *
 * <p>{@code plan/PlanUniqueness} 的注册 id 那一档要的是 {@code registryKey#namespace:path}，而这两半在计划期
 * 都解不出来：注册表实例在类文件里只是一个字段引用（{@code class_7923#field_…}），id 又多由模组在运行期拼。
 * 于是那一档在生产默认路径上一直是 {@code not-collected}（显式记账，不是静默通过）。
 *
 * <p>改成运行期读回的依据：**注册表自己给出的就是全部事实**——声称由我们的桥在登记那一刻记下
 * （{@link RegistryBridge.Claim}：谁、哪张表、哪个 id、来处），差集再补上绕过桥的那些注册
 * （{@link RegistryReadback.Diff}）。索引期「注册表字段 → 键」那条路只能补上注册表那一半，
 * {@code namespace:path} 那一半仍然缺——半个键拼出来的 {@code slot()} 会把两张表里的同名 id 判成冲突，
 * 那是误杀正常制品，比漏判贵得多。
 *
 * <h2>三档结局，都要说出来</h2>
 *
 * <ol>
 *   <li><b>采到了</b>：{@code uniqueness.facts=<n> state=collected units=<n> sites=<n>}——每一件真的注册了东西的
 *       制品都会让它出现；</li>
 *   <li><b>没采到</b>：一个声称都没有、读回也没有新增（例：纯资源包制品）→ {@code state=not-collected} 并带理由，
 *       不许当成「判过了、结果干净」；</li>
 *   <li><b>有重名</b>：同一格被两个**不同的**单元声称 → 交一条 {@link RegistryBridge.Conflict}
 *       （{@code REGISTRY_DUPLICATE}），两个来源与完整 id 都在里面。</li>
 * </ol>
 *
 * <h2>与落地路径那一条冲突判定的分工</h2>
 *
 * <p>桥在 {@code landOne} 里判的是「同一批延迟项里两次落地撞同一格」，它在**落地前**就停住，防止第二个值
 * 覆盖第一个；本类判的是**整次运行的全部声称**，包括跨 {@code DeferredRegister} 批次、跨 {@code RegisterEvent}
 * 回调的那些——桥的台账是逐批的，看不见别批。已经由落地报过的那一格这里不再报第二次
 * （{@link #judge} 的 {@code alreadyReported}）：同一个事实只有一个产出点，两处各报一次会在报表里翻倍。
 *
 * <h2>为什么拒绝码是 {@code REGISTRY_DUPLICATE} 而不是 {@code PLAN_REGISTRATION_ID_TWICE}</h2>
 *
 * <p>后者登记在册的含义是「计划期没把同一个制品的两份声明合成一份」，归 {@code LOADER_DEFECT}。
 * 运行期看到的是**两个模组抢同一格**：那不是计划期漏做（计划期本来就解不出这些 id），把我们的名字写上去
 * 等于替模组背锅——归因一错，坏的那件制品就永远不会被找出来。码表里已有 {@code REGISTRY_DUPLICATE}
 * （{@code MOD_CONFLICT}，带可重算的最小见证），这里用它。
 */
final class RegistrationUniqueness {

    /** 读回一侧的声称者前缀：这类注册绕过了我们的桥，只有命名空间可推定，不许冒充某个模组。 */
    static final String READBACK_UNIT_PREFIX = "readback:";

    private RegistrationUniqueness() {
    }

    /**
     * 这一档的结论。
     *
     * @param facts      采集读数（含 {@code line()} 那一行；{@code state=collected} 才是真的判过）
     * @param duplicates 同一格被两个不同单元声称的那些格，每个一条冲突
     * @param lines      逐格台账（{@code uniqueness.claim …}），排序固定
     */
    record Verdict(PlanUniqueness.FactSheet facts, List<RegistryBridge.Conflict> duplicates, List<String> lines) {

        Verdict {
            Objects.requireNonNull(facts, "uniqueness.facts");
            duplicates = List.copyOf(duplicates);
            lines = List.copyOf(lines);
        }
    }

    /**
     * 判一次。
     *
     * @param scope           范围标签（进拒绝记录的主语，例如 {@code 本次加载集}）
     * @param claims          本次运行的全部注册声称（{@link RegistryBridge#claims()}）
     * @param added           读回相对落地前新增的注册项
     * @param alreadyReported 落地路径已经报过冲突的格（{@code registry|id}），这里不再报第二次
     */
    static Verdict judge(
            String scope,
            List<RegistryBridge.Claim> claims,
            List<HostRegistry.Registration> added,
            Set<String> alreadyReported) {
        Objects.requireNonNull(scope, "scope");
        Objects.requireNonNull(claims, "claims");
        Objects.requireNonNull(added, "added");
        Objects.requireNonNull(alreadyReported, "alreadyReported");

        List<RegistrationFact> facts = facts(claims, added);
        Set<String> units = new TreeSet<>();
        for (RegistrationFact fact : facts) {
            units.add(fact.unitId());
        }
        PlanUniqueness.FactSheet sheet = facts.isEmpty()
                ? PlanUniqueness.FactSheet.notCollected(units.size(), added.size(), notCollectedReason(claims, added))
                : PlanUniqueness.FactSheet.collected(facts, units.size(), added.size());

        Map<String, List<RegistrationFact>> bySlot = new TreeMap<>();
        for (RegistrationFact fact : facts) {
            bySlot.computeIfAbsent(fact.slot(), unused -> new ArrayList<>()).add(fact);
        }
        List<RegistryBridge.Conflict> duplicates = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, List<RegistrationFact>> slot : bySlot.entrySet()) {
            Set<String> claimants = new TreeSet<>();
            for (RegistrationFact fact : slot.getValue()) {
                claimants.add(fact.unitId());
            }
            RegistrationFact first = slot.getValue().get(0);
            lines.add("uniqueness.claim id=" + first.identifier() + " registry=" + first.registryKey()
                    + " claimants=" + claimants.size() + " units=" + String.join(",", claimants)
                    + " sources=" + sourcesOf(slot.getValue()));
            if (claimants.size() < 2 || alreadyReported.contains(pairKey(first.identifier(), new ArrayList<>(claimants)))) {
                // 只有一个声称者：这一格没有问题。两个以上但落地已经报过：同一个事实已经有产出点，
                // 这里再报一条会让报表把一次重名数成两次。
                continue;
            }
            duplicates.add(duplicate(scope, first, new ArrayList<>(claimants), slot.getValue()));
        }
        return new Verdict(sheet, duplicates, lines);
    }

    /** 事实表：声称（exact 归属）∪ 只出现在读回里的注册（归属按命名空间推定，逐条标出来）。 */
    private static List<RegistrationFact> facts(
            List<RegistryBridge.Claim> claims, List<HostRegistry.Registration> added) {
        Set<RegistrationFact> facts = new TreeSet<>(java.util.Comparator.comparing(RegistrationFact::slot)
                .thenComparing(RegistrationFact::unitId)
                .thenComparing(RegistrationFact::sourceRef));
        Set<String> claimedSlots = new TreeSet<>();
        for (RegistryBridge.Claim claim : claims) {
            claimedSlots.add(claim.registryId() + "|" + claim.identifier());
            facts.add(new RegistrationFact(
                    claim.modId(), claim.registryId(), claim.identifier(), "registry-claim:" + claim.declaration()));
        }
        for (HostRegistry.Registration registration : added) {
            String key = registration.kind().key() + "|" + registration.identifier();
            if (claimedSlots.contains(key)) {
                // 台账已经点名过这一格：读回那一份是同一件事的第二次看见，不是第二个声称者。
                continue;
            }
            facts.add(new RegistrationFact(
                    READBACK_UNIT_PREFIX + registration.modId(),
                    registration.kind().key(),
                    registration.identifier(),
                    "registry-readback（只有命名空间，归属是推定）"));
        }
        return List.copyOf(facts);
    }

    private static String notCollectedReason(
            List<RegistryBridge.Claim> claims, List<HostRegistry.Registration> added) {
        if (claims.isEmpty() && added.isEmpty()) {
            return "本次运行没有任何注册声称，读回也没有新增：这一件没有可判的注册项（不是「判过了、结果干净」）";
        }
        return "声称 " + claims.size() + " 条、读回新增 " + added.size()
                + " 条，但读回的 id 与注册表键凑不成合法的 namespace:path（这一档没判过，不是干净）";
    }

    private static String sourcesOf(List<RegistrationFact> facts) {
        Set<String> sources = new TreeSet<>();
        for (RegistrationFact fact : facts) {
            sources.add(fact.unitId() + "@" + fact.sourceRef());
        }
        return String.join(" 与 ", sources);
    }

    /**
     * 一条重名：两个来源与完整 id 都在记录里，理由写明「两边各自单独都不冲突」——那是冲突的最小见证。
     */
    private static RegistryBridge.Conflict duplicate(
            String scope,
            RegistrationFact first,
            List<String> claimants,
            List<RegistrationFact> facts) {
        String id = first.identifier();
        String registryId = first.registryKey();
        Map<String, String> sources = new LinkedHashMap<>();
        for (RegistrationFact fact : facts) {
            sources.putIfAbsent(fact.unitId(), fact.sourceRef());
        }
        String detail = scope + " 里 " + claimants.size() + " 个单元都声称要往 " + registryId + " 放 " + id
                + "：" + sources.entrySet().stream()
                        .map(entry -> entry.getKey() + "（" + entry.getValue() + "）")
                        .reduce((left, right) -> left + " 与 " + right)
                        .orElse("-")
                + "。两个单元各自单独都不冲突，同场加载即撞名：注册表里这一格只能有一个主人，"
                + "第二个值要么覆盖第一个、要么被原版拒绝，两种都不是我们替模组做的决定";
        return new RegistryBridge.Conflict(
                Refusals.REGISTRY_DUPLICATE,
                id,
                claimants.get(0),
                claimants.get(1),
                detail,
                RegistryBridge.Origin.MOD_VS_MOD);
    }

    /**
     * 把一条重名折成拒绝记录（与 {@code HostLauncher#conflictRefusal} 同一套归属）。
     *
     * <p>为什么这里也留一条：这一档的结论要能单独被读（用例与报表都直接看它），而它折出来的归属必须与
     * 落地路径那一条**同一个形状**——`ConflictWitness` 带两个来源，`MOD_CONFLICT`。两处各写一份归属，
     * 同一次重名会在报表里得到两种性质。
     */
    static LoadRefusal refusalOf(RegistryBridge.Conflict conflict) {
        String detail = "注册重名 " + conflict.identifier() + "：先 " + conflict.firstModId()
                + "，后 " + conflict.secondModId() + "；" + conflict.detail();
        return Refusals.refuse(new FailureClassifier.Draft(
                conflict.code(),
                conflict.identifier(),
                "CLS-022",
                detail,
                new Attribution.ConflictWitness(
                        List.of(conflict.firstModId(), conflict.secondModId()),
                        Map.of(conflict.firstModId(), true, conflict.secondModId(), true))));
    }

    /**
     * 落地路径报过的那些重名：{@code id|先|后}。
     *
     * <p>为什么键里没有注册表：{@link RegistryBridge.Conflict} 记的是「两件模组抢同一个 id」，注册表键在
     * 它的理由文本里（落地那一刻本来就知道是哪张表）。这里按「id + 两个来源」对齐，是为了让同一个事实
     * 只被报一次：两个模组在同一张表里抢同一个 id 时，落地路径与这里看到的是同一批声称者。
     */
    static Set<String> slotsOf(List<RegistryBridge.Conflict> conflicts) {
        Set<String> slots = new TreeSet<>();
        for (RegistryBridge.Conflict conflict : conflicts) {
            slots.add(pairKey(conflict.identifier(), List.of(conflict.firstModId(), conflict.secondModId())));
        }
        return slots;
    }

    private static String pairKey(String identifier, List<String> claimants) {
        List<String> sorted = new ArrayList<>(claimants);
        java.util.Collections.sort(sorted);
        return identifier + "|" + String.join("|", sorted);
    }
}
