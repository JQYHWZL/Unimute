package net.minecraftforge.event.entity.living;

import java.util.Collection;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraft.class_1282;
import net.minecraft.class_1309;
import net.minecraft.class_1542;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 LivingDropsEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
@net.minecraftforge.eventbus.api.Cancelable
public class LivingDropsEvent extends LivingEvent
{
    private final class_1282 source;
    private final Collection<class_1542> drops;
    private final int lootingLevel;
    private final boolean recentlyHit;

    public LivingDropsEvent(class_1309 entity, class_1282 source, Collection<class_1542> drops, int lootingLevel, boolean recentlyHit)
    {
        super(entity);
        this.source = source;
        this.drops = drops;
        this.lootingLevel = lootingLevel;
        this.recentlyHit = recentlyHit;
    }

    public class_1282 getSource()
    {
        return source;
    }

    public Collection<class_1542> getDrops()
    {
        return drops;
    }

    public int getLootingLevel()
    {
        return lootingLevel;
    }

    public boolean isRecentlyHit()
    {
        return recentlyHit;
    }
    // region forge1211gen net/minecraftforge/event/entity/living/LivingDropsEvent
    public LivingDropsEvent(net.minecraft.class_1309 a0, net.minecraft.class_1282 a1, java.util.Collection a2, boolean a3) {
        super(null);
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.entity.living.LivingDropsEvent#<init>(Lnet/minecraft/class_1309;Lnet/minecraft/class_1282;Ljava/util/Collection;Z)V");
    }
    // endregion forge1211gen
}
