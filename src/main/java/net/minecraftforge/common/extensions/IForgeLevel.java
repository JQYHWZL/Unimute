package net.minecraftforge.common.extensions;

import java.util.Collection;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.entity.PartEntity;

/**
 * 上游 Forge 47.4.28 的 {@code IForgeLevel}。
 *
 * <h2>为什么这个类型必须存在</h2>
 *
 * <p>它被我们的**接口注入表**点名（{@code dev/unimute/host/forge-interface-injection.tsv}）。
 * 类型缺席时，模组字节在 link 期直接 {@code NoClassDefFoundError}。上游还
 * {@code extends ICapabilityProvider}，这里一并接上——模组会拿维度这一层挂 capability。
 *
 * <h2>成员级面：按上游字节逐条对齐</h2>
 *
 * <ul>
 *   <li>{@link #getMaxEntityRadius()} / {@link #increaseMaxEntityRadius(double)} 上游是 {@code abstract}：
 *       上游由 Forge 给 {@code Level} 打的补丁提供实现（一个实体半径字段 + 一个 setter）。这里同样声明成抽象
 *       成员——本仓没有给 {@code Level} 打这个补丁，调用方拿到的是 {@code AbstractMethodError}，而不是我们编出来的
 *       一个半径。</li>
 *   <li>{@link #getPartEntities()} 上游是 {@code default}，返回本维度全部 {@link PartEntity}（{@code Collection<PartEntity<?>>}）；
 *       本仓没有多部件实体的登记表，抛 {@link UnsupportedOperationException}。</li>
 * </ul>
 */
public interface IForgeLevel extends ICapabilityProvider {

    /**
     * 上游：本维度允许的实体最大半径。上游实现在补丁后的 {@code Level} 上（字段 {@code maxEntityRadius}，
     * 构造器初值 {@code 2.0d}）。本宿主没有那个字段，按实例身份记在状态表里，初值取上游构造器那一份。
     */
    default double getMaxEntityRadius() {
        return dev.unimute.host.patch.ForgeInterfaceState.getDouble(this, "level.maxEntityRadius", 2.0d);
    }

    /** 上游：把最大实体半径至少提到 {@code value}，返回实际生效值（只增不减）。 */
    default double increaseMaxEntityRadius(double value) {
        if (value > getMaxEntityRadius()) {
            dev.unimute.host.patch.ForgeInterfaceState.set(this, "level.maxEntityRadius", value);
        }
        return getMaxEntityRadius();
    }

    /** 上游：本维度全部多部件实体。 */
    default Collection<PartEntity<?>> getPartEntities() {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeLevel#getPartEntities: 上游返回本维度登记过的 "
                        + "PartEntity 集合（Forge 在碰撞查询路径上维护），本仓还没有这张登记表");
    }
}
