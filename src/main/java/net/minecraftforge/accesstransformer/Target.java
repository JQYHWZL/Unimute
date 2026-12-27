package net.minecraftforge.accesstransformer;

import org.objectweb.asm.Type;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.accesstransformer.Target}：一条 AT 行指向的成员。
 *
 * <h2>语料证据</h2>
 *
 * <p>{@code Target#getASMType()} 在语料里被真实调用（1 处）；其余是类型引用。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * M Target(String)  M apply(Object, Modifier, FinalState, Set)  M equals(Object)  M hashCode()
 * M getASMType()Type  M getClassName()String  M getType()TargetType  M targetName()String  M toString()
 * </pre>
 *
 * <p><b>实现了</b>：解析与全部访问器，语义按 AT 文件的三条形态（上游同一套）：
 * <ul>
 *   <li>{@code owner} —— 整类放宽（{@link TargetType#CLASS}）；</li>
 *   <li>{@code owner/field} —— 字段（{@link TargetType#FIELD}）；</li>
 *   <li>{@code owner/method(desc)} —— 方法（{@link TargetType#METHOD}），描述符原样保留。</li>
 * </ul>
 * 解析不了的写法**抛 {@link IllegalArgumentException} 并带上原文**，不猜一个缺省形态——
 * 猜错会让一条 AT 静默作用到别的成员上。
 *
 * <h2>形态（2026-12-21 按上游 access 列对齐）</h2>
 *
 * <p>上游 {@code Target} 是**抽象类**：{@code targetName()} 与 {@code apply(...)} 的 access 都是 1025
 * （{@code PUBLIC|ABSTRACT}），由 {@code ClassTarget}/{@code FieldTarget}/{@code MethodTarget} 三个子类各自作答；
 * {@code getClassName()}/{@code getType()}/{@code getASMType()}/{@code equals}/{@code hashCode}/{@code toString()}
 * 在基类上是具体方法。我们此前把整个类写成一个具体类（三态靠一个字段分开），于是 {@code targetName()} 是
 * 普通实例方法——模组按上游形制链接它不会出错，但形态与上游不一致，这道闸判红。
 *
 * <p>现在照上游：{@code Target} 抽象，{@code targetName()} 抽象，具体实现由 {@link Parsed} 提供；
 * 构造走 {@link #parse(String)}——上游的三条形态由三个子类分答，本仓一条解析、一个子类答三态。
 *
 * <p><b>没实现</b>：{@code apply(...)}（把访问位真正写到 ASM 节点上、并与已有位合并）。它要
 * {@code Modifier}/{@code FinalState} 的合并语义与一个 ASM 节点，本仓的 AT 落地在
 * {@code dev.unimute.host.AccessTransformers}；这里不声明一个「什么都没改却返回成功」的方法。
 */
public abstract class Target<T> {

    private final String className;

    private final String targetName;

    private final String descriptor;

    private final TargetType type;

    public Target(String data) {
        if (data == null || data.isBlank()) {
            throw new IllegalArgumentException("AT 目标不得为空：空行会让引擎把整份文件当成一条空规则");
        }
        String text = data.trim();
        int open = text.indexOf('(');
        if (open >= 0 && text.indexOf(')', open) > open) {
            String head = text.substring(0, open);
            this.descriptor = text.substring(open);
            int slash = head.lastIndexOf('/');
            this.className = slash < 0 ? head : head.substring(0, slash);
            this.targetName = slash < 0 ? "" : head.substring(slash + 1);
            this.type = TargetType.METHOD;
        } else if (text.indexOf('/') >= 0) {
            int slash = text.lastIndexOf('/');
            this.className = text.substring(0, slash);
            this.targetName = text.substring(slash + 1);
            this.descriptor = "";
            this.type = TargetType.FIELD;
        } else {
            this.className = text;
            this.targetName = "";
            this.descriptor = "";
            this.type = TargetType.CLASS;
        }
        if (className.isEmpty() || (type != TargetType.CLASS && targetName.isEmpty())) {
            throw new IllegalArgumentException("AT 目标写法解析不出类名或成员名：原文 " + data);
        }
    }

    /**
     * 解析一条 AT 目标（本仓的构造入口）。
     *
     * <p>上游这一步由 {@code TargetParser} 调三个子类的构造器完成；本仓只有一个具体子类
     * （{@link Parsed}），所以这里是一行工厂。**不声明**一个假的「解析失败也给个类级目标」的兜底。
     */
    public static Target parse(String data) {
        return new Parsed(data);
    }

    public String getClassName() {
        return className;
    }

    /** 上游：成员名（类级目标时为空串）。上游是抽象方法，由子类作答。 */
    public abstract String targetName();

    public String getDescriptor() {
        return descriptor;
    }

    public TargetType getType() {
        return type;
    }

    public final Type getASMType() {
        return Type.getObjectType(className.replace('.', '/'));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Target that
                && that.type == type
                && that.className.equals(className)
                && that.targetName.equals(targetName)
                && that.descriptor.equals(descriptor);
    }

    @Override
    public int hashCode() {
        return ((className.hashCode() * 31 + targetName.hashCode()) * 31 + descriptor.hashCode()) * 31 + type.ordinal();
    }

    @Override
    public String toString() {
        return switch (type) {
            case CLASS -> className;
            case FIELD -> className + "/" + targetName;
            case METHOD -> className + "/" + targetName + descriptor;
        };
    }

    /** 上游：把这条规则写到 ASM 节点（类/字段/方法）上；类型不匹配就什么都不做。 */
    public abstract void apply(T node, AccessTransformer.Modifier targetAccess,
            AccessTransformer.FinalState targetFinalState, java.util.Set<String> privateChanged);

    /** 本仓的具体目标：解析结果就在基类字段里，{@code targetName()} 把它答出来（上游由三个子类各答一格）。 */
    private static final class Parsed extends Target<Object> {

        Parsed(String data) {
            super(data);
        }

        @Override
        public String targetName() {
            return nameOf(this);
        }

        @Override
        public void apply(Object node, AccessTransformer.Modifier targetAccess,
                AccessTransformer.FinalState targetFinalState, java.util.Set<String> privateChanged) {
            if (node instanceof org.objectweb.asm.tree.ClassNode classNode) {
                switch (getType()) {
                    case CLASS -> {
                        classNode.access = targetAccess.mergeWith(classNode.access);
                        classNode.access = targetFinalState.mergeWith(classNode.access);
                        for (org.objectweb.asm.tree.InnerClassNode inner : classNode.innerClasses) {
                            if (inner.name.equals(classNode.name)) {
                                inner.access = targetAccess.mergeWith(inner.access);
                                inner.access = targetFinalState.mergeWith(inner.access);
                            }
                        }
                    }
                    case FIELD -> {
                        for (org.objectweb.asm.tree.FieldNode fieldNode : classNode.fields) {
                            if (fieldNode.name.equals(nameOf(this))) {
                                fieldNode.access = targetAccess.mergeWith(fieldNode.access);
                                fieldNode.access = targetFinalState.mergeWith(fieldNode.access);
                            }
                        }
                    }
                    case METHOD -> {
                        for (org.objectweb.asm.tree.MethodNode methodNode : classNode.methods) {
                            if (methodNode.name.equals(nameOf(this))) {
                                methodNode.access = targetAccess.mergeWith(methodNode.access);
                                methodNode.access = targetFinalState.mergeWith(methodNode.access);
                            }
                        }
                    }
                }
            } else if (node instanceof org.objectweb.asm.tree.FieldNode fieldNode) {
                fieldNode.access = targetAccess.mergeWith(fieldNode.access);
                fieldNode.access = targetFinalState.mergeWith(fieldNode.access);
            } else if (node instanceof org.objectweb.asm.tree.MethodNode methodNode) {
                boolean wasPrivate = (methodNode.access & 2) == 2;
                methodNode.access = targetAccess.mergeWith(methodNode.access);
                methodNode.access = targetFinalState.mergeWith(methodNode.access);
                if (wasPrivate && !"<init>".equals(methodNode.name) && (methodNode.access & 2) != 2) {
                    privateChanged.add(methodNode.name + methodNode.desc);
                }
            }
        }
    }

    /**
     * 私有成员在同一个 nest 内可见，但不随继承传下去，所以子类经这个静态访问器读解析结果。
     * 它是私有方法：既不上公开面，也不给模组链接。
     */
    private static String nameOf(Target target) {
        return target.targetName;
    }
}
