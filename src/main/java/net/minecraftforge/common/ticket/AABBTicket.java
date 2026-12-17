package net.minecraftforge.common.ticket;

import net.minecraft.class_238;
import net.minecraft.class_243;

/**
 * 轴对齐盒票据（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.ticket.AABBTicket}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -s '…AABBTicket'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>成员面按上游字节对齐：{@code public final AABB axisAlignedBB}、构造器 {@code (AABB)}、
 *       {@code matches(Vec3)}，以及编译器为 {@code matches(T)} 生成的桥方法
 *       {@code matches(Object)}（上游字节里就是两条，这里靠泛型覆写自动产生，不手写）。</li>
 *   <li>{@code matches} 的判据就是「点在这个盒子里面」，走 {@code AABB.contains(x, y, z)}（intermediary {@code method_1008}）——
 *       与 {@code FarmlandWaterManager#addAABBTicket} 把盒子交给 {@code ChunkTicketManager} 的用途一致。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class AABBTicket extends SimpleTicket<class_243> {

    public final class_238 axisAlignedBB;

    public AABBTicket(class_238 axisAlignedBB) {
        this.axisAlignedBB = axisAlignedBB;
    }

    @Override
    public boolean matches(class_243 vec) {
        return axisAlignedBB.method_1008(vec.field_1352, vec.field_1351, vec.field_1350);
    }
}
