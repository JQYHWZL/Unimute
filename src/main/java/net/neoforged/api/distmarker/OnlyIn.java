package net.neoforged.api.distmarker;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * NeoForge 1.21.1 的 {@code net.neoforged.api.distmarker.OnlyIn}：事件类上标它表示只在一个逻辑侧存在。
 * 保留运行期可见（与 Forge 同名注解面一致），供模组反射读取。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.FIELD, ElementType.METHOD, ElementType.CONSTRUCTOR, ElementType.PACKAGE})
public @interface OnlyIn {

    Dist value();
}
