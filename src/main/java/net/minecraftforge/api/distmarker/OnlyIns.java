package net.minecraftforge.api.distmarker;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 上游 {@code net.minecraftforge.api.distmarker.OnlyIns}：可重复 {@link OnlyIn} 的容器注解。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD, ElementType.FIELD})
public @interface OnlyIns {
    OnlyIn[] value();
}
