package org.spongepowered.asm.obfuscation.mapping.common;

import java.util.Objects;
import java.util.Optional;
import org.spongepowered.asm.obfuscation.mapping.IMapping;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.obfuscation.mapping.common.MappingMethod}：
 * 一条方法映射（{@code owner/name/desc} 三元组）。
 *
 * <p>上游 {@code javap} 原文（0.8.5）：
 *
 * <pre>
 * public class MappingMethod implements IMapping&lt;MappingMethod&gt; {
 *   MappingMethod(String owner, String name); MappingMethod(String owner, String name, String desc);
 *   Type getType(); String getName(); String getSimpleName(); String getOwner(); String getDesc();
 *   MappingMethod getSuper(); boolean isConstructor(); MappingMethod move(String); MappingMethod remap(String);
 *   MappingMethod transform(String); MappingMethod copy(); MappingMethod addPrefix(String);
 *   int hashCode(); boolean equals(Object); String serialise(); String toString();
 * }
 * </pre>
 *
 * <p><b>语义逐条照抄上游</b>：{@code getSimpleName()} 是名字的最后一段；{@code move} 换 owner、
 * {code remap} 换名字、{@code transform} 换描述符，三者都返回<b>新对象</b>（本类不可变）；
 * {@code getSuper()} 恒 {@code null}——方法没有「父映射」这个概念，上游就是给 null。
 */
public class MappingMethod implements IMapping<MappingMethod> {

    private final String owner;

    private final String name;

    private final String desc;

    public MappingMethod(String owner, String name) {
        this(owner, name, null);
    }

    public MappingMethod(String owner, String name, String desc) {
        this.owner = owner;
        this.name = name;
        this.desc = desc;
    }

    @Override
    public Type getType() {
        return Type.METHOD;
    }

    /** 上游: {@code owner} 有就拼成 {@code owner/name}；名字本身缺席时整条也缺席（上游同一取值）。 */
    @Override
    public String getName() {
        return Optional.ofNullable(this.name)
                .map(name -> (this.owner != null ? this.owner + "/" : "") + name)
                .orElse(null);
    }

    @Override
    public String getSimpleName() {
        return this.name;
    }

    @Override
    public String getOwner() {
        return this.owner;
    }

    @Override
    public String getDesc() {
        return this.desc;
    }

    @Override
    public MappingMethod getSuper() {
        return null;
    }

    /** 上游原样：是不是一个构造器（{@code <init>}）。 */
    public boolean isConstructor() {
        return "<init>".equals(this.name);
    }

    @Override
    public MappingMethod move(String newOwner) {
        return new MappingMethod(newOwner, this.name, this.desc);
    }

    @Override
    public MappingMethod remap(String newName) {
        return new MappingMethod(this.owner, newName, this.desc);
    }

    @Override
    public MappingMethod transform(String newDesc) {
        return new MappingMethod(this.owner, this.name, newDesc);
    }

    @Override
    public MappingMethod copy() {
        return new MappingMethod(this.owner, this.name, this.desc);
    }

    /** 上游原样：名字前加前缀（remap 链上「加个 {@code method_}」那种用法）。 */
    public MappingMethod addPrefix(String prefix) {
        String simpleName = this.getSimpleName();
        return simpleName.startsWith(prefix) ? this
                : new MappingMethod(this.owner, prefix + simpleName, this.desc);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.owner, this.name, this.desc);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MappingMethod that)) {
            return false;
        }
        return Objects.equals(this.owner, that.owner) && Objects.equals(this.name, that.name)
                && Objects.equals(this.desc, that.desc);
    }

    /** 上游原样：{@code owner/name(desc)return} 那种一行形态。 */
    @Override
    public String serialise() {
        return this.toString();
    }

    @Override
    public String toString() {
        return this.getName() + (this.desc != null ? this.desc : "");
    }
}
