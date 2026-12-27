package net.minecraftforge.entity;

import java.util.Objects;
import net.minecraft.class_1297;
import net.minecraft.class_2596;

/**
 * 上游 Forge 47.4.28 的 {@code PartEntity}：多部件实体（龙、触手一类）的「一部分」。
 *
 * <h2>为什么这个类型必须存在</h2>
 *
 * <p>它被我们的**接口注入表**点名（{@code dev/unimute/host/forge-interface-injection.tsv}）。
 * 类型缺席时，模组字节在 link 期直接 {@code NoClassDefFoundError}。
 *
 * <h2>成员级面：按上游字节逐条对齐</h2>
 *
 * <p>形态取自 {@code javap -cp forge-1.20.1-47.4.28-universal.jar net.minecraftforge.entity.PartEntity}：
 * {@code abstract class PartEntity<T extends Entity> extends Entity}，三个成员——构造器、{@code T getParent()}、
 * {@code Packet<ClientGamePacketListener> getAddEntityPacket()}（intermediary 名 {@code method_18002}）。泛型边界
 * 必须是「{@code T extends Entity}」，不是自类型（上游就是前者；写成自类型会让模组的
 * {@code PartEntity<MyDragon> extends PartEntity<MyDragon>} 编译不过）。
 *
 * <ul>
 *   <li>{@link #PartEntity(class_1297)}：<b>已实现</b>，与上游字节逐字同义——
 *       {@code super(parent.getType(), parent.level())} 之后把 {@code parent} 存进字段；上游方法体就是这三步。</li>
 *   <li>{@link #getParent()}：<b>已实现</b>，返回存下的父实体（上游字段类型是 {@code Entity}，返回类型是 {@code T}）。</li>
 *   <li>{@link #method_18002()}：<b>与上游同结局</b>——上游这条本身抛 {@code UnsupportedOperationException}
 *       （{@code javap -c}：{@code new UnsupportedOperationException; athrow}，且不带消息）。这里抛出带消息的同一种
 *       异常，消息点名它为什么没有实现，便于日志读。上游在 47.4.28 里本来就要求子类自己覆盖它。</li>
 * </ul>
 *
 * @param <T> 父实体类型（上游同形：{@code T extends Entity}）
 */
public abstract class PartEntity<T extends class_1297> extends class_1297 {

    private final class_1297 parent;

    /**
     * 上游：以父实体为模板建立这一部分。
     *
     * @param parent 父实体（不可为 null）
     */
    public PartEntity(T parent) {
        super(Objects.requireNonNull(parent, "parent").method_5864(), parent.method_37908());
        this.parent = parent;
    }

    /** 上游：本部分的父实体。 */
    @SuppressWarnings("unchecked")
    public T getParent() {
        return (T) parent;
    }

    /**
     * 上游：本部分对应的生成包（{@code getAddEntityPacket}）。
     *
     * @throws UnsupportedOperationException 与上游同结局：上游这个方法体本身就是抛（见类注释）
     */
    public class_2596 method_18002() {
        throw new UnsupportedOperationException(
                "net.minecraftforge.entity.PartEntity#getAddEntityPacket: 上游 47.4.28 的实现本身就是抛 "
                        + "UnsupportedOperationException（子类必须覆盖它给出自己的生成包），本仓保持同一结局并带上这句说明");
    }
    // region forge1211gen net/minecraftforge/entity/PartEntity
    public net.minecraft.class_2596 getAddEntityPacket(net.minecraft.class_3231 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.entity.PartEntity#getAddEntityPacket(Lnet/minecraft/class_3231;)Lnet/minecraft/class_2596;");
    }
    // endregion forge1211gen
}
