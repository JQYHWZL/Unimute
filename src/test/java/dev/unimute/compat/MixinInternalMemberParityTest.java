package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.refmap.IMixinContext;

/**
 * 成员级对齐：模组按上游 {@code javap} 写下的调用，在我们这里必须**逐条能链接**。
 *
 * <p>判据是「声明的成员集与上游同名同描述符」，不是「有没有这个类」——真机事故里
 * {@code IMixinInfo#getClassBytes()} 这类成员缺一条就是链接期 {@code NoSuchMethodError}，
 * 而类一直都在。
 */
class MixinInternalMemberParityTest {

    @Test
    void imixinInfoDeclaresEveryUpstreamMember() {
        assertEquals(Set.of("getConfig", "getName", "getClassName", "getClassRef", "getClassBytes",
                        "isDetachedSuper", "getClassNode", "getTargetClasses", "getPriority", "getPhase"),
                names(IMixinInfo.class),
                "IMixinInfo 上游 10 条成员，缺一条模组就链接不上");
        assertTrue(hasMethod(IMixinInfo.class, "getClassNode", int.class), "getClassNode(int) 是带读法位的那一条");
        assertEquals(byte[].class, returnType(IMixinInfo.class, "getClassBytes"));
    }

    @Test
    void imixinContextDeclaresTheUpstreamMembersWeCanHonour() {
        Set<String> declared = names(IMixinContext.class);
        assertTrue(declared.containsAll(Set.of("getMixin", "getExtensions", "getClassName", "getClassRef",
                        "getTargetClassRef", "getReferenceMapper", "getPriority")),
                "上游这七条缺一条模组就在链接期失败，实际 " + declared);
        assertEquals("org.spongepowered.asm.mixin.transformer.ext.Extensions",
                returnType(IMixinContext.class, "getExtensions").getName(),
                "getExtensions 的返回类型必须是上游那张登记表（不是 Object，也不是我们自己的类）");
    }

    @Test
    void callInfoClassNameFollowsTheReturnType() {
        assertEquals(CallbackInfo.class.getName().replace('.', '/'), CallbackInfo.getCallInfoClassName(Type.VOID_TYPE),
                "返回 void 的注入点用 CallbackInfo（上游答的是内部名）");
        assertEquals(CallbackInfoReturnable.class.getName().replace('.', '/'),
                CallbackInfo.getCallInfoClassName(Type.INT_TYPE),
                "有返回值的注入点用 CallbackInfoReturnable");
    }

    private static Set<String> names(Class<?> type) {
        Set<String> names = new TreeSet<>();
        for (Method method : type.getDeclaredMethods()) {
            if (!method.isSynthetic()) {
                names.add(method.getName());
            }
        }
        return names;
    }

    private static boolean hasMethod(Class<?> type, String name, Class<?>... parameters) {
        try {
            type.getDeclaredMethod(name, parameters);
            return true;
        } catch (NoSuchMethodException absent) {
            return false;
        }
    }

    private static Class<?> returnType(Class<?> type, String name) {
        for (Method method : type.getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == 0) {
                return method.getReturnType();
            }
        }
        throw new AssertionError(type.getName() + " 没有无参的 " + name);
    }
}
