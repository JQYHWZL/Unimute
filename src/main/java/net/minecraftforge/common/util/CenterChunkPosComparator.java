package net.minecraftforge.common.util;

import java.util.Comparator;
import net.minecraft.class_1923;
import net.minecraft.class_3222;

/**
 * 按「到玩家所在区块的距离」排序区块坐标（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28}
 * 里同名类；{@code javap -p -c} 逐条对齐）。
 *
 * <p><b>已实现</b>：构造器（玩家坐标右移 4 位得到所在区块，与上游 {@code (int) x >> 4} 同形）、
 * {@link #compare(class_1923, class_1923)} 的全部三条判据：
 * <ol>
 *   <li>同一个区块 → 0；</li>
 *   <li>距离平方差 {@code (d1x - d2x)(d1x + d2x) + (d1z - d2z)(d1z + d2z)} 非零就返回它；</li>
 *   <li>相等距离时按上游的象限序打破平手：{@code d1x < 0} 时 {@code d2x < 0 ? d2z - d1z : -1}，
 *       {@code d2x < 0} 时 {@code 1}，否则 {@code d1z - d2z}。</li>
 * </ol>
 *
 * <p><b>未实现</b>：无。
 *
 * <p>为什么要照抄第三个判据：它决定「距离相等的一圈区块里先生成哪个」。少了它，比较器不再是
 * 全序（不同区块返回 0 会让 {@code TreeSet}/{@code sort} 认为两者相等），上游的生成顺序也就变了。
 */
public class CenterChunkPosComparator implements Comparator<class_1923> {

    private int x;

    private int z;

    public CenterChunkPosComparator(class_3222 player) {
        this.x = (int) player.method_23317() >> 4;
        this.z = (int) player.method_23321() >> 4;
    }

    @Override
    public int compare(class_1923 a, class_1923 b) {
        if (a.equals(b)) {
            return 0;
        }
        int ax = a.field_9181 - x;
        int az = a.field_9180 - z;
        int bx = b.field_9181 - x;
        int bz = b.field_9180 - z;
        int distance = (ax - bx) * (ax + bx) + (az - bz) * (az + bz);
        if (distance != 0) {
            return distance;
        }
        if (ax < 0) {
            return bx < 0 ? bz - az : -1;
        }
        if (bx < 0) {
            return 1;
        }
        return az - bz;
    }
}
