package dev.unimute.failure;

import java.util.Objects;

/**
 * 「未知面」的<b>唯一判据</b>：把「我们不认识/没实现/没见过」收敛成三种结局，永不因为一条未知把整批搞崩。
 *
 * <h2>总规则（明文）</h2>
 *
 * <p><b>未知不等于有罪。</b>任何未知路径的默认结局是「带码观察 + 继续」；只有<b>同时</b>满足
 * 「上游确实有这个东西（字节证明）」<b>且</b>「模组把它当必需用（不是探测/可选/兜底）」时，才升级为
 * 我方缺口或带码拒绝。
 *
 * <h2>为什么判据只写在一处</h2>
 *
 * <p>八类未知面的产出点分散在转换、预检、注入、注册、事件、入口点、元数据、字节读取八处。
 * 每处各写一份「什么算未知、未知怎么办」，结果必然是其中一两处把「判不了」折成「我方债」——
 * 本仓已经为此付过一次账（{@code PROBE_ONLY=1}：探测形态几乎一条都没被判成探测）。
 *
 * <h2>三条不变式（用例钉住）</h2>
 *
 * <ol>
 *   <li>{@link Outcome#OBSERVE_CONTINUE} 是默认值，也是除「上游有 + 必需」与「静态初始化失败」之外<b>唯一</b>的结局；</li>
 *   <li>{@link Outcome#ISOLATE_ARTIFACT} 只停那一件，同批其余件继续；</li>
 *   <li>没有任何一条路径返回「把整批停下」——那不在枚举里，所以写不出来。</li>
 * </ol>
 */
public final class UnknownContainment {

    /** 八类未知面（与 {@code handoffs/UNIM-385/unknown-containment.md} 的 U1–U8 一一对应）。 */
    public enum Face {
        /** U1 反射：{@code Class.forName} / 成员查找 / {@code MethodHandles}。 */
        REFLECTION,
        /** U2 可选 mixin：{@code @Pseudo} / {@code required=false} / {@code require=0} 零匹配。 */
        OPTIONAL_MIXIN,
        /** U3 未知注解 / 未知元素：不认识的 {@code @At} 种类、未实现的注解、未知配置键。 */
        UNKNOWN_ANNOTATION,
        /** U4 未知成员形态：同名多候选、描述符漂移（走半增量适配，不判模组错）。 */
        UNKNOWN_MEMBER_SHAPE,
        /** U5 未知注册表 / 未知事件类型。 */
        UNKNOWN_REGISTRY_OR_EVENT,
        /** U6 静态初始化抛错（{@code <clinit>}）。 */
        STATIC_INIT,
        /** U7 未知依赖区间 / 未知元数据键。 */
        UNKNOWN_DEPENDENCY_SYNTAX,
        /** U8 未知字节 / 未知 payload。 */
        UNREADABLE_BYTES
    }

    /** 上游存在性：三档，{@code NO_EVIDENCE} 不许折成另外两档。 */
    public enum Upstream { PRESENT, ABSENT, NO_EVIDENCE }

    /** 模组对这条东西的要求强度：由字节可判的声明决定。 */
    public enum Requirement {
        /** 必需：没写 {@code @Pseudo}/`required=false`/`require=0`，也没有 catch 兜底。 */
        REQUIRED,
        /** 可选：模组声明了可以缺。 */
        OPTIONAL,
        /** 探测：模组就是这么用的（catch 兜底、{@code isModLoaded} 守卫、零匹配容许）。 */
        PROBED
    }

    /** 结局：只有这四种，没有「停下整批」。 */
    public enum Outcome {
        /** 带码观察 + 继续（默认）。 */
        OBSERVE_CONTINUE,
        /** 我方缺口：进缺口台账，制品判 {@code PARTIALLY_EFFECTIVE}（不是通过）。 */
        REAL_GAP,
        /** 带码拒绝这一件：模组侧问题或我们无法安全承载的那一条。 */
        REFUSE_WITH_CODE,
        /** 停这一件、带码，同批其余件继续（静态初始化失败走这一档）。 */
        ISOLATE_ARTIFACT
    }

    private UnknownContainment() {}

    /**
     * 总判据：{@code face} × {@code upstream} × {@code requirement} → 结局。
     *
     * <p>判定顺序固定（顺序就是判据，换一下结论就变）：
     * <ol>
     *   <li>静态初始化失败 → {@link Outcome#ISOLATE_ARTIFACT}（它没有「继续」可言：那件已经不可用）；</li>
     *   <li>模组自己不要求它存在（可选/探测） → {@link Outcome#OBSERVE_CONTINUE}；</li>
     *   <li>上游也没有 / 判不了 → {@link Outcome#OBSERVE_CONTINUE}（判不了记 {@code UNKNOWN_FACE_UNPROVEN}）；</li>
     *   <li>上游有 + 模组必需 → 升级：未知成员形态走 {@link Outcome#REFUSE_WITH_CODE}
     *       （先试半增量适配，适配不了才拒）；其余走 {@link Outcome#REAL_GAP}。</li>
     * </ol>
     */
    public static Outcome decide(Face face, Upstream upstream, Requirement requirement) {
        Objects.requireNonNull(face, "unknown.face");
        Objects.requireNonNull(upstream, "unknown.upstream");
        Objects.requireNonNull(requirement, "unknown.requirement");
        if (face == Face.STATIC_INIT) {
            return Outcome.ISOLATE_ARTIFACT;
        }
        if (requirement != Requirement.REQUIRED) {
            return Outcome.OBSERVE_CONTINUE;
        }
        if (upstream != Upstream.PRESENT) {
            // ABSENT：上游也没有，谁都没少东西。NO_EVIDENCE：判不了——记 UNKNOWN，不许默认按我方债。
            return Outcome.OBSERVE_CONTINUE;
        }
        return face == Face.UNKNOWN_MEMBER_SHAPE ? Outcome.REFUSE_WITH_CODE : Outcome.REAL_GAP;
    }

