package net.minecraftforge.event.entity.player;

import net.minecraft.class_161;
import net.minecraft.class_1657;
import net.minecraft.class_167;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 AdvancementEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class AdvancementEvent extends PlayerEvent
{
    private final class_161 advancement;

    public AdvancementEvent(class_1657 player, class_161 advancement)
    {
        super(player);
        this.advancement = advancement;
    }

    public class_161 getAdvancement()
    {
        return advancement;
    }

    public static class AdvancementEarnEvent extends AdvancementEvent
    {

        public AdvancementEarnEvent(class_1657 player, class_161 earned)
        {
            super(player, earned);
        }

        @Override
        public class_161 getAdvancement()
        {
            return super.getAdvancement();
        }
    }

    public static class AdvancementProgressEvent extends AdvancementEvent
    {
        private final class_167 advancementProgress;
        private final String criterionName;
        private final AdvancementEvent.AdvancementProgressEvent.ProgressType progressType;

        public AdvancementProgressEvent(class_1657 player, class_161 progressed, class_167 advancementProgress, String criterionName, AdvancementEvent.AdvancementProgressEvent.ProgressType progressType)
        {
            super(player, progressed);
            this.advancementProgress = advancementProgress;
            this.criterionName = criterionName;
            this.progressType = progressType;
        }

        @Override
        public class_161 getAdvancement()
        {
            return super.getAdvancement();
        }

        public class_167 getAdvancementProgress()
        {
            return advancementProgress;
        }

        public String getCriterionName()
        {
            return criterionName;
        }

        public ProgressType getProgressType()
        {
            return progressType;
        }

        public enum ProgressType
        {
            GRANT, REVOKE
        }
    }
}
