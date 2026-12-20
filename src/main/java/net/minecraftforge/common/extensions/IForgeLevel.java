package net.minecraftforge.common.extensions;

import java.util.Collection;
import net.minecraftforge.entity.PartEntity;

/**
 * 上游 Forge 47.4.28 的 {@code IForgeLevel}。
 *
 * <h2>为什么这个类型必须存在</h2>
 *
 * <p>它被我们的**接口注入表**点名（{@code dev/unimute/host/forge-interface-injection.tsv}）。
 * 类型缺席时，模组字节在 link 期直接 {@code NoClassDefFoundError}。
 *
 * <h2>成员级面：已对齐（shape 对齐，行为见下表）</h2>
 *
 * <ul>
 *   <li>{@link #getMaxEntityRadius()} / {@link #increaseMaxEntityRadius(double)} 上游是 {@code abstract}：
 *       上游由 Forge 给 {@code Level} 打的补丁提供实现（一个实体半径字段 + 一个 setter）。这里同样声明成抽象
 *       成员——本仓没有给 {@code Level} 打这个补丁，所以调用方拿到的是 {@code AbstractMethodError}，
 *       而不是我们编出来的一个半径。要落地这一条，需要先给宿主 {@code Level} 加字段并接管它的实体遍历。</li>
 *   <li>{@link #getPartEntities()} 上游是 {@code default}，返回本维度全部 {@link PartEntity}；本仓没有
 *       PartEntity 的登记表（多部件实体的后续工作），抛 {@link UnsupportedOperationException}。</li>
 * </ul>
 */
public interface IForgeLevel {

    /** 上游：本维度允许的实体最大半径。 */
    double getMaxEntityRadius();

    /** 上游：把最大实体半径至少提到 {@code value}，返回实际生效值。 */
    double increaseMaxEntityRadius(double value);

    /** 上游：本维度全部多部件实体。 */
    default Collection<PartEntity> getPartEntities() {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeLevel#getPartEntities: 上游返回本维度登记过的 "
                        + "PartEntity 集合（Forge 在 CollisionGetter 扩展路径上维护），本仓还没有这张登记表");
    }
}
