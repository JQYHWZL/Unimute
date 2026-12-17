package net.minecraftforge.event.entity.living;

import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraft.class_1309;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 LivingChangeTargetEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
@Cancelable
public class LivingChangeTargetEvent extends LivingEvent
{
    private final ILivingTargetType targetType;
    private final class_1309 originalTarget;
    private class_1309 newTarget;

    public LivingChangeTargetEvent(class_1309 entity, class_1309 originalTarget, ILivingTargetType targetType)
    {
        super(entity);
        this.originalTarget = originalTarget;
        this.newTarget = originalTarget;
        this.targetType = targetType;
    }

    public class_1309 getNewTarget()
    {
        return newTarget;
    }

    public void setNewTarget(class_1309 newTarget)
    {
        this.newTarget = newTarget;
    }

    public ILivingTargetType getTargetType()
    {
        return targetType;
    }

    public class_1309 getOriginalTarget()
    {
        return originalTarget;
    }

    public static interface ILivingTargetType
    {

    }

    public static enum LivingTargetType implements ILivingTargetType
    {

        MOB_TARGET,

        BEHAVIOR_TARGET;
    }
}
