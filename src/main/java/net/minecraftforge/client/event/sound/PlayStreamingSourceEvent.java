package net.minecraftforge.client.event.sound;

import net.minecraft.class_1113;
import net.minecraft.class_1140;
import net.minecraft.class_4224;

/**
 * 「流式音源开播」事件（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.client.event.sound.PlayStreamingSourceEvent}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -s '…PlayStreamingSourceEvent'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：只有一个构造器，<b>全部实现</b>，没有额外成员——
 * 事件体（{@code sound} / {@code channel} / {@code name} 的取值）由父类
 * {@link SoundEvent.SoundSourceEvent} 提供，父类在树里已存在。
 * 参数类型：{@code class_1140}（SoundEngine）、{@code class_1113}（SoundInstance）、
 * {@code class_4224}（Channel），三者与父类构造器逐字对应。
 */
public class PlayStreamingSourceEvent extends SoundEvent.SoundSourceEvent {

    public PlayStreamingSourceEvent(class_1140 engine, class_1113 sound, class_4224 channel) {
        super(engine, sound, channel);
    }
}
