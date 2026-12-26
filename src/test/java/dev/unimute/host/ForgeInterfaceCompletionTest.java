package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.eventbus.internal.Cache;
import net.minecraftforge.fml.IModLoadingState;
import net.minecraftforge.fml.IModStateTransition;
import net.minecraftforge.fml.ThreadSelector;
import net.minecraftforge.fml.loading.progress.ProgressMeter;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.forgespi.locating.ForgeFeature;
import org.junit.jupiter.api.Test;

/**
 * 本轮补全的接口 default / 契约签名真实测试：全部只依赖纯 JDK / 枚举 / 接口签名，
 * 不触发任何 Minecraft 类（如 Entity）的 Bootstrap {@code <clinit>}。
 */
class ForgeInterfaceCompletionTest {

    @Test
    void dependencySideIsContainedMatchesUpstreamBytecodeBranches() {
        assertTrue(IModInfo.DependencySide.CLIENT.isContained(Dist.CLIENT));
        assertFalse(IModInfo.DependencySide.CLIENT.isContained(Dist.DEDICATED_SERVER));
        assertFalse(IModInfo.DependencySide.CLIENT.isContained(null));
        assertTrue(IModInfo.DependencySide.SERVER.isContained(Dist.DEDICATED_SERVER),
                "javap 核实上游 SERVER 枚举构造参数是 Dist.DEDICATED_SERVER");
        assertFalse(IModInfo.DependencySide.SERVER.isContained(Dist.CLIENT));
        assertTrue(IModInfo.DependencySide.BOTH.isContained(Dist.CLIENT));
        assertTrue(IModInfo.DependencySide.BOTH.isContained(Dist.DEDICATED_SERVER));
        assertTrue(IModInfo.DependencySide.BOTH.isContained(null), "上游 BOTH 短路：入参 null 也返回 true");
    }

    @OnlyIn(Dist.CLIENT)
    private static final class SampleOnlyIn {
    }

