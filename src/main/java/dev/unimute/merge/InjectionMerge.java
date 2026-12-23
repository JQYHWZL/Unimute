package dev.unimute.merge;

import dev.unimute.failure.Refusals;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Mixin 注入点的合并：<b>能依次叠加的放行，只能生效一条的拒绝</b>。
 *
 * <h2>上游依据（Mixin 0.8.5 / {@code Injector}、{@code Overwrite}）</h2>
 *
 * <ul>
 *   <li>{@code @Inject} / {@code @ModifyReturnValue} 这类是<b>包裹</b>型：同一指令上可以叠加多条，
 *       落地顺序由优先级与配置顺序决定，全部生效——所以两家打同一个 {@code @At} 不是冲突，
 *       是渲染组那种常态。本层为它们产出 {@link Stacked} 记录（谁和谁叠在一起、叠在哪个点）。</li>
 *   <li>{@code @Redirect} / {@code @ModifyConstant} / {@code @ModifyArg(s)} / {@code @ModifyVariable}
 *       是<b>替换</b>型：一家把那条指令换成自己的回调之后，第二家再找「原样的指令」就找不到了。
 *       命中数不足时它按 {@code require} 决定：{@code require>0} 硬失败，默认 {@code require=0}
 *       <b>静默落空</b>——玩家少功能而日志里什么都没有。这就是本项目口径里「静默少做不合法」的形态，
 *       所以我们把它判成冲突并停下，而不是让它悄悄少一条。</li>
 *   <li>{@code @Overwrite} 是把整个方法体换掉。上游 {@code MixinApplicatorStandard#isAlreadyMerged}
 *       判的是优先级：先落地那条的 {@code priority} ≥ 后来者的优先级时，只打一行
 *       {@code "Method overwrite conflict for {} in {}, previously written by {}. Skipping method."}
 *       就把后来者<b>跳过</b>（不抛异常）。所以<b>顶格优先级并列</b>时谁生效取决于应用顺序，
 *       必有一家少功能且进程不报错；而优先级不同时是作者自己声明的先后，高者生效、低者按设计让位。
 *       本层对前者判冲突，对后者只记一条「谁按优先级让位」。</li>
 * </ul>
 *
 * <h2>身份键必须带描述符</h2>
 *
 * <p>{@code (目标类, 成员名, 描述符)} 才算一个落点：只按名字会把重载合成一处（
 * {@code class_634} 那次事故的形态）。描述符解析不出来时<b>我们不猜</b>——那一格进
 * {@link Result#unresolved()}，冲突判据不拿它当证据。
 */
public final class InjectionMerge {

    private InjectionMerge() {}

    /** 注入种类。{@link #shape()} 决定同一落点上第二家能不能也生效。 */
    public enum Kind {
        OVERWRITE(Shape.EXCLUSIVE),
        REDIRECT(Shape.TAKEOVER),
        MODIFY_CONSTANT(Shape.TAKEOVER),
        MODIFY_ARG(Shape.TAKEOVER),
        MODIFY_ARGS(Shape.TAKEOVER),
        MODIFY_VARIABLE(Shape.TAKEOVER),
        INJECT(Shape.STACKING),
        MODIFY_RETURN_VALUE(Shape.STACKING),
        MODIFY_EXPRESSION_VALUE(Shape.STACKING),
        MODIFY_RECEIVER(Shape.STACKING);

        /** 一条落点上两家同时在场时的结局。 */
        public enum Shape {
            /** 整个方法体只能有一份。 */
            EXCLUSIVE,
            /** 一处指令只能被替换一次，第二家静默落空。 */
            TAKEOVER,
            /** 可以依次叠加，全部生效。 */
            STACKING
        }

        private final Shape shape;

        Kind(Shape shape) {
            this.shape = shape;
        }

        public Shape shape() {
            return shape;
        }
    }

    /**
     * 一件制品的一条注入声称。
     *
     * @param artifact     制品名
     * @param mixinClass   mixin 类（内部名），见证里贴它
     * @param targetClass  目标类（{@code @Mixin} 的 value/targets 解析结果，本层不做命名投影）
     * @param targetMember {@code method=} 原文（含描述符时解析结果里也带着它）
     * @param descriptor   目标方法描述符；解析不出来为空串
     * @param kind         注入种类
     * @param atKind       {@code @At#value}（{@code INVOKE}/{@code FIELD}/{@code HEAD}/…）；{@code OVERWRITE} 为空串
     * @param atTarget     {@code @At#target}；没写为空串
     * @param ordinal      {@code @At#ordinal}；没写按上游默认 {@code -1}（全部匹配）
     * @param extra        {@code index=}/{@code name=} 这类进一步区分同一 {@code @At} 的字段
     * @param priority     mixin 配置里的优先级（{@code @Mixin#priority}，上游缺省 {@code 1000}）：
     *                     只有 {@code @Overwrite} 用它判「谁让位」，注入点不用
     */
    public record Claim(
            String artifact,
            String mixinClass,
            String targetClass,
            String targetMember,
            String descriptor,
            Kind kind,
            String atKind,
            String atTarget,
            int ordinal,
            String extra,
            int priority) {

        public Claim {
            artifact = Texts.require(artifact, "mixin.claim.artifact");
            mixinClass = Texts.require(mixinClass, "mixin.claim.mixinClass");
            targetClass = Texts.require(targetClass, "mixin.claim.targetClass");
            targetMember = Texts.orEmpty(targetMember);
            descriptor = Texts.orEmpty(descriptor);
            Objects.requireNonNull(kind, "kind");
            atKind = Texts.orEmpty(atKind);
            atTarget = Texts.orEmpty(atTarget);
            extra = Texts.orEmpty(extra);
        }

        /** 落点键：{@code 目标类#成员描述符 @AtKind(target) ordinal=N extra}。 */
        String pointKey() {
            return targetClass + "#" + targetMember + descriptor + " @" + atKind
                    + "(" + atTarget + ") ordinal=" + ordinal
                    + (extra.isEmpty() ? "" : " " + extra);
        }
    }

    /** 一处被多家叠加的落点（放行，但必须留痕）。 */
    public record Stacked(String point, List<String> artifacts) {
        public Stacked {
            artifacts = List.copyOf(artifacts);
        }
    }

    /**
     * 一次分析的结果。
     *
     * @param conflicts  真冲突（整段替换撞车 / 替换型注入撞同一处）
     * @param stacked    同一落点被多家<b>可叠加</b>注入命中（放行 + 记录）
     * @param unresolved 判不了的那几格（缺描述符 / 缺 {@code method=}）
     */
    public record Result(
            List<MergeFinding> conflicts,
            List<Stacked> stacked,
            List<String> unresolved,
            List<String> displaced) {

        public Result {
            conflicts = List.copyOf(conflicts);
            stacked = List.copyOf(stacked);
            unresolved = List.copyOf(unresolved);
            displaced = List.copyOf(displaced);
        }
    }

    public static Result merge(List<Claim> claims) {
        Map<String, List<Claim>> exclusive = new TreeMap<>();
        Map<String, List<Claim>> points = new TreeMap<>();
        List<String> unresolved = new ArrayList<>();
        List<String> displaced = new ArrayList<>();
        for (Claim claim : claims) {
            if (claim.kind() == Kind.OVERWRITE) {
                if (claim.descriptor().isEmpty()) {
                    unresolved.add(claim.artifact() + " " + claim.mixinClass()
                            + " 的 @Overwrite 没解析出目标方法描述符，无法与别人比对同一目标");
                    continue;
                }
                exclusive.computeIfAbsent(claim.targetClass() + "#" + claim.targetMember()
                        + claim.descriptor(), unused -> new ArrayList<>()).add(claim);
                continue;
            }
            if (claim.targetMember().isEmpty()) {
                unresolved.add(claim.artifact() + " " + claim.mixinClass()
                        + " 的 " + claim.kind() + " 没写 method=，落点不明");
                continue;
            }
            points.computeIfAbsent(claim.pointKey(), unused -> new ArrayList<>()).add(claim);
        }
        List<MergeFinding> conflicts = new ArrayList<>();
        for (Map.Entry<String, List<Claim>> entry : exclusive.entrySet()) {
            List<Claim> group = entry.getValue();
            List<String> artifacts = distinctArtifacts(group);
            if (artifacts.size() < 2) {
                continue;
            }
            int top = group.stream().mapToInt(Claim::priority).max().orElse(0);
            List<String> winners = group.stream().filter(claim -> claim.priority() == top)
                    .map(Claim::artifact).distinct().sorted().toList();
            if (winners.size() > 1) {
                conflicts.add(exclusiveConflict(entry.getKey(), group, winners));
                continue;
            }
            displaced.add(entry.getKey() + "：按声明优先级 " + top + " 由 " + winners.get(0)
                    + " 生效，" + artifacts.stream().filter(name -> !winners.contains(name)).toList()
                    + " 按上游语义让位（上游只打一行 warn，不抛）");
        }
        List<Stacked> stacked = new ArrayList<>();
        for (Map.Entry<String, List<Claim>> entry : points.entrySet()) {
            List<Claim> group = entry.getValue();
            List<String> artifacts = distinctArtifacts(group);
            if (artifacts.size() < 2) {
                continue;
            }
            boolean takeover = group.stream().anyMatch(claim -> claim.kind().shape() == Kind.Shape.TAKEOVER);
            if (takeover) {
                conflicts.add(takeoverConflict(entry.getKey(), group));
            } else {
                stacked.add(new Stacked(entry.getKey(), artifacts));
            }
        }
        return new Result(conflicts, stacked, unresolved, displaced);
    }

    private static MergeFinding exclusiveConflict(String key, List<Claim> group, List<String> minimalSet) {
        Map<String, Boolean> singletons = new LinkedHashMap<>();
        for (String artifact : minimalSet) {
            singletons.put(artifact, true);
        }
        String declarations = group.stream()
                .map(claim -> claim.artifact() + " declaredBy=" + claim.mixinClass())
                .distinct()
                .sorted()
                .toList()
                .toString();
        int top = group.stream().mapToInt(Claim::priority).max().orElse(0);
        String detail = "目标方法 " + key + " 被 " + minimalSet.size()
                + " 件制品各自 @Overwrite，且优先级并列在 " + top + "：" + declarations
                + "。@Overwrite 是把整个方法体换掉，而上游 MixinApplicatorStandard#isAlreadyMerged "
                + "对「先落地那条的 priority ≥ 后来者」只打一行 warn 就把后来者跳过（不抛异常），"
                + "所以并列时谁生效取决于应用顺序，必有一家少功能且进程不报错；"
                + "每一件单独存在时都能落地（见 singletonVerdicts），两件一起才冲突";
        return new MergeFinding(
                MergeSubject.MIXIN,
                Refusals.MIXIN_SLOT_EXCLUSIVE_CONFLICT,
                "CLS-001",
                key,
                minimalSet,
                singletons,
                detail);
    }

    private static MergeFinding takeoverConflict(String key, List<Claim> group) {
        List<String> minimalSet = distinctArtifacts(group);
        Map<String, Boolean> singletons = new LinkedHashMap<>();
        for (String artifact : minimalSet) {
            singletons.put(artifact, true);
        }
        List<String> kinds = group.stream().map(claim -> claim.kind().name()).distinct().sorted().toList();
        String declarations = group.stream()
                .map(claim -> claim.artifact() + " " + claim.mixinClass() + " " + claim.kind())
                .distinct()
                .sorted()
                .toList()
                .toString();
        String detail = "注入点 " + key + " 被 " + minimalSet.size() + " 件制品的 "
                + kinds + " 同时占用：" + declarations
                + "。替换型注入（@Redirect/@ModifyConstant/@ModifyArg/@ModifyVariable）"
                + "把那一处指令换成自己的回调之后，第二家在同一处找不到原样指令；"
                + "命中数不足时默认 require=0 会静默落空，玩家少功能而日志里什么都没有。"
                + "该 ordinal 只指向给定量处的指令，两边都要它就只能生效一条；"
                + "每一件单独存在时都能落地（见 singletonVerdicts）";
        return new MergeFinding(
                MergeSubject.MIXIN,
                Refusals.MIXIN_SLOT_EXCLUSIVE_CONFLICT,
                "CLS-001",
                key,
                minimalSet,
                singletons,
                detail);
    }

    private static List<String> distinctArtifacts(List<Claim> group) {
        return List.copyOf(new LinkedHashSet<>(
                group.stream().map(Claim::artifact).sorted().toList()));
    }
}
