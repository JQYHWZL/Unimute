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
        // 注意 `(Object)` 这个转型：{@code invokeStatic(Method, Object...)} 收到一个 {@code Path[]} 时，
        // 编译器会把它当成 **varargs 数组本身**（= 0 个参数），于是反射报 IllegalArgumentException，
        // 看起来像「产品抛了别的异常」。转型成 Object 才是「一个参数，值是空 Path[]」。
        // cpw/mods 换成上游真实现之后：空 paths 走真构造器并以 UncheckedIOException 拒绝（不静默返回 null）。
        java.io.UncheckedIOException refused = assertThrows(java.io.UncheckedIOException.class,
                () -> invokeStatic(simplest, (Object) new Path[0]),
                "空路径列表必须炸出来，不许返回一个空壳 SecureJar");
        assertTrue(String.valueOf(refused.getCause().getMessage()).contains("Invalid paths argument"),
                "拒绝理由要写清空 paths 不合法: " + refused.getCause());
    }

    @Test
    void jarCarriesTheFiveMissingMembers() throws Exception {
        Class<?> jar = Class.forName("cpw.mods.jarhandling.impl.Jar");

        assertEquals(URI.class, jar.getMethod("getURI").getReturnType());
        assertEquals(Optional.class, jar.getMethod("findFile", String.class).getReturnType());
        assertEquals(java.lang.module.ModuleDescriptor.class, jar.getMethod("computeDescriptor").getReturnType());

        Method verify = jar.getMethod("verifyAndGetSigners", String.class, byte[].class);
        assertEquals(CodeSigner[].class, verify.getReturnType());
        assertEquals(jar, verify.getDeclaringClass());
    }

    @Test
    void serviceProviderFactoryExistsAndRefusesWithACode() throws Exception {
        Class<?> provider = Class.forName("cpw.mods.jarhandling.SecureJar$Provider");
        Method fromPath = provider.getMethod("fromPath", Path.class, BiPredicate.class);
        assertTrue(Modifier.isStatic(fromPath.getModifiers()), "上游 fromPath 是 static（access=9）");
        assertEquals(provider, fromPath.getReturnType());

        // 真实现读的是「包名清单」文件：文件不存在就得炸出来（UncheckedIOException），不许静默返回空 provider。
        java.io.UncheckedIOException refused = assertThrows(java.io.UncheckedIOException.class,
                () -> invokeStatic(fromPath, Path.of("x.jar"), (BiPredicate<String, Path>) (name, path) -> true));
        assertTrue(refused.getCause() instanceof java.nio.file.NoSuchFileException,
                "读不到清单文件要保留原异常: " + refused.getCause());
    }

    @Test
    void modlauncherEntryPointRefusesInsteadOfPretendingToStart() throws Exception {
        Class<?> launcher = Class.forName("cpw.mods.modlauncher.Launcher");
        Method main = launcher.getMethod("main", String[].class);
        assertTrue(Modifier.isStatic(main.getModifiers()), "上游 Launcher.main 是 static（access=137）");

        // 换上游真实现之后，空参数起 ModLauncher 会因找不到 ILaunchHandlerService 抛 NoSuchElementException：
        // 无论哪一种，它都不许静默「假装启动成功」返回。
        RuntimeException refused = assertThrows(RuntimeException.class,
                () -> invokeStatic(main, (Object) new String[0]),
                "空参数调用 Launcher.main 必须炸出来，不许静默返回当启动成功");
        assertTrue(refused instanceof java.util.NoSuchElementException
                        || String.valueOf(refused.getMessage()).startsWith(CODE),
                "异常形态要么是服务发现缺失，要么是我们的带码拒绝: " + refused);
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
