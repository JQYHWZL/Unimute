package org.spongepowered.asm.obfuscation.mapping.common;

import java.util.Objects;
import org.spongepowered.asm.obfuscation.mapping.IMapping;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.obfuscation.mapping.common.MappingField}：
 * 一条字段映射（{@code owner/name/desc} 三元组）。
 *
 * <p>上游 {@code javap} 原文（0.8.5）：
 *
 * <pre>
 * public class MappingField implements IMapping&lt;MappingField&gt; {
 *   MappingField(String owner, String name); MappingField(String owner, String name, String desc);
 *   Type getType(); String getName(); String getSimpleName(); String getOwner(); String getDesc();
 *   MappingField getSuper(); MappingField move(String); MappingField remap(String);
 *   MappingField transform(String); MappingField copy(); int hashCode(); boolean equals(Object);
 *   String serialise(); String toString();
 * }
 * </pre>
 *
 * <p><b>与 {@link MappingMethod} 的差别（上游原样）</b>：字段的 {@code getName()} 就是裸名字
 * （不拼 owner），{@code toString()} 是 {@code Lowner;name:desc} 形态；方法那边才拼 {@code owner/name}。
 * 两处都照抄，指标签不改成一致——模组按这些字符串做键。
 */
public class MappingField implements IMapping<MappingField> {

    private final String owner;

    private final String name;

    private final String desc;

    public MappingField(String owner, String name) {
        this(owner, name, null);
    }

    public MappingField(String owner, String name, String desc) {
        this.owner = owner;
        this.name = name;
        this.desc = desc;
    }

    @Override
    public Type getType() {
        return Type.FIELD;
    }

    @Override
    public String getName() {
        return this.name;
    }

    @Override
    public final String getSimpleName() {
        return this.name;
    }

    @Override
    public final String getOwner() {
        return this.owner;
    }

    @Override
    public final String getDesc() {
        return this.desc;
    }

    @Override
    public MappingField getSuper() {
        return null;
    }

    @Override
    public MappingField move(String newOwner) {
        return new MappingField(newOwner, this.name, this.desc);
    }

    @Override
    public MappingField remap(String newName) {
        return new MappingField(this.owner, newName, this.desc);
    }

    @Override
    public MappingField transform(String newDesc) {
        return new MappingField(this.owner, this.name, newDesc);
    }

    @Override
    public MappingField copy() {
        return new MappingField(this.owner, this.name, this.desc);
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
        if (!(other instanceof MappingField that)) {
            return false;
        }
        return Objects.equals(this.owner, that.owner) && Objects.equals(this.name, that.name)
                && Objects.equals(this.desc, that.desc);
    }

    @Override
    public String serialise() {
        return this.toString();
    }

    @Override
    public String toString() {
        return "L" + this.owner + ";" + this.name + ":" + (this.desc == null ? "" : this.desc);
    }
}
