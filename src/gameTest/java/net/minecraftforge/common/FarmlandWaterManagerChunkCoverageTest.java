package net.minecraftforge.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.class_1923;
import net.minecraft.class_238;
import org.junit.jupiter.api.Test;

/**
 * D-25：{@code FarmlandWaterManager#addAABBTicket} 的坐标换算——**方块坐标 → 区块坐标**，且第二维取 Z。
 *
 * <h2>红在哪</h2>
 *
 * <p>此前把方块坐标当区块坐标用（缺 {@code >>4}），并且第二维取的是 {@code minY}（{@code field_1322}）
 * 而不是 {@code minZ}（{@code field_1324}）。后果是「农田保湿范围全错」：一个 15 格见方的水池会被当成
 * 15×15 个**区块**去申请票证，Z 方向还落在 Y 值上。
 *
 * <p>放在 {@code src/gameTest}：{@code class_238}/{@code class_1923} 是原版类型。
 */
class FarmlandWaterManagerChunkCoverageTest {

    @Test
    void chunkCoordinateIsFloorShiftedByFour() {
        assertEquals(0, FarmlandWaterManager.chunkCoordinate(0.0));
        assertEquals(0, FarmlandWaterManager.chunkCoordinate(15.9), "15.9 仍在区块 0");
        assertEquals(1, FarmlandWaterManager.chunkCoordinate(16.0));
        assertEquals(-1, FarmlandWaterManager.chunkCoordinate(-0.5), "负数按 floor 取整，不向零截断");
        assertEquals(-1, FarmlandWaterManager.chunkCoordinate(-1.0));
        assertEquals(-1, FarmlandWaterManager.chunkCoordinate(-16.0));
        assertEquals(-2, FarmlandWaterManager.chunkCoordinate(-16.1));
    }

    @Test
    void aabbCoversChunksByBlockCoordinatesNotRawValues() {
        // 方块坐标：x∈[0,16]、y∈[100,120]、z∈[32,48] → 区块 x∈{0,1}、z∈{2,3}
        class_238 box = new class_238(0.0D, 100.0D, 32.0D, 16.0D, 120.0D, 48.0D);
        List<class_1923> chunks = FarmlandWaterManager.chunksCovering(box);

        List<String> coordinates = chunks.stream().map(chunk -> chunk.field_9181 + "," + chunk.field_9180).toList();
        assertEquals(List.of("0,2", "0,3", "1,2", "1,3"), coordinates,
                "区块区间必须是 (x>>4 … z>>4)，且按 x 后 z 排：实际 " + coordinates);

        // 反向断言：把方块坐标原样当区块坐标（旧缺陷）会得到 0..16 × 32..48 这一大片；
        // 把 Z 取成 Y（旧缺陷）会得到 6..7 这一段。两者都必须不在结果里。
        assertFalse(coordinates.contains("0,6"), "Z 不许取 Y 值（旧缺陷）：" + coordinates);
        assertFalse(coordinates.contains("16,32"), "方块坐标不许直接当区块坐标（旧缺陷）：" + coordinates);
        assertEquals(4, chunks.size(), "四格区块，不是 17×17 个：" + chunks.size());
    }

    @Test
    void negativeSideOfTheWorldStillWorks() {
        class_238 box = new class_238(-1.0D, 0.0D, -1.0D, 1.0D, 10.0D, 1.0D);
        List<String> coordinates = FarmlandWaterManager.chunksCovering(box).stream()
                .map(chunk -> chunk.field_9181 + "," + chunk.field_9180)
                .toList();
        assertEquals(List.of("-1,-1", "-1,0", "0,-1", "0,0"), coordinates,
                "跨 0 的方块坐标要落在四个区块上（-1 与 0）：" + coordinates);
    }
}
