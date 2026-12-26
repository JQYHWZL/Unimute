package net.neoforged.bus.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 订阅者方法注解（NeoForge 1.21.1 {@code net.neoforged.bus.api.SubscribeEvent}）。
 *
 * <p>宿主派发机按注解全名认它，读 {@code priority}（枚举）与 {@code receiveCanceled}（一个 l）。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface SubscribeEvent {

    EventPriority priority() default EventPriority.NORMAL;

    boolean receiveCanceled() default false;
}