    @Test
    void onlyInInterfaceAttributeDefaultsToObjectClassAndAnnotationWorks() throws Exception {
        Method m = OnlyIn.class.getMethod("_interface");
        assertEquals(java.lang.Class.class, m.getReturnType());
        assertEquals(Object.class, m.getDefaultValue(), "mergetool javap -v AnnotationDefault 为 Ljava/lang/Object;");

        OnlyIn ann = SampleOnlyIn.class.getAnnotation(OnlyIn.class);
        assertNotNull(ann);
        assertEquals(Dist.CLIENT, ann.value());
        assertEquals(Object.class, ann._interface());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void cacheTwoArgComputeIfAbsentDelegatesToThreeArgWithIdentityFunction() {
        AtomicInteger calls = new AtomicInteger();
        Object[] captured = new Object[3];
        Object sentinel = new Object();
        Cache cache = new Cache() {
            @Override
            public Object computeIfAbsent(Object key, Function mapping, Function extra) {
                calls.incrementAndGet();
                captured[0] = key;
                captured[1] = mapping;
                captured[2] = extra;
                return sentinel;
            }

            @Override
            public Object get(Object key) {
                return null;
            }
        };
        Object key = "k";
        Function<Object, Object> mapping = k -> "mapped";
        Object result = cache.computeIfAbsent(key, mapping);
        assertSame(sentinel, result);
        assertEquals(1, calls.get());
        assertSame(key, captured[0]);
        assertSame(mapping, captured[1]);
        assertNotNull(captured[2]);
        assertEquals("abc", ((Function<Object, Object>) captured[2]).apply("abc"), "第三参应为 Function.identity()");
    }

    private static final class SampleFeatureTest implements ForgeFeature.IFeatureTest {
        final AtomicInteger convertCalls = new AtomicInteger();
        final AtomicInteger testCalls = new AtomicInteger();
        boolean testReturn = true;

        @Override
        public Object convertFromString(String s) {
            convertCalls.incrementAndGet();
            return s;
        }

        @Override
        public String featureValue() {
            return "sample";
        }

        @Override
        public IModInfo.DependencySide applicableSides() {
            return IModInfo.DependencySide.SERVER;
        }

        @Override
        public boolean test(Object o) {
            testCalls.incrementAndGet();
            return testReturn;
        }
    }

    @Test
    void featureTestSideWithStringShortCircuitsWhenSideNotApplicable() {
        SampleFeatureTest p = new SampleFeatureTest();
        p.testReturn = false;
        assertTrue(p.testSideWithString(Dist.CLIENT, "ignored"),
                "applicableSides=SERVER 传入 CLIENT 时短路返回 true，不管 test() 真假");
        assertEquals(0, p.convertCalls.get(), "短路时不调用 convertFromString");
        assertEquals(0, p.testCalls.get(), "短路时不调用 test()");

        p.testReturn = true;
        assertTrue(p.testSideWithString(Dist.DEDICATED_SERVER, "abc"));
        assertEquals(1, p.convertCalls.get());
        assertEquals(1, p.testCalls.get());

        p.testReturn = false;
        assertFalse(p.testSideWithString(Dist.DEDICATED_SERVER, "abc"));
        assertEquals(2, p.convertCalls.get());
        assertEquals(2, p.testCalls.get());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void iModLoadingStateThreeArgBuildTransitionDelegatesToFiveArgWithWorkingFunctions() throws Exception {
        Object[] captured = new Object[5];
        Object sentinelOpt = Optional.of("sentinel-transition");
        IModLoadingState state = new IModLoadingState() {
            @Override
            public Optional buildTransition(Executor a0, Executor a1, ProgressMeter a2, Function a3, Function a4) {
                captured[0] = a0;
                captured[1] = a1;
                captured[2] = a2;
                captured[3] = a3;
                captured[4] = a4;
                return (Optional) sentinelOpt;
            }

            @Override
            public Optional inlineRunnable() { return Optional.empty(); }
            @Override
            public Function message() { return null; }
            @Override
            public String name() { return "test"; }
            @Override
            public net.minecraftforge.fml.ModLoadingPhase phase() { return null; }
            @Override
            public String previous() { return ""; }
            @Override
            public ToIntFunction size() { return s -> 0; }
        };
        Executor ex1 = Runnable::run;
        Executor ex2 = Runnable::run;
        Optional out = state.buildTransition(ex1, ex2, null);
        assertSame(sentinelOpt, out, "三参 default 应返回五参方法返回的同一个 Optional");
        assertSame(ex1, captured[0]);
        assertSame(ex2, captured[1]);
        assertNull(captured[2]);
        // 上游 lambda 语义：executor -> CompletableFuture.runAsync(空Runnable, executor)，未来完成值为 null
        java.util.concurrent.CompletableFuture<?> f4 = (java.util.concurrent.CompletableFuture<?>) ((Function) captured[3]).apply(ex1);
        assertNull(f4.get(2, TimeUnit.SECONDS));
        java.util.concurrent.CompletableFuture<?> f5 = (java.util.concurrent.CompletableFuture<?>) ((Function) captured[4]).apply(ex2);
        assertNull(f5.get(2, TimeUnit.SECONDS));
    }

    @Test
    @SuppressWarnings("unchecked")
    void iModStateTransitionSixArgBuildRefusesWithCodedExceptionNotFakeCompletedFuture() {
        IModStateTransition t = new IModStateTransition() {
            @Override
            public Supplier eventFunctionStream() { return null; }
            @Override
            public BiFunction finalActivityGenerator() { return null; }
            @Override
            public BiFunction postDispatchHook() { return null; }
            @Override
            public BiFunction preDispatchHook() { return null; }
            @Override
            public ThreadSelector threadSelector() { return null; }
        };
        try {
            t.build("stage", Runnable::run, Runnable::run, null, x -> x, x -> x);
            fail("预期抛 UnsupportedOperationException 带码拒绝，不能返回假 completedFuture");
        } catch (UnsupportedOperationException e) {
            assertNotNull(e.getMessage());
            assertTrue(e.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                    "拒绝消息必须带 SHIM_MEMBER_UNIMPLEMENTED 错误码，实际为：" + e.getMessage());
        }
    }

    @Test
    void structureModifierModifyAndOtherFilledSignaturesExist() {
        boolean foundModify = false;
        for (Method m : net.minecraftforge.common.world.StructureModifier.class.getDeclaredMethods()) {
            if ("modify".equals(m.getName()) && m.getParameterCount() == 3) {
                foundModify = true;
            }
        }
        assertTrue(foundModify, "StructureModifier.modify(HolderSet, Phase, Builder) 必须存在");

        boolean foundEntitySerialize = false;
        for (Method m : net.minecraftforge.common.extensions.IForgeEntity.class.getMethods()) {
            if ("serializeNBT".equals(m.getName()) && m.getParameterCount() == 0 && !m.isDefault()) {
                // serializeNBT 为接口签名（实现由编译桥接落到类侧，或作为契约声明），这里只记录存在性
            }
            if ("serializeNBT".equals(m.getName()) && m.getParameterCount() == 0) {
                foundEntitySerialize = true;
            }
        }
        assertTrue(foundEntitySerialize, "IForgeEntity.serializeNBT() 签名必须存在");
    }
}
