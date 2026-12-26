package net.neoforged.neoforge.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * NeoForge 1.21.1 的 {@code PrefixGameTestTemplate}：标在 {@code @GameTest} 方法或类上，
 * 决定模板名是否带所属类的简单名做前缀（默认 {@code true}）。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface PrefixGameTestTemplate {

    boolean value() default true;
}
