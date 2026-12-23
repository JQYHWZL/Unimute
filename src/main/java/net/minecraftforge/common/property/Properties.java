package net.minecraftforge.common.property;

import net.minecraft.class_2746;
import net.minecraft.class_3665;
import net.minecraftforge.client.model.data.ModelProperty;

/**
 * Forge 给方块状态加的通用属性（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.common.property.Properties}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…property/Properties'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：两个静态常量，<b>全部实现</b>。静态初始化照字节码还原：
 * {@code StaticProperty = BooleanProperty.create("static")}（SRG {@code m_61465_} → {@code class_2746.method_11825}）、
 * {@code AnimationProperty = new ModelProperty<>()}。
 *
 * <p><b>为什么这两个字段名首字母大写</b>：上游就是 {@code StaticProperty} / {@code AnimationProperty}，
 * 不是 {@code staticProperty}。模组按这个拼写读，改成驼峰会在运行期变成 {@code NoSuchFieldError}。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class Properties {

    public static final class_2746 StaticProperty = class_2746.method_11825("static");

    public static final ModelProperty<class_3665> AnimationProperty = new ModelProperty<>();
}
