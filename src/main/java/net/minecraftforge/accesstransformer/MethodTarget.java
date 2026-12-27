package net.minecraftforge.accesstransformer;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 上游 Forge 47.4.28 的 {@code MethodTarget}：一条 AT 规则指向某个方法（按名字+参数+返回类型定位）。
 */
public class MethodTarget extends Target {

    private final String methodName;
    private final List<org.objectweb.asm.Type> arguments;
    private final org.objectweb.asm.Type returnType;
    private final String signature;

    public MethodTarget(String className, String methodName, List<String> arguments, String returnValue) {
        super(className + "/" + methodName + "(" + argumentDescriptors(arguments) + ")"
                + descriptor(returnValue));
        this.methodName = methodName;
        this.arguments = arguments.stream()
                .map(s -> s.replaceAll("\\.", "/"))
                .map(org.objectweb.asm.Type::getType)
                .collect(Collectors.toList());
        this.returnType = org.objectweb.asm.Type.getType(returnValue.replaceAll("\\.", "/"));
        this.signature = methodName + "(" + arguments.stream().collect(Collectors.joining()) + ")" + returnType;
    }

    private static String descriptor(String type) {
        if (type == null || type.isEmpty()) {
            return "V";
        }
        if (type.length() == 1) {
            return type;
        }
        return "L" + type.replace('.', '/') + ";";
    }

    private static String argumentDescriptors(List<String> arguments) {
        StringBuilder out = new StringBuilder();
        for (String arg : arguments) {
            out.append(descriptor(arg));
        }
        return out.toString();
    }

    @Override
    public TargetType getType() {
        return TargetType.METHOD;
    }

    @Override
    public String toString() {
        return super.toString() + " " + java.util.Objects.toString(signature, methodName + "(" + ")");
    }

    @Override
    public boolean equals(Object obj) {
        if (!(obj instanceof MethodTarget other)) {
            return false;
        }
        return super.equals(obj) && java.util.Objects.equals(methodName, other.methodName)
                && java.util.Objects.deepEquals(arguments, other.arguments)
                && java.util.Objects.equals(returnType, other.returnType);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(getClassName(), getType(), methodName);
    }

    @Override
    public String targetName() {
        return signature;
    }

    @Override
    public void apply(Object node, AccessTransformer.Modifier targetAccess,
            AccessTransformer.FinalState targetFinalState, java.util.Set<String> privateChanged) {
        if (node instanceof org.objectweb.asm.tree.MethodNode methodNode) {
            boolean wasPrivate = (methodNode.access & 2) == 2;
            methodNode.access = targetAccess.mergeWith(methodNode.access);
            methodNode.access = targetFinalState.mergeWith(methodNode.access);
            if (wasPrivate && !"<init>".equals(methodNode.name) && (methodNode.access & 2) != 2) {
                privateChanged.add(methodNode.name + methodNode.desc);
            }
        }
    }
    // region forge1211gen net/minecraftforge/accesstransformer/MethodTarget
    public MethodTarget(java.lang.String a0, java.lang.String a1, java.lang.String a2) {
        super(null);
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.accesstransformer.MethodTarget#<init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
    }
    // endregion forge1211gen
}
