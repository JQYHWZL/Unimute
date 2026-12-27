package net.minecraftforge.accesstransformer;

/**
 * 上游 Forge 47.4.28 的 {@code ClassTarget}：一条 AT 规则指向整个类。
 */
public class ClassTarget extends Target<org.objectweb.asm.tree.ClassNode> {

    public ClassTarget(String className) {
        super(className);
    }

    @Override
    public String targetName() {
        return getClassName();
    }

    @Override
    public void apply(org.objectweb.asm.tree.ClassNode classNode, AccessTransformer.Modifier targetAccess,
            AccessTransformer.FinalState targetFinalState, java.util.Set<String> privateChanged) {
        classNode.access = targetAccess.mergeWith(classNode.access);
        classNode.access = targetFinalState.mergeWith(classNode.access);
        for (org.objectweb.asm.tree.InnerClassNode inner : classNode.innerClasses) {
            if (inner.name.equals(classNode.name)) {
                inner.access = targetAccess.mergeWith(inner.access);
                inner.access = targetFinalState.mergeWith(inner.access);
            }
        }
    }
}
