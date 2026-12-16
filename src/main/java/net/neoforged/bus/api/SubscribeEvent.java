package net.neoforged.bus.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 事件监听注解（{@code net.neoforged.bus.api.SubscribeEvent}）。
 *
 * <p><b>版本线</b>：{@code net.neoforged} 是 <b>1.21.1 线</b>的包名，<b>1.20.1 线不存在这个命名空间</b>——1.20.1 的 NeoForge 是 Forge 的软分叉，包名仍是 {@code net.minecraftforge}。真实源码树复算：{@code NeoForge@1.20.1} 826 个 java 里 {@code net/neoforged} 0 个、{@code FancyModLoader@1.20.1} 173 个里 0 个；对照 1.21.1 线同一仓库 1311/221 个全在该包下。判定与原文见 {@code tools/classgate/shims/neoforged/DECISIONS.tsv} 与同目录 {@code README.md}。
 *
 * <p>默认值与上游一致，保留到运行期供扫描器读。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface SubscribeEvent {

    /** 投递顺序权重。 */
    EventPriority priority() default EventPriority.NORMAL;

    /** 事件已被取消时是否仍投递。 */
    boolean receiveCanceled() default false;
}
