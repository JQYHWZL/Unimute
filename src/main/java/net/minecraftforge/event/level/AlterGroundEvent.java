package net.minecraftforge.event.level;

import net.minecraftforge.eventbus.api.Event;
import net.minecraft.class_2338;
import net.minecraft.class_2680;
import net.minecraft.class_3746;
import net.minecraft.class_5819;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 AlterGroundEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class AlterGroundEvent extends Event {
    private final class_3746 level;
    private final class_5819 random;
    private final class_2338 pos;
    private final class_2680 originalAltered;
    private class_2680 newAltered;

    public AlterGroundEvent(class_3746 level, class_5819 random, class_2338 pos, class_2680 altered) {
        super();
        this.level = level;
        this.random = random;
        this.pos = pos;
        this.originalAltered = altered;
        this.newAltered = altered;
    }

    public class_3746 getLevel() {
        return this.level;
    }

    public class_5819 getRandom() {
        return this.random;
    }

    public class_2338 getPos() {
        return this.pos;
    }

    public class_2680 getOriginalAlteredState() {
        return this.originalAltered;
    }

    public class_2680 getNewAlteredState() {
        return this.newAltered;
    }

    public void setNewAlteredState(class_2680 newAltered) {
        this.newAltered = newAltered;
    }
}
