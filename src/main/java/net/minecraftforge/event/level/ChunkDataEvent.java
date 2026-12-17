package net.minecraftforge.event.level;

import net.minecraft.class_1936;
import net.minecraft.class_2487;
import net.minecraft.class_2791;
import net.minecraft.class_2806;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 ChunkDataEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ChunkDataEvent extends ChunkEvent
{
    private final class_2487 data;

    public ChunkDataEvent(class_2791 chunk, class_2487 data)
    {
        super(chunk);
        this.data = data;
    }

    public ChunkDataEvent(class_2791 chunk, class_1936 world, class_2487 data)
    {
        super(chunk, world);
        this.data = data;
    }

    public class_2487 getData()
    {
        return data;
    }

    public static class Load extends ChunkDataEvent
    {
        private class_2806.class_2808 status;

        public Load(class_2791 chunk, class_2487 data, class_2806.class_2808 status)
        {
            super(chunk, data);
            this.status = status;
        }

        public class_2806.class_2808 getStatus()
        {
            return this.status;
        }
    }

    public static class Save extends ChunkDataEvent
    {
        public Save(class_2791 chunk, class_1936 world, class_2487 data)
        {
            super(chunk, world, data);
        }
    }
}
