package net.minecraftforge.event.level;

import net.minecraftforge.eventbus.api.Event.HasResult;
import net.minecraft.class_1936;
import net.minecraft.class_2338;
import net.minecraft.class_2975;
import net.minecraft.class_5321;
import net.minecraft.class_5819;
import net.minecraft.class_6880;
import net.minecraft.class_7924;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 SaplingGrowTreeEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
@HasResult
public class SaplingGrowTreeEvent extends LevelEvent
{
    private final class_5819 randomSource;
    private final class_2338 pos;
    private class_6880<class_2975<?, ?>> feature;

    public SaplingGrowTreeEvent(class_1936 level, class_5819 randomSource, class_2338 pos, class_6880<class_2975<?, ?>> feature)
    {
        super(level);
        this.randomSource = randomSource;
        this.pos = pos;
        this.feature = feature;
    }

    public class_5819 getRandomSource()
    {
        return this.randomSource;
    }

    public class_2338 getPos()
    {
        return pos;
    }

    public class_6880<class_2975<?, ?>> getFeature()
    {
        return feature;
    }

    public void setFeature(class_6880<class_2975<?, ?>> feature)
    {
        this.feature = feature;
    }

    public void setFeature(class_5321<class_2975<?, ?>> featureKey)
    {
        this.feature = this.getLevel().method_30349().method_30530(class_7924.field_41239).method_40264(featureKey).orElse(null);
    }
}
