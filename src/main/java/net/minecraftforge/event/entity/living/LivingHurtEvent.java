package net.minecraftforge.event.entity.living;

import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraft.class_1282;
import net.minecraft.class_1309;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 LivingHurtEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
@net.minecraftforge.eventbus.api.Cancelable
public class LivingHurtEvent extends LivingEvent
{
    private final class_1282 source;
    private float amount;
    public LivingHurtEvent(class_1309 entity, class_1282 source, float amount)
    {
        super(entity);
        this.source = source;
        this.amount = amount;
    }

    public class_1282 getSource() { return source; }

    public float getAmount() { return amount; }

    public void setAmount(float amount) { this.amount = amount; }
}
