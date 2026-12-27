package net.minecraftforge.eventbus;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IGenericEvent;
import net.minecraftforge.eventbus.api.IEventListener;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.internal.InternalUtils;

/**
 * {@code @SubscribeEvent} 方法的事件监听包装（对标 {@code net.minecraftforge:eventbus:6.2.33} 里同名类，
 * 按反编译源对齐）：{@link #of} 在事件类型可能被取消时用完整实现，否则用一枚只转发
 * {@code handler.invoke} 的匿名子类（{@code ASMEventHandler$1}）。
 */
public class ASMEventHandler implements IEventListener {
    protected final IEventListener handler;
    private final SubscribeEvent subInfo;
    private final String readable;
    private final java.lang.reflect.Type filter;

    @Deprecated
    public ASMEventHandler(IEventListenerFactory factory, Object target, Method method, boolean isGeneric)
            throws IllegalAccessException, InstantiationException, NoSuchMethodException, InvocationTargetException,
            ClassNotFoundException {
        this(factory, target, method, isGeneric, method.getAnnotation(SubscribeEvent.class));
    }

    private ASMEventHandler(IEventListenerFactory factory, Object target, Method method, boolean isGeneric,
            SubscribeEvent subInfo)
            throws IllegalAccessException, InstantiationException, NoSuchMethodException, InvocationTargetException,
            ClassNotFoundException {
        java.lang.reflect.Type type;
        this.handler = factory.create(method, target);
        this.subInfo = subInfo;
        this.readable = "ASM: " + target + " " + method.getName()
                + org.objectweb.asm.Type.getMethodDescriptor(method);
        java.lang.reflect.Type filter = null;
        if (isGeneric && (type = method.getGenericParameterTypes()[0]) instanceof ParameterizedType) {
            filter = ((ParameterizedType) type).getActualTypeArguments()[0];
            if (filter instanceof ParameterizedType) {
                filter = ((ParameterizedType) filter).getRawType();
            } else {
                java.lang.reflect.Type type2 = filter;
                if (type2 instanceof WildcardType wfilter
                        && wfilter.getUpperBounds().length == 1
                        && wfilter.getUpperBounds()[0] == Object.class
                        && wfilter.getLowerBounds().length == 0) {
                    filter = null;
                }
            }
        }
        this.filter = filter;
    }

    @Override
    public void invoke(Event event) {
        if (!(event.isCanceled() && !this.subInfo.receiveCanceled()
                || this.filter != null && this.filter != ((IGenericEvent) event).getGenericType())) {
            this.handler.invoke(event);
        }
    }

    public EventPriority getPriority() {
        return this.subInfo.priority();
    }

    public String toString() {
        return this.readable;
    }

    public static ASMEventHandler of(IEventListenerFactory factory, Object target, Method method, boolean isGeneric)
            throws IllegalAccessException, InstantiationException, NoSuchMethodException, InvocationTargetException,
            ClassNotFoundException {
        SubscribeEvent subInfo = method.getAnnotation(SubscribeEvent.class);
        assert subInfo != null;
        Class<?> eventType = method.getParameterTypes()[0];
        if (InternalUtils.couldBeCancelled(eventType, isGeneric)) {
            return new ASMEventHandler(factory, target, method, isGeneric, subInfo);
        }
        return new ASMEventHandler(factory, target, method, false, subInfo) {
            @Override
            public void invoke(Event event) {
                this.handler.invoke(event);
            }
        };
    }
}
