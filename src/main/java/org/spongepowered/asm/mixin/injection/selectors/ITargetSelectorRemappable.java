package org.spongepowered.asm.mixin.injection.selectors;

import org.spongepowered.asm.obfuscation.mapping.IMapping;
import org.spongepowered.asm.obfuscation.mapping.common.MappingField;
import org.spongepowered.asm.obfuscation.mapping.common.MappingMethod;

/**
 * 机械移植自 Mixin 0.8.5 的
 * {@code org.spongepowered.asm.mixin.injection.selectors.ITargetSelectorRemappable}：
 * 「能被重映射改写成另一个名字」的选择器。
 *
 * <p>上游 {@code javap} 原文（0.8.5）：
 *
 * <pre>
 * public interface ITargetSelectorRemappable extends ITargetSelectorByName {
 *   boolean isFullyQualified(); boolean isField(); boolean isConstructor(); boolean isClassInitialiser();
 *   boolean isInitialiser(); IMapping&lt;?&gt; asMapping(); MappingMethod asMethodMapping();
 *   MappingField asFieldMapping(); ITargetSelectorRemappable move(String);
 *   ITargetSelectorRemappable transform(String); ITargetSelectorRemappable remapUsing(MappingMethod, boolean);
 * }
 * </pre>
 *
 * <p>实现方是 {@code MemberInfo}；本接口不多声明成员。
 */
public interface ITargetSelectorRemappable extends ITargetSelectorByName {

    boolean isFullyQualified();

    boolean isField();

    boolean isConstructor();

    boolean isClassInitialiser();

    boolean isInitialiser();

    IMapping<?> asMapping();

    MappingMethod asMethodMapping();

    MappingField asFieldMapping();

    ITargetSelectorRemappable move(String newOwner);

    ITargetSelectorRemappable transform(String newDesc);

    ITargetSelectorRemappable remapUsing(MappingMethod mapping, boolean to);
}
