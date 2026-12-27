package net.minecraftforge.event;

import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;
import net.minecraft.class_1657;
import net.minecraft.class_1799;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 AnvilUpdateEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
@Cancelable
public class AnvilUpdateEvent extends Event
{

    private final class_1799 left;
    private final class_1799 right;
    private final String name;
    private class_1799 output;
    private int cost;
    private int materialCost;
    private final class_1657 player;

    public AnvilUpdateEvent(class_1799 left, class_1799 right, String name, int cost, class_1657 player)
    {
        this.left = left;
        this.right = right;
        this.output = class_1799.field_8037;
        this.name = name;
        this.player = player;
        this.setCost(cost);
        this.setMaterialCost(0);
    }

    public class_1799 getLeft()
    {
        return left;
    }

    public class_1799 getRight()
    {
        return right;
    }

    public String getName()
    {
        return name;
    }

    public class_1799 getOutput()
    {
        return output;
    }

    public void setOutput(class_1799 output)
    {
        this.output = output;
    }

    public int getCost()
    {
        return cost;
    }

    public void setCost(int cost)
    {
        this.cost = cost;
    }

    public int getMaterialCost()
    {
        return materialCost;
    }

    public void setMaterialCost(int materialCost)
    {
        this.materialCost = materialCost;
    }

    public class_1657 getPlayer()
    {
        return this.player;
    }
    // region forge1211gen2 net/minecraftforge/event/AnvilUpdateEvent
    public AnvilUpdateEvent(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1, java.lang.String a2, long a3, net.minecraft.class_1657 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.AnvilUpdateEvent#<init>(Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;Ljava/lang/String;JLnet/minecraft/class_1657;)V");
    }
    public void setCost(long a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.AnvilUpdateEvent#setCost(J)V");
    }
    // endregion forge1211gen2
}
