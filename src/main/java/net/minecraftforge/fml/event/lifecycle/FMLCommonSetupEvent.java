package net.minecraftforge.fml.event.lifecycle;

import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModLoadingStage;

/**
 * 通用初始化阶段（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent}）。
 *
 * <p>模组用它做与侧别无关的一次性注册：{@code event.enqueueWork(() -> …)}。上游只有构造器
 * {@code (ModContainer, ModLoadingStage)} 与 inherits 的 {@code enqueueWork} 两个重载，
 * 所以这里也只声明构造器——{@code enqueueWork} 的行为与差异写在父类 {@link ParallelDispatchEvent} 上，
 * 不在这里再写一份。
 *
 * <p><b>与模组的优先级</b>：本类是我们<b>主路径上的实现</b>——我们自己的宿主代码会直接调用它；
 * 模组若自带同名类，那一份仍可覆盖（一个名字一个定义者），但本类不是兜底。
 */
public class FMLCommonSetupEvent extends ParallelDispatchEvent {

    public FMLCommonSetupEvent(ModContainer container, ModLoadingStage stage) {
        super(container, stage);
    }
}
