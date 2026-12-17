package net.minecraftforge.event.entity.player;

import net.minecraft.class_1657;
import net.minecraft.class_1799;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 AnvilRepairEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class AnvilRepairEvent extends PlayerEvent
{
    private final class_1799 left;
    private final class_1799 right;
    private final class_1799 output;
    private float breakChance;

    public AnvilRepairEvent(class_1657 player, class_1799 left, class_1799 right, class_1799 output)
    {
        super(player);
        this.output = output;
        this.left = left;
        this.right = right;
        this.setBreakChance(0.12f);
    }

    public class_1799 getOutput() { return output; }

    public class_1799 getLeft() { return left; }

    public class_1799 getRight() { return right; }

    public float getBreakChance() { return breakChance; }
    public void setBreakChance(float breakChance) { this.breakChance = breakChance; }
}
