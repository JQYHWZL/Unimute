package net.minecraftforge.event.entity.player;

import net.minecraft.class_1268;
import net.minecraft.class_1657;
import net.minecraft.class_1799;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 PlayerDestroyItemEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class PlayerDestroyItemEvent extends PlayerEvent
{
    private final class_1799 original;
    private final class_1268 hand;
    public PlayerDestroyItemEvent(class_1657 player, class_1799 original, class_1268 hand)
    {
        super(player);
        this.original = original;
        this.hand = hand;
    }

    public class_1799 getOriginal() { return this.original; }
    public class_1268 getHand() { return this.hand; }

    // region forge1211gen net/minecraftforge/event/entity/player/PlayerDestroyItemEvent
    public net.minecraft.class_1304 getSlot() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.entity.player.PlayerDestroyItemEvent#getSlot()Lnet/minecraft/class_1304;");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/event/entity/player/PlayerDestroyItemEvent
    public PlayerDestroyItemEvent(net.minecraft.class_1657 a0, net.minecraft.class_1799 a1, net.minecraft.class_1304 a2) {
        super(null);
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.entity.player.PlayerDestroyItemEvent#<init>(Lnet/minecraft/class_1657;Lnet/minecraft/class_1799;Lnet/minecraft/class_1304;)V");
    }
    // endregion forge1211gen2
}
