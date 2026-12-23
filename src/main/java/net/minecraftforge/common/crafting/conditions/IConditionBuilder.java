package net.minecraftforge.common.crafting.conditions;

import net.minecraft.class_1792;
import net.minecraft.class_6862;

/**
 * 数据生成期拼条件的便利方法集合（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名接口；
 * 九个默认方法按 {@code javap -p -c} 对齐：每个都是一行「造出对应条件对象」）。
 *
 * <p><b>已实现</b>：{@link #TRUE()}、{@link #FALSE()}、{@link #and}、{@link #or}、{@link #not}、
 * {@link #itemExists}、{@link #modLoaded}、{@link #tagEmpty}——全部真返回条件对象，
 * 不抛、不返回假值。
 *
 * <p><b>为什么必须真返回对象</b>：模组的条件提供器在**数据生成期**调这些方法拼出一棵条件树，
 * 再把结果写进 JSON。这里抛异常等于让模组的数据生成整段失败；返回 {@code null} 会在写 JSON 时
 * 变成空条件、静默丢掉条件。
 *
 * <p><b>未实现</b>：无。{@code tagEmpty} 的 {@code TagKey} 注册表键取 {@code class_7924.field_41197}
 * （物品标签），与上游 {@code TagKey#location()} 后转交 {@code TagEmptyCondition} 同形。
 */
public interface IConditionBuilder {

    default ICondition TRUE() {
        return TrueCondition.INSTANCE;
    }

    default ICondition FALSE() {
        return FalseCondition.INSTANCE;
    }

    default ICondition and(ICondition... values) {
        return new AndCondition(values);
    }

    default ICondition or(ICondition... values) {
        return new OrCondition(values);
    }

    default ICondition not(ICondition value) {
        return new NotCondition(value);
    }

    default ICondition itemExists(String namespace, String path) {
        return new ItemExistsCondition(namespace, path);
    }

    default ICondition modLoaded(String modid) {
        return new ModLoadedCondition(modid);
    }

    default ICondition tagEmpty(class_6862<class_1792> tag) {
        return new TagEmptyCondition(tag.comp_327());
    }
}
