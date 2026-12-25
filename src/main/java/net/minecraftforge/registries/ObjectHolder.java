package net.minecraftforge.registries;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 上游 {@code net.minecraftforge.registries.ObjectHolder}：把公共静态字段自动灌入注册表条目。
 *
 * <p>字段上写 {@code @ObjectHolder("modid:name")}，由 {@code ObjectHolderRegistry} 在注册表可用之后注入；
 * 上游还允许 {@link #registryName()} 指明从哪张表里取。两个成员与 {@code @Retention}/{@code @Target}
 * 照 47.4.28 universal jar 原文。
 */
@Deprecated(since = "1.21.4", forRemoval = true)
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface ObjectHolder {

    /** 从哪张注册表里取（写成 {@code namespace:path}）。 */
    String registryName();

    /** 要注入对象的注册名（写成 {@code namespace:path}）。 */
    String value();
}
