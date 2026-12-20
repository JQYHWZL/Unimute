package org.spongepowered.asm.obfuscation.mapping;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.obfuscation.mapping.IMapping}：
 * 一条「名字 → 名字」的映射（字段、方法、类各一种）。
 *
 * <p>上游 {@code javap} 原文（0.8.5）：
 *
 * <pre>
 * public interface IMapping&lt;TMapping&gt; {
 *   IMapping$Type getType(); TMapping move(String); TMapping remap(String); TMapping transform(String);
 *   TMapping copy(); String getName(); String getSimpleName(); String getOwner(); String getDesc();
 *   TMapping getSuper(); String serialise();
 *   enum Type { FIELD, METHOD, CLASS, PACKAGE }
 * }
 * </pre>
 *
 * <p>它是 {@code ITargetSelectorRemappable#asMapping()} 的返回类型族——模组拿选择器换映射时，
 * 描述符里写的是这几个名字。少一族，那一步就链接不上。
 */
public interface IMapping<TMapping> {

    Type getType();

    TMapping move(String newOwner);

    TMapping remap(String newName);

    TMapping transform(String newDesc);

    TMapping copy();

    String getName();

    String getSimpleName();

    String getOwner();

    String getDesc();

    TMapping getSuper();

    String serialise();

    /** 映射的种类（顺序照抄上游：{@code ordinal()} 会进比较与序列化）。 */
    enum Type {
        FIELD,
        METHOD,
        CLASS,
        PACKAGE
    }
}
