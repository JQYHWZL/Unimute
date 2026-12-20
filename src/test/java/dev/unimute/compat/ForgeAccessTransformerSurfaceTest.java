package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraftforge.accesstransformer.AccessTransformer;
import net.minecraftforge.accesstransformer.AccessTransformerEngine;
import net.minecraftforge.accesstransformer.Target;
import net.minecraftforge.accesstransformer.TargetType;
import net.minecraftforge.accesstransformer.parser.AccessTransformerList;
import net.minecraftforge.eventbus.ListenerList;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventListenerHelper;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventListener;
import net.minecraftforge.logging.CrashReportAnalyser;
import org.junit.jupiter.api.Test;

/**
 * forge 垫片面批次 5a（`accesstransformer` 5 + `eventbus` 2 + `gametest` 2 + `logging` 2）。
 *
 * <h2>语料证据（真实调用只有三条）</h2>
 *
 * <pre>
 * Fieldref  AccessTransformerEngine.INSTANCE
 * Methodref Target.getASMType()Lorg/objectweb/asm/Type;
 * Methodref parser/AccessTransformerList."&lt;init&gt;"()V
 * </pre>
 *
 * <p>其余是类型引用。本类钉住「实现了的那部分语义」，并把「没实现的成员不存在」也钉住——
 * 空实现比缺席更坏，所以 `AccessTransformerEngine#transform` 抛的是我们自己的异常。
 */
class ForgeAccessTransformerSurfaceTest {

    @Test
    void targetParsesTheThreeAtShapesAndRejectsTheRest() {
        Target classTarget = Target.parse("net.minecraft.world.item.Item");
        assertEquals(TargetType.CLASS, classTarget.getType());
        assertEquals("net.minecraft.world.item.Item", classTarget.getClassName());
        assertEquals("Lnet/minecraft/world/item/Item;", classTarget.getASMType().getDescriptor(),
                "getASMType 是语料真实调用的那一条");

        Target fieldTarget = Target.parse("net.minecraft.world.item.Item/stackSize");
        assertEquals(TargetType.FIELD, fieldTarget.getType());
        assertEquals("stackSize", fieldTarget.targetName());

        Target methodTarget = Target.parse("net.minecraft.world.level.Level/getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;");
        assertEquals(TargetType.METHOD, methodTarget.getType());
        assertEquals("getBlockState", methodTarget.targetName());
        assertTrue(methodTarget.getDescriptor().startsWith("(Lnet/minecraft/core/BlockPos;)"));

        assertThrows(IllegalArgumentException.class, () -> Target.parse("   "),
                "空目标当场拒：空行会让引擎多一条什么都不做的规则");
        assertThrows(IllegalArgumentException.class, () -> Target.parse("net.minecraft.world.item.Item/"),
                "斜杠后没有成员名是写法错误，不猜成类级放宽");
    }

    @Test
    void accessTransformerMergesAccessAndFinalBitsLikeUpstream() {
        Target target = Target.parse("net.minecraft.world.item.Item/stackSize");
        AccessTransformer rule = new AccessTransformer(target, AccessTransformer.Modifier.PUBLIC,
                AccessTransformer.FinalState.REMOVEFINAL, "accesstransformer.cfg", 12);

        assertTrue(rule.isValid());
        assertEquals(java.util.List.of("accesstransformer.cfg:12"), rule.getOrigins(),
                "origins 是可追溯字段：哪份文件的哪一行");
        assertSame(target, rule.getTarget());

        int access = 0x0002;
        assertTrue((AccessTransformer.Modifier.PUBLIC.mergeWith(access) & 0x0001) != 0, "PUBLIC 把 ACC_PUBLIC 打开");
        assertTrue((AccessTransformer.FinalState.MAKEFINAL.mergeWith(access) & 0x0010) != 0, "MAKEFINAL 打开 ACC_FINAL");
        assertTrue((AccessTransformer.FinalState.REMOVEFINAL.mergeWith(access | 0x0010) & 0x0010) == 0,
                "REMOVEFINAL 关掉 ACC_FINAL");

        AccessTransformer defaultedClass = new AccessTransformer(Target.parse("a.B"),
                AccessTransformer.Modifier.DEFAULT, AccessTransformer.FinalState.LEAVE, "x.cfg", 1);
        assertFalse(defaultedClass.isValid(), "类级 DEFAULT 放宽没有意义，上游同样记无效");
    }

