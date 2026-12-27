package net.minecraftforge.accesstransformer;

/**
 * 上游 Forge 47.4.28 的 {@code FieldTarget}：一条 AT 规则指向某个字段。
 */
public class FieldTarget extends Target {

    private final String fieldName;

    public FieldTarget(String className, String fieldName) {
        super(className + "/" + fieldName);
        this.fieldName = fieldName;
    }

    @Override
    public TargetType getType() {
        return TargetType.FIELD;
    }

    @Override
    public String toString() {
        return super.toString() + " " + java.util.Objects.toString(fieldName);
    }

    @Override
    public boolean equals(Object obj) {
        if (!(obj instanceof FieldTarget other)) {
            return false;
        }
        return super.equals(obj) && java.util.Objects.equals(fieldName, other.fieldName);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(getClassName(), getType(), fieldName);
    }

    @Override
    public void apply(Object node, AccessTransformer.Modifier targetAccess,
            AccessTransformer.FinalState targetFinalState, java.util.Set<String> privateChanged) {
        if (node instanceof org.objectweb.asm.tree.FieldNode fieldNode) {
            fieldNode.access = targetAccess.mergeWith(fieldNode.access);
            fieldNode.access = targetFinalState.mergeWith(fieldNode.access);
        }
    }

    @Override
    public String targetName() {
        return fieldName;
    }

    public String getFieldName() {
        return fieldName;
    }
}
