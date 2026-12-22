package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URI;
import java.nio.file.Path;
import java.security.CodeSigner;
import java.util.List;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * {@code cpw/mods/**} 这族的补齐面：**上游有的成员必须在，且要么真答、要么带码拒绝**。
 *
 * <p>缺口表这一族的原形是「上游有这个成员、我们连声明都没有」——调用方拿到的是
 * {@code NoSuchMethodError}，日志里一行解释都没有。补齐的判据有两条，缺一不可：
 *
 * <ol>
 *   <li><b>成员在</b>，且 access 与擦除后的描述符与上游字节一致（这里按反射核名字与形参类型）；</li>
 *   <li><b>答不了的要带码</b>（{@code SHIM_MEMBER_UNIMPLEMENTED}）并把理由写在消息里——
 *       返回 null / 空数组 / 空表会被读成「这个 jar 确实没有这些」，与「我们没这个对象」是两件事。</li>
 * </ol>
 *
 * <p>唯一真答的是 {@code Jar#toString()}：它答的是「我是什么」，我们有话可说（本宿主不提供 Jar 实例），
 * 所以不抛——{@code toString} 抛异常会污染日志本身。
 *
 * <p>本类对三件「需要新建类型族」的成员只做**不存在的确认**，不假声明：
 * {@code ModuleLayerHandler#buildLayer×2} / {@code #updateLayer}（要 {@code LayerInfo} 与
 * {@code cpw.mods.cl.ModuleClassLoader}）、{@code TransformerAuditTrail#addTransformerAuditTrail}
 * （要 {@code api.ITransformationService} / {@code api.ITransformer}）。理由落在报告里。
 */
class ShimCpwSurfaceTest {

    private static final String CODE = CapabilityGapCodes.Code.SHIM_MEMBER_UNIMPLEMENTED.code();

    @Test
    void secureJarHasTheSixUpstreamStaticFactoriesAndTheyRefuseWithACode() throws Exception {
        Class<?> secureJar = Class.forName("cpw.mods.jarhandling.SecureJar");
        List<List<Class<?>>> expected = List.of(
                List.of(Path[].class),
                List.of(BiPredicate.class, Path[].class),
                List.of(Function.class, Path[].class),
                List.of(Function.class, BiPredicate.class, Path[].class),
                List.of(Supplier.class, Function.class, Path[].class),
                List.of(Supplier.class, Function.class, BiPredicate.class, Path[].class));

        int matched = 0;
        for (Method method : secureJar.getDeclaredMethods()) {
            if (!method.getName().equals("from")) {
                continue;
            }
            assertTrue(Modifier.isStatic(method.getModifiers()), "上游六个 from 都是 static: " + method);
            assertEquals(secureJar, method.getReturnType(), "上游 from 的返回类型是 SecureJar 自己");
            if (expected.contains(List.of(method.getParameterTypes()))) {
                matched++;
            }
        }
        assertEquals(6, matched, "上游有六个 from 重载（Path... / BiPredicate / Function / 组合），我们少声明了");

        Method simplest = secureJar.getMethod("from", Path[].class);
        UnsupportedOperationException refused = assertThrows(UnsupportedOperationException.class,
                () -> invokeStatic(simplest, new Path[0]), "本宿主不提供 SecureJar 实例，必须带码拒绝而不是返回 null");
        assertTrue(refused.getMessage().startsWith(CODE), "拒绝消息必须以码开头: " + refused.getMessage());
    }

    @Test
    void jarCarriesTheFiveMissingMembers() throws Exception {
        Class<?> jar = Class.forName("cpw.mods.jarhandling.impl.Jar");

        assertEquals(URI.class, jar.getMethod("getURI").getReturnType());
        assertEquals(Optional.class, jar.getMethod("findFile", String.class).getReturnType());
        assertEquals(java.lang.module.ModuleDescriptor.class, jar.getMethod("computeDescriptor").getReturnType());

        Method verify = jar.getMethod("verifyAndGetSigners", String.class, byte[].class);
        assertTrue(Modifier.isStatic(verify.getModifiers()), "上游 verifyAndGetSigners 是 static（access=33）");
        assertEquals(CodeSigner[].class, verify.getReturnType());

        Object instance = allocate(jar);
        for (String member : List.of("getURI", "computeDescriptor")) {
            UnsupportedOperationException refused = assertThrows(UnsupportedOperationException.class,
                    () -> invoke(instance, jar.getMethod(member)),
                    "没有 Jar 实例可答，必须带码拒绝: " + member);
            assertTrue(refused.getMessage().startsWith(CODE), member + " 的拒绝消息必须以码开头: " + refused.getMessage());
        }
        UnsupportedOperationException refusedFind = assertThrows(UnsupportedOperationException.class,
                () -> invoke(instance, jar.getMethod("findFile", String.class), "META-INF/MANIFEST.MF"));
        assertTrue(refusedFind.getMessage().startsWith(CODE));

        UnsupportedOperationException refusedVerify = assertThrows(UnsupportedOperationException.class,
                () -> invokeStatic(verify, "x.class", new byte[0]));
        assertTrue(refusedVerify.getMessage().startsWith(CODE), "签名那一格答不出也必须带码: " + refusedVerify.getMessage());

        String text = String.valueOf(instance);
        assertTrue(text.contains("Jar"), "toString 不抛，且要说明自己是什么: " + text);
    }

    @Test
    void serviceProviderFactoryExistsAndRefusesWithACode() throws Exception {
        Class<?> provider = Class.forName("cpw.mods.jarhandling.SecureJar$Provider");
        Method fromPath = provider.getMethod("fromPath", Path.class, BiPredicate.class);
        assertTrue(Modifier.isStatic(fromPath.getModifiers()), "上游 fromPath 是 static（access=9）");
        assertEquals(provider, fromPath.getReturnType());

        UnsupportedOperationException refused = assertThrows(UnsupportedOperationException.class,
                () -> invokeStatic(fromPath, Path.of("x.jar"), (BiPredicate<String, Path>) (name, path) -> true));
        assertTrue(refused.getMessage().startsWith(CODE),
                "筛选语义无法从字节码确定，只能带码拒绝，不许猜一个实现: " + refused.getMessage());
    }

    @Test
    void modlauncherEntryPointRefusesInsteadOfPretendingToStart() throws Exception {
        Class<?> launcher = Class.forName("cpw.mods.modlauncher.Launcher");
        Method main = launcher.getMethod("main", String[].class);
        assertTrue(Modifier.isStatic(main.getModifiers()), "上游 Launcher.main 是 static（access=137）");

        UnsupportedOperationException refused = assertThrows(UnsupportedOperationException.class,
                () -> invokeStatic(main, (Object) new String[0]),
                "启动入口必须是我们的：Launcher.main 只有带码拒绝这一种结局");
        assertTrue(refused.getMessage().startsWith(CODE), "拒绝消息必须以码开头: " + refused.getMessage());
    }

    @Test
    void transformerActivityQueryExistsAndRefusesWithACode() throws Exception {
        Class<?> trail = Class.forName("cpw.mods.modlauncher.TransformerAuditTrail");
        Method getActivityFor = trail.getMethod("getActivityFor", String.class);
        assertEquals(List.class, getActivityFor.getReturnType(), "上游擦除后是 java.util.List");

        Object instance = allocate(trail);
        UnsupportedOperationException refused = assertThrows(UnsupportedOperationException.class,
                () -> invoke(instance, getActivityFor, "net/minecraft/client/Minecraft"));
        assertTrue(refused.getMessage().startsWith(CODE),
                "返回空表会被读成「没人改过这个类」，必须带码拒绝: " + refused.getMessage());
    }

    private static Object allocate(Class<?> type) throws Exception {
        java.lang.reflect.Constructor<?> constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        return constructor.newInstance();
    }

    private static Object invoke(Object target, Method method, Object... args) throws Exception {
        try {
            return method.invoke(target, args);
        } catch (java.lang.reflect.InvocationTargetException wrapped) {
            Throwable cause = wrapped.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw wrapped;
        }
    }

    private static Object invokeStatic(Method method, Object... args) throws Exception {
        return invoke(null, method, args);
    }
}
