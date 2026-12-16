package net.neoforged.fml.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 模组主类注解（{@code net.neoforged.fml.common.Mod}）。
 *
 * <p><b>版本线</b>：{@code net.neoforged} 是 <b>1.21.1 线</b>的包名，<b>1.20.1 线不存在这个命名空间</b>——1.20.1 的 NeoForge 是 Forge 的软分叉，包名仍是 {@code net.minecraftforge}。真实源码树复算：{@code NeoForge@1.20.1} 826 个 java 里 {@code net/neoforged} 0 个、{@code FancyModLoader@1.20.1} 173 个里 0 个；对照 1.21.1 线同一仓库 1311/221 个全在该包下。判定与原文见 {@code tools/classgate/shims/neoforged/DECISIONS.tsv} 与同目录 {@code README.md}。
 *
 * <p>已实现：{@link #value()}。未实现：上游的嵌套注解（事件总线订阅者），用到时会拿到
 * {@code HOST_CLASS_ABSENT} 并点名类名。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Mod {

    /** 模组 id。 */
    String value();
}
