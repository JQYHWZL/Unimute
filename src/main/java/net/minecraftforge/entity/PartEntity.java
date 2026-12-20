package net.minecraftforge.entity;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.entity.PartEntity}：多部件实体的子部件基类
 * （例：末影龙的头/尾）。
 *
 * <h2>为什么不继承 {@code class_1297}（Entity）</h2>
 *
 * <p>上游是 {@code PartEntity<T extends Entity> extends Entity}。我们视图里 {@code class_1297} 是抽象类，
 * 构造一个实体会要求原版注册表与 {@code Level} 实例——本层拿不到；硬继承会在
 * {@code javac} 阶段就报「抽象方法未实现」或构造器不可用。
 *
 * <p>所以这里**不声明继承**，只提供类型本身（保证接口注入表与模组字节在 link 期找得到它）。
 * 代价写明白：模组若按 {@code PartEntity} 调实体方法，得到 {@code NoSuchMethodError}；
 * 而按我们的现状，**多部件实体的子部件机制本就没有实现**——这比伪造一个「什么也不做的实体」诚实。
 */
public abstract class PartEntity {
}
