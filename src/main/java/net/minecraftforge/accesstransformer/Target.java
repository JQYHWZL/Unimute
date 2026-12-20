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
 * <p><b>没实现</b>：{@code apply(...)}（把访问位真正写到 ASM 节点上、并与已有位合并）。它要
 * {@code Modifier}/{@code FinalState} 的合并语义与一个 ASM 节点，本仓的 AT 落地在
 * {@code dev.unimute.host.AccessTransformers}；这里不声明一个「什么都没改却返回成功」的方法。
 */
public class Target {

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

    public String getClassName() {
        return className;
    }

    public String targetName() {
        return targetName;
    }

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
}
