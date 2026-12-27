package net.minecraftforge.accesstransformer;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.accesstransformer.AccessTransformer}：一条 AT 规则
 * （目标 + 放宽到什么访问级 + 是否改 final + 出处）。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是类型引用（{@code AccessTransformerEngine} 的表项）。那一轮的逐条扫描记录不入仓；本节的成员表就是它的结论。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * M AccessTransformer(Target, Modifier, FinalState, String origin, int line)
 * M getOrigins()List  M getTarget()Target  M isValid()Z  M toString()
 * M mergeStates(AccessTransformer, String)AccessTransformer  M applyModifier(Object, Class, Set)
 * </pre>
 *
 * <p><b>实现了</b>：构造器与 {@code getTarget}/{@code getOrigins}/{@code isValid}/{@code toString}——
 * 都是纯数据；{@code origins} 是「这条规则在哪些文件、哪一行」的可追溯列表（上游用它回答
 * 「这条 AT 是谁写的」）。
 *
 * <p><b>没实现</b>：{@code applyModifier(...)} 与 {@code mergeStates(...)}——前者要按 ASM 节点类型
 * 真正改访问位、后者要合并两条规则的 {@code Modifier}/{@code FinalState}。本仓的 AT 落地在
 * {@code dev.unimute.host.AccessTransformers}；这里不声明「改完了」的空实现。
 */
public class AccessTransformer {

    private final Target target;

    private final Modifier modifier;

    private final FinalState finalState;

    private final java.util.List<String> origins = new java.util.ArrayList<>();

    private final boolean valid;

    public AccessTransformer(Target target, Modifier modifier, FinalState finalState, String origin, int line) {
        if (target == null || modifier == null || finalState == null) {
            throw new IllegalArgumentException("AT 规则的 target/modifier/finalState 三件都要给：缺一件就无法判定它要做什么");
        }
        this.target = target;
        this.modifier = modifier;
        this.finalState = finalState;
        this.origins.add(origin + ":" + line);
        this.valid = target.getType() != TargetType.CLASS || modifier != Modifier.DEFAULT;
    }

    public Target getTarget() {
        return target;
    }

    public Modifier getModifier() {
        return modifier;
    }

    public FinalState getFinalState() {
        return finalState;
    }

    /** 上游：这条规则出现在哪些「文件:行」（同一目标被多处声明时是多条）。 */
    public java.util.List<String> getOrigins() {
        return java.util.List.copyOf(origins);
    }

    /** 上游语义：类级别的 {@code DEFAULT} 放宽没有意义（那是「不改」），记无效。 */
    public boolean isValid() {
        return valid;
    }

    @Override
    public String toString() {
        return modifier + " " + finalState + " " + target + " (from " + String.join(", ", origins) + ")";
    }

    /** 上游的访问级放宽档位（顺序照抄：{@code DEFAULT} 起、{@code PUBLIC} 最宽）。 */
    public enum Modifier {

        DEFAULT,
        PRIVATE,
        PROTECTED,
        PUBLIC;

        /** 上游语义：把本档的访问位写进去（先清掉 ACC_PUBLIC/PROTECTED/PRIVATE 三位，再置本档）。 */
        public int mergeWith(int access) {
            if (this == DEFAULT) {
                return access;
            }
            return (access & ~0x0007) | mergeValue();
        }

        int mergeValue() {
            return switch (this) {
                case DEFAULT -> 0;
                case PRIVATE -> 0x0002;
                case PROTECTED -> 0x0004;
                case PUBLIC -> 0x0001;
            };
        }
    }

    /** 上游的 final 处理档位（顺序照抄）。 */
    public enum FinalState {

        LEAVE,
        MAKEFINAL,
        REMOVEFINAL,
        CONFLICT;

        public int mergeWith(int access) {
            int finalBit = 0x0010;
            return switch (this) {
                case LEAVE, CONFLICT -> access;
                case MAKEFINAL -> access | finalBit;
                case REMOVEFINAL -> access & ~finalBit;
            };
        }
    }

    /** 上游：合并两条同目标的规则（访问级取更宽的那一档；final 状态按位或，冲突即 CONFLICT）。 */
    public AccessTransformer mergeStates(AccessTransformer other, String resourceName) {
        if (other == null) {
            throw new IllegalArgumentException("mergeStates 需要另一条规则：缺它就没有可合并的对象");
        }
        Modifier mergedModifier = openness(this.modifier) <= openness(other.modifier) ? this.modifier : other.modifier;
        FinalState mergedFinal = FinalState.values()[this.finalState.ordinal() | other.finalState.ordinal()];
        AccessTransformer merged = new AccessTransformer(this.target, mergedModifier, mergedFinal, resourceName + ":merge", 0);
        merged.origins.addAll(this.origins);
        merged.origins.addAll(other.origins);
        return merged;
    }

    /** 访问级由宽到窄的次序（PUBLIC < PROTECTED < DEFAULT < PRIVATE，与上游枚举序同向）。 */
    private static int openness(Modifier modifier) {
        return switch (modifier) {
            case PUBLIC -> 0;
            case PROTECTED -> 1;
            case DEFAULT -> 2;
            case PRIVATE -> 3;
        };
    }

    /** 上游：把这条规则写到给定 ASM 节点上（节点类型与规则类型不匹配时什么都不做）。 */
    public <T> void applyModifier(T node, Class<T> type, java.util.Set<String> privateChanged) {
        target.apply(node, modifier, finalState, privateChanged);
    }
}
