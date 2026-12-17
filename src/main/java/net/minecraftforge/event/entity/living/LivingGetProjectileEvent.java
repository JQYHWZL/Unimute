package net.minecraftforge.event.entity.living;

import net.minecraft.class_1309;
import net.minecraft.class_1799;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 LivingGetProjectileEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class LivingGetProjectileEvent extends LivingEvent
{
    private final class_1799 projectileWeaponItemStack;
    private class_1799 projectileItemStack;

    public LivingGetProjectileEvent(class_1309 livingEntity, class_1799 projectileWeaponItemStack, class_1799 ammo)
    {
        super(livingEntity);
        this.projectileWeaponItemStack = projectileWeaponItemStack;
        this.projectileItemStack = ammo;
    }

    public class_1799 getProjectileWeaponItemStack()
    {
        return this.projectileWeaponItemStack;
    }

    public class_1799 getProjectileItemStack()
    {
        return this.projectileItemStack;
    }

    public void setProjectileItemStack(class_1799 projectileItemStack)
    {
        this.projectileItemStack = projectileItemStack;
    }
}
