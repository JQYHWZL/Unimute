package net.minecraftforge.event.entity;

import java.util.Objects;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraft.class_1676;
import net.minecraft.class_239;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 ProjectileImpactEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
@Cancelable
public class ProjectileImpactEvent extends EntityEvent
{
    private final class_239 ray;
    private final class_1676 projectile;

    private ImpactResult result = ImpactResult.DEFAULT;

    public ProjectileImpactEvent(class_1676 projectile, class_239 ray)
    {
        super(projectile);
        this.ray = ray;
        this.projectile = projectile;
    }

    @Deprecated(forRemoval = true, since = "1.20.1")
    public void setCanceled(boolean cancel)
    {
        super.setCanceled(cancel);
    }

    public class_239 getRayTraceResult()
    {
        return ray;
    }

    public class_1676 getProjectile()
    {
        return projectile;
    }

    public void setImpactResult(ImpactResult newResult)
    {
        this.result = Objects.requireNonNull(newResult, "ImpactResult cannot be null");
    }

    public ImpactResult getImpactResult()
    {
        return result;
    }

    public enum ImpactResult
    {

        DEFAULT,

        SKIP_ENTITY,

        STOP_AT_CURRENT,

        STOP_AT_CURRENT_NO_DAMAGE
    }
}
