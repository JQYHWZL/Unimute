package net.minecraftforge.common;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.class_1299;
import net.minecraft.class_5819;
import net.minecraft.class_6008;
import net.minecraft.class_6011;

/**
 * 地牢刷怪权重表（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.DungeonHooks}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…DungeonHooks'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：<b>全部实现</b>，没有抛异常的成员（只有一条校验用的 {@code IllegalArgumentException}，
 * 那是上游的既有行为，见下）。
 * <ul>
 *   <li>{@link #addDungeonMob} 的三段行为照字节码还原：权重 {@code <= 0} 抛
 *       {@code IllegalArgumentException("Rarity must be greater then zero")}（原文含拼写错误 {@code then}，
 *       是上游的字面量，不改）；同类型的旧条目先移除、权重**累加**到新权重上；最后加入新条目并返回累加后的权重。</li>
 *   <li>{@link #removeDungeonMob} 返回被移除条目的权重（{@code getWeight().asInt()}），不是「移除个数」——
 *       名字容易看错，字节码里返回的就是权重。</li>
 *   <li>{@link #getRandomDungeonMob} 走 {@code WeightedRandom.getRandomItem(random, dungeonMobs).orElseThrow()}
 *       再取 {@code type}。表为空时 {@code orElseThrow()} 抛 {@code NoSuchElementException}，与上游一致。</li>
 *   <li>成员名走 SRG→intermediary 两跳：{@code m_142631_}→{@code method_34979}（{@code WeightedEntry.getWeight()}）、
 *       {@code m_146281_}→{@code method_34976}（{@code Weight.asInt()}）、
 *       {@code m_216822_}→{@code method_34986}（{@code WeightedRandom.getRandomItem}）。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class DungeonHooks {

    private static ArrayList<DungeonMob> dungeonMobs = new ArrayList<>();

    public static float addDungeonMob(class_1299<?> type, int weight) {
        if (weight <= 0) {
            throw new IllegalArgumentException("Rarity must be greater then zero");
        }
        for (Iterator<DungeonMob> iterator = dungeonMobs.iterator(); iterator.hasNext(); ) {
            DungeonMob entry = iterator.next();
            if (type == entry.type) {
                iterator.remove();
                weight += entry.method_34979().method_34976();
                break;
            }
        }
        dungeonMobs.add(new DungeonMob(weight, type));
        return weight;
    }

    public static int removeDungeonMob(class_1299<?> type) {
        for (Iterator<DungeonMob> iterator = dungeonMobs.iterator(); iterator.hasNext(); ) {
            DungeonMob entry = iterator.next();
            if (type == entry.type) {
                dungeonMobs.remove(entry);
                return entry.method_34979().method_34976();
            }
        }
        return 0;
    }

    public static class_1299<?> getRandomDungeonMob(class_5819 random) {
        DungeonMob entry = class_6011.method_34986(random, dungeonMobs).orElseThrow();
        return entry.type;
    }

    public static class DungeonMob extends class_6008.class_6009 {

        public final class_1299<?> type;

        public DungeonMob(int weight, class_1299<?> type) {
            super(weight);
            this.type = type;
        }

        @Override
        public boolean equals(Object other) {
            if (other == this) {
                return true;
            }
            return other instanceof DungeonMob mob && mob.type == type;
        }
    }
}
