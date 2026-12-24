package net.minecraftforge.registries;

import net.minecraftforge.eventbus.api.Event;

/**
 * 注册表 id 重新映射事件（对标 Forge 1.20.1 / 47.4.28 {@code net.minecraftforge.registries.IdMappingEvent}）。
 *
 * <p>本文件只写上游嵌套 record {@code IdMappingEvent.IdRemapping}：一条 id 重映射（旧 id → 新 id），纯数据。
 * 外壳的事件构造器与 {@code getRemaps}/{@code getRegistries} 由生成器线补齐。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class IdMappingEvent extends Event {

    /** 上游 {@code IdMappingEvent.IdRemapping}（record）：注册项从 {@code currId} 改到 {@code newId}。 */
    public record IdRemapping(int currId, int newId) {
    }
}
