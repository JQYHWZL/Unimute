package net.minecraftforge.accesstransformer;

/**
 * 上游 Forge 47.4.28 的 {@code InnerClassTarget}：一条 AT 规则指向某个内部类（改其 InnerClasses 条目）。
 */
public class InnerClassTarget extends Target {

    private final String innerName;

    public InnerClassTarget(String className, String innerName) {
        super(innerName);
        this.innerName = innerName;
    }

    @Override
    public String targetName() {
        return innerName;
    }

    @Override
    public String toString() {
        int idx = innerName.lastIndexOf('$');
        return java.util.Objects.toString(getClassName()) + " INNERCLASS "
                + java.util.Objects.toString(innerName.substring(idx + 1));
    }

    @Override
    public boolean equals(Object obj) {
        if (!(obj instanceof InnerClassTarget other)) {
            return false;
        }
        return super.equals(obj) && java.util.Objects.equals(innerName, other.innerName);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(getClassName(), getType(), innerName);
    }

    @Override
    public void apply(Object node, AccessTransformer.Modifier targetAccess,
            AccessTransformer.FinalState targetFinalState, java.util.Set<String> privateChanged) {
        if (node instanceof org.objectweb.asm.tree.ClassNode classNode) {
            for (org.objectweb.asm.tree.InnerClassNode inner : classNode.innerClasses) {
                if (inner.name.equals(innerName)) {
                    inner.access = targetAccess.mergeWith(inner.access);
                    inner.access = targetFinalState.mergeWith(inner.access);
                }
            }
        }
    }
}
