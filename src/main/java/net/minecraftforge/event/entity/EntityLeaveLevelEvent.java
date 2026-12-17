package net.minecraftforge.event.entity;

import java.util.Objects;
import net.minecraft.class_1297;
import net.minecraft.class_1937;

/**
 * 实体离开某个关卡（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.event.entity.EntityLeaveLevelEvent}）。
 *
 * <p>上游形状：构造器 {@code (Entity, Level)} 与 {@code getLevel(): Level}，没有额外字段。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class EntityLeaveLevelEvent extends EntityEvent {

    private final class_1937 level;

    public EntityLeaveLevelEvent(class_1297 entity, class_1937 level) {
        super(entity);
        this.level = Objects.requireNonNull(level, "level");
    }

    public class_1937 getLevel() {
        return level;
    }
}