    /**
     * 这条未知该报哪个码。{@code guardedLike} 只对 {@link Face#REFLECTION} 有意义（有没有 catch 兜底）。
     *
     * <p>码与结局分两栏：结局说「怎么办」，码说「我们撞见的是什么」。同一结局不同码不该合并——
     * 合并之后报表按码聚合时就再也分不出「我们没实现这类注解」与「我们没实现这类依赖写法」。
     */
    public static String defaultCode(Face face, boolean guardedLike) {
        Objects.requireNonNull(face, "unknown.face");
        return switch (face) {
            case REFLECTION -> guardedLike ? ObservationCodes.REFLECTION_GUARDED : ObservationCodes.REFLECTION_UNGUARDED;
            case OPTIONAL_MIXIN -> ObservationCodes.SOFT_PROBE;
            case UNKNOWN_ANNOTATION -> ObservationCodes.UNKNOWN_AT_KIND;
            case UNKNOWN_MEMBER_SHAPE -> ObservationCodes.MEMBER_SHAPE_HALF_INCREMENTAL;
            case UNKNOWN_REGISTRY_OR_EVENT -> ObservationCodes.UNKNOWN_EVENT_TYPE;
            case STATIC_INIT -> ObservationCodes.MOD_CLASS_INIT_FAILED;
            case UNKNOWN_DEPENDENCY_SYNTAX -> ObservationCodes.DEPENDENCY_RANGE_UNPARSED;
            case UNREADABLE_BYTES -> ObservationCodes.UNREADABLE_CLASS_BYTES;
        };
    }

    /** 未知元数据键那一格（{@code parent} 一类）：与「未知 @At 种类」分开，修法不同。 */
    public static String metadataKeyCode() {
        return ObservationCodes.UNKNOWN_METADATA_KEY;
    }

    /** 未知 registry key 那一格：与「未知事件类型」分开，修法不同（建表 vs 接派发）。 */
    public static String registryKeyCode() {
        return ObservationCodes.UNKNOWN_REGISTRY_KEY;
    }

    /** 未知注解**元素**（注解认识、参数不认识）那一格。 */
    public static String annotationElementCode() {
        return ObservationCodes.UNKNOWN_ANNOTATION_ELEMENT;
    }

    /** 未知运行期 payload 那一格。 */
    public static String payloadCode() {
        return ObservationCodes.UNKNOWN_PAYLOAD;
    }

    /** 判不了上游有没有时的码：与「确实没有」必须分开，否则「我们没查」会看起来像「上游没有」。 */
    public static String unprovenCode() {
        return ObservationCodes.UNKNOWN_FACE_UNPROVEN;
    }

    /**
     * 一条未知面的观察记录：一条一行，字段齐全才能复核。
     *
     * <p>构造即校验；理由长度与 {@link CapabilityGap} 同一口子（≥ 8 字）。
     */
    public record Observation(
            Face face, String code, Outcome outcome, String modId, String artifact, String target, String evidence) {

        public Observation {
            Objects.requireNonNull(face, "observation.face");
            code = requireText(code, "observation.code");
            Objects.requireNonNull(outcome, "observation.outcome");
            if (!ObservationCodes.isObservation(code) && !ObservationCodes.MOD_CLASS_INIT_FAILED.equals(code)) {
                throw new IllegalArgumentException("观察码未在 ObservationCodes 登记: " + code);
            }
            modId = requireText(modId, "observation.modId");
            artifact = requireText(artifact, "observation.artifact");
            target = requireText(target, "observation.target");
            evidence = requireText(evidence, "observation.evidence");
            if (evidence.length() < 8) {
                throw new IllegalArgumentException("观察证据过短（需 ≥ 8 字）: " + evidence);
            }
            if (outcome == Outcome.OBSERVE_CONTINUE && ObservationCodes.MOD_CLASS_INIT_FAILED.equals(code)) {
                throw new IllegalArgumentException(
                        "静态初始化失败不能记成「继续」：那件制品已经不可用，结局必须是 ISOLATE_ARTIFACT");
            }
        }

        /** 日志行：{@code UNKNOWN_FACE code=… face=… outcome=… mod=… target=… evidence=…}。 */
        public String line() {
            return "UNKNOWN_FACE code=" + code + " face=" + face + " outcome=" + outcome + " mod=" + modId
                    + " target=" + target + " artifact=" + artifact + " evidence=" + evidence;
        }

        private static String requireText(String value, String field) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("观察记录字段不得为空: " + field);
            }
            return value;
        }
    }
}
