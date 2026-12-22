package net.minecraftforge.event;

import java.util.List;
import net.minecraftforge.eventbus.api.Event;
import net.minecraft.class_3222;
import net.minecraft.class_3324;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 OnDatapackSyncEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class OnDatapackSyncEvent extends Event {
    private final class_3324 playerList;

    private final class_3222 player;

    public OnDatapackSyncEvent(class_3324 playerList, class_3222 player) {
        this.playerList = playerList;
        this.player = player;
    }

    public class_3324 getPlayerList() {
        return this.playerList;
    }

    public class_3222 getPlayer() {
        return this.player;
    }

    public List<class_3222> getPlayers() {
        return this.player == null ? this.playerList.method_14571() : List.of(this.player);
    }
}
