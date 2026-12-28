package net.minecraftforge.common.extensions;

import dev.unimute.failure.HostCodes;
import java.util.Set;
import net.minecraft.class_1792;
import net.minecraft.class_1799;
import net.minecraft.class_1887;

/**
 * Forge 给 {@code Enchantment} 加的扩展接口（对标 Forge 47.4.28
 * {@code net.minecraftforge.common.extensions.IForgeEnchantment}）。
 *
 * <p><b>为什么这个接口必须存在</b>：注入表把 {@code net.minecraft.class_1887}（{@code Enchantment}）与这里对上。
 * 原版的 {@code getDamageBonus(int, MobType)} 不知道打的是哪个物品栈，Forge 补一个带物品栈的版本，
 * 好让「对亡灵额外伤害」这类附魔能按武器材质分档；创造栏还要问「这本附魔书能不能放进这个栏位」。
 *
 * <p><b>依据</b>：上游 sources（{@code forge-1.20.1-47.4.28-sources.jar}，只作阅读依据）；类名/成员名经
 * {@code libs/maps} 的 Tiny 表机械翻成 intermediary，并按真实类型编译校验。
 *
 * <p><b>会抛的成员</b>：{@link #allowedInCreativeTab}，理由见该方法的注释。
 */
public interface IForgeEnchantment {

    /** 上游 {@code private Enchantment self()}。 */
    @SuppressWarnings("unchecked")
    private class_1887 self() {
        return (class_1887) (Object) this;
    }

}
