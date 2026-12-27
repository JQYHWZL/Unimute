package net.minecraftforge.accesstransformer;

/**
 * 上游 Forge 47.4.28 的 {@code WildcardTarget}：类级别通配（{@code *}）——把属性作用到类里所有字段或所有方法。
 */
public class WildcardTarget extends Target {

    private final TargetType wildType;

    public WildcardTarget(String targetName, boolean isMethod) {
        super(targetName);
        this.wildType = isMethod ? TargetType.METHOD : TargetType.FIELD;
    }

    @Override
    public TargetType getType() {
        return TargetType.CLASS;
    }

    @Override
    public String toString() {
        return java.util.Objects.toString(getClassName()) + " " + wildType + "WILDCARD";
    }

    @Override
    public boolean equals(Object obj) {
        if (!(obj instanceof WildcardTarget other)) {
            return false;
        }
        return super.equals(obj) && other.wildType == wildType;
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(getClassName(), getType(), "WILDCARD", wildType);
    }

    @Override
    public String targetName() {
        return "*" + wildType + "*";
    }

    @Override
    public void apply(Object node, AccessTransformer.Modifier targetAccess,
            AccessTransformer.FinalState targetFinalState, java.util.Set<String> privateChanged) {
        if (!(node instanceof org.objectweb.asm.tree.ClassNode classNode)) {
            return;
        }
        if (wildType == TargetType.FIELD) {
            for (org.objectweb.asm.tree.FieldNode fn : classNode.fields) {
                fn.access = targetAccess.mergeWith(fn.access);
                fn.access = targetFinalState.mergeWith(fn.access);
            }
        } else if (wildType == TargetType.METHOD) {
            for (org.objectweb.asm.tree.MethodNode mn : classNode.methods) {
                boolean wasPrivate = (mn.access & 2) == 2;
                mn.access = targetAccess.mergeWith(mn.access);
                mn.access = targetFinalState.mergeWith(mn.access);
                if (wasPrivate && !"<init>".equals(mn.name) && (mn.access & 2) != 2) {
                    privateChanged.add(mn.name + mn.desc);
                }
            }
        }
    }
}
