package net.minecraftforge.event.entity.player;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import net.minecraftforge.eventbus.api.Event;
import net.minecraft.class_2535;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 PlayerNegotiationEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class PlayerNegotiationEvent extends Event
{

    private final class_2535 connection;
    private final GameProfile profile;
    private final List<Future<Void>> futures;

    public PlayerNegotiationEvent(class_2535 connection, GameProfile profile, List<Future<Void>> futures)
    {
        this.connection = connection;
        this.profile = profile;
        this.futures = futures;
    }

    public void enqueueWork(Runnable runnable)
    {
        enqueueWork(CompletableFuture.runAsync(runnable));
    }

    public void enqueueWork(Future<Void> future)
    {
        futures.add(future);
    }

    public class_2535 getConnection()
    {
        return connection;
    }

    public GameProfile getProfile()
    {
        return profile;
    }
}