    @Test
    void engineSingletonExistsAndRefusesToTransformInsteadOfPretending() {
        assertSame(AccessTransformerEngine.INSTANCE, AccessTransformerEngine.valueOf("INSTANCE"));
        assertFalse(AccessTransformerEngine.INSTANCE.handlesClass(org.objectweb.asm.Type.getObjectType("a/B")),
                "没有规则时答 false（真判据，不是常量）");

        UnsupportedOperationException refused = assertThrows(UnsupportedOperationException.class,
                () -> AccessTransformerEngine.INSTANCE.transform(new org.objectweb.asm.tree.ClassNode(),
                        org.objectweb.asm.Type.getObjectType("a/B")));
        assertTrue(refused.getMessage().contains("AccessTransformers"),
                "异常文本要指到真正的落地处：" + refused.getMessage());
    }

    @Test
    void accessTransformerListStartsEmptyAndRegistersRules() {
        AccessTransformerList list = new AccessTransformerList();
        assertTrue(list.getAccessTransformers().isEmpty(), "新建的表是空的——空表是事实");
        assertFalse(list.containsClassTarget(org.objectweb.asm.Type.getObjectType("a/B")));

        list.register(new AccessTransformer(Target.parse("a/B/name"),
                AccessTransformer.Modifier.PUBLIC, AccessTransformer.FinalState.LEAVE, "x.cfg", 3));
        assertTrue(list.containsClassTarget(org.objectweb.asm.Type.getObjectType("a/B")));
        assertEquals(1, list.getTransformersForTarget(org.objectweb.asm.Type.getObjectType("a/B")).size());
    }

    @Test
    void listenerListKeepsPriorityOrder() {
        ListenerList list = new ListenerList();
        IEventListener lowest = event -> {};
        IEventListener highest = event -> {};
        list.register(7, EventPriority.LOWEST, lowest);
        list.register(7, EventPriority.HIGHEST, highest);

        IEventListener[] flat = list.getListeners(7);
        assertEquals(2, flat.length);
        assertSame(highest, flat[0], "HIGHEST 排在最前（派发顺序）");
        assertSame(lowest, flat[1]);

        list.unregister(7, highest);
        assertEquals(1, list.getListeners(7).length, "unregister 只摘一次");
        ListenerList.unregisterAll(7, lowest);
        assertEquals(0, list.getListeners(7).length);

        ListenerList.ListenerListInst inst = (ListenerList.ListenerListInst)
                protectedCall(list, "getInstance", new Class<?>[] {int.class}, 9);
        assertInstanceOf(ListenerList.ListenerListInst.class, inst);
    }

    @Test
    void eventListenerHelperCachesPerClassAndReadsCancelable() {
        assertSame(EventListenerHelper.getListenerList(CancelableEvent.class),
                EventListenerHelper.getListenerList(CancelableEvent.class),
                "同一个事件类拿回同一张表");
        assertTrue(EventListenerHelper.isCancelable(CancelableEvent.class), "@Cancelable 的事件才可取消");
        assertFalse(EventListenerHelper.isCancelable(PlainEvent.class), "没有注解就不是");
    }

    @Test
    void crashReportAnalyserNamesTheFramePackageHeuristically() {
        StackTraceElement[] frames = {
            new StackTraceElement("java.lang.Thread", "run", "Thread.java", 1),
            new StackTraceElement("com.example.mod.Broken", "tick", "Broken.java", 10),
        };
        String text = CrashReportAnalyser.appendSuspectedMods(new IllegalStateException("boom"), frames);
        assertTrue(text.contains("com"), "可疑包按帧前缀列出：" + text);
        assertFalse(text.contains("	java.lang ("), "JDK 帧不算嫌疑（只检查嫌疑栏，根因行会带 java.lang 的类名）");
        assertEquals("", CrashReportAnalyser.appendSuspectedMods(null, new StackTraceElement[0]),
                "没有帧就是空串，不编一行");
    }

    @Cancelable
    static final class CancelableEvent extends Event {
    }

    static final class PlainEvent extends Event {
    }

    /** 上游把这个成员定成 `protected`，测试包不同 → 按上游形态只能用反射碰它（也顺带证明它确实不是 public）。 */
    private static Object protectedCall(Object target, String name, Class<?>[] types, Object... args) {
        try {
            java.lang.reflect.Method method = target.getClass().getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (ReflectiveOperationException unreachable) {
            throw new IllegalStateException(name + " 反射调用失败", unreachable);
        }
    }
}
