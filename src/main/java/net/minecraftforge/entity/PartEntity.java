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
 * <h2>成员级面：已对齐（shape 对齐，行为见下表）</h2>
 *
 * <p>上游形态是 {@code abstract class PartEntity<T extends PartEntity<T>> extends Entity}，三个成员：
 *
 * <ul>
 *   <li>{@link #PartEntity(class_1297)}：<b>已实现</b>，与上游逐字同义——
 *       {@code super(parent.getType(), parent.level())} 之后记住父实体；父实体为 {@code null} 时立刻抛
 *       （上游同样会 NPE，这里给出可读的字段名）。</li>
 *   <li>{@link #getParent()}：<b>已实现</b>，返回构造时记下的父实体。</li>
 *   <li>{@link #method_18002()}（{@code getAddEntityPacket()}）：<b>签名对齐、方法体抛</b>。
 *       上游要新建一个「客户端生成包」，参数里带父实体 UUID 与部件索引；本仓没有核实到
 *       {@code class_2604} 那条带 {@code (Entity,int,UUID)} 的构造器（1.20.1 的 {@code class_2604} 只有
 *       {@code (Entity)}、{@code (Entity,int)}、{@code (Entity,int,BlockPos)} 三个短形制），猜一个会把包内容写错。</li>
 * </ul>
 *
 * <p>泛型参数按上游保留（{@code T extends PartEntity<T>}）：模组源码按 {@code PartEntity<MyDragon>} 书写，
 * 少掉类型参数会让它们的编译期视图对不上，而运行期 erasure 一致。
 *
 * @param <T> 自类型（上游同形）
 */
public abstract class PartEntity<T extends PartEntity<T>> extends class_1297 {

    private final class_1297 parent;

    /**
     * 上游：以父实体为模板建立这一部分。
     *
     * @param parent 父实体（不可为 null）
     */
    public PartEntity(class_1297 parent) {
        super(Objects.requireNonNull(parent, "parent").method_5864(), parent.method_37908());
        this.parent = parent;
    }

    /** 上游：本部分的父实体。 */
    public class_1297 getParent() {
        return parent;
    }

    /**
     * 上游：本部分对应的生成包（{@code getAddEntityPacket}）。
     *
     * @throws UnsupportedOperationException 恒抛：本仓没有核实到带父实体 UUID 的包构造器（见类注释）
     */
    public class_2596 method_18002() {
        throw new UnsupportedOperationException(
                "net.minecraftforge.entity.PartEntity#getAddEntityPacket: 上游要新建一个带父实体 UUID 与部件索引的"
                        + "客户端生成包，本仓视图里的 class_2604 只有 (Entity)/(Entity,int)/(Entity,int,BlockPos) 三个"
                        + "短形制，猜一个会把包内容写错");
    }
}
