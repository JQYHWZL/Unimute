package net.minecraftforge.common;

import net.minecraft.class_1297;
import net.minecraft.class_1688;
import net.minecraft.class_238;

/**
 * 矿车碰撞处理器（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.IMinecartCollisionHandler}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -s '…IMinecartCollisionHandler'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：四个抽象成员，<b>全部声明</b>，没有需要抛异常的默认实现。
 * 模组 implements 它再注册到 Forge，由 Forge 在矿车碰撞时回调——所以这四条签名必须与上游逐字一致
 * （{@code AbstractMinecart} 是 {@code class_1688}）。
 */
public interface IMinecartCollisionHandler {

    void onEntityCollision(class_1688 cart, class_1297 entity);

    class_238 getCollisionBox(class_1688 cart, class_1297 entity);

    class_238 getMinecartCollisionBox(class_1688 cart);

    class_238 getBoundingBox(class_1688 cart);
}
