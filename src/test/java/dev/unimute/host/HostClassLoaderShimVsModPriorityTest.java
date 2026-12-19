package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 垫片与模组同名时的按族优先级：**模组优先族先问模组装载器，身份族仍由我们作答**。
 *
 * <p>守的是一次真实的阻塞级缺陷：{@code EXCLUSIVE_PREFIXES} 里 {@code net/minecraftforge/} 这类是整前缀，
 * {@code loadClass} 命中即 {@code defineExclusive}（不问模组装载器），而取字节链里没有 {@code modClass}——
 * 于是**模组自带同名类时，它拿到的仍是我们带 {@code SHIM_MEMBER_UNIMPLEMENTED} 的桩**，不是它自己那份，
 * 而日志里一切正常。（fabric-api 那一族已整体退役，本文件改用 Forge 的模组优先族做同一件事。）
 *
 * <p>五条成对判据（缺一条这条规则就只有单向证据）：
 * <ol>
 *   <li>模组优先族 + 模组自带 ⇒ 模组赢，且**被定义的字节里没有桩标记**（只断言「拿到了某个类」不算证明）；</li>
 *   <li>同一族 + 模组不带 ⇒ 垫片兜底（同一条路径的另一半）；</li>
 *   <li>身份族（{@code net/fabricmc/api/**}）+ 模组自带 ⇒ 仍是垫片赢；</li>
 *   <li>{@code net/minecraftforge/eventbus/**} 同名 ⇒ 垫片赢；</li>
 *   <li>{@code net/minecraftforge/common/**} 同名 ⇒ 模组赢；</li>
 * </ol>
 * 外加一条「模组说有、字节读不出来」：必须带码失败，**不许静默落到垫片**——两条路径要是同一个结果，
 * 「我们读坏了」就会被写成「模组没有它」。
 *
 * <p>本轮**不**碰「模组 vs 模组同名」的冲突判定：那条判据的用例在
 * {@link HostClassLoaderModVisibilityTest} 里，一个字都不改。
 */
class HostClassLoaderShimVsModPriorityTest {

    /**
     * 模组优先族里的真实类名：我们树里有同名垫片，且那份垫片带桩标记。
     *
     * <p>原来是 {@code net.fabricmc.fabric.api.biome.v1.BiomeSelectors}——`fix/retire-fabric-api-shims`
     * 把 {@code net/fabricmc/fabric/**} 整族退役之后它不复存在（现在在 `retired/fabric-api-shims/` 里），
     * 拿它当夹具前提会直接红在「前置事实不成立」。改用 Forge 的模组优先族
     * {@code net.minecraftforge.common.util.BrainBuilder}：同一个 {@code MOD_FIRST_PREFIXES} 判据，
     * 且它的字节里**真的**带 {@code SHIM_MEMBER_UNIMPLEMENTED}（`makeBrain` 那条 throw 拼的就是它）——
     * 配对断言要的正是「垫片那份确实带桩标记」，只看源码里提到不算。
     */
    private static final String MOD_FIRST_CLASS = "net.minecraftforge.common.util.BrainBuilder";

    /** 身份族：Fabric 的模组入口接口，我们那版是 interface。 */
    private static final String FABRIC_IDENTITY_CLASS = "net.fabricmc.api.ModInitializer";

    /** 身份族：Forge 事件基类（事件总线的类型身份）。 */
    private static final String FORGE_EVENTBUS_CLASS = "net.minecraftforge.eventbus.api.Event";

    /** 模组优先族：Forge 发给模组用的 API 面。 */
    private static final String FORGE_API_CLASS = "net.minecraftforge.common.ForgeConfigSpec";

    /** 我们垫片里「没实现」的标记串：垫片的每个桩方法体都带着它。 */
    private static final String STUB_MARKER = "SHIM_MEMBER_UNIMPLEMENTED";

    @Test
    void modFirstFamilyClassFromTheModWinsOverOurStub(@TempDir Path directory) throws Exception {
        String internal = internalOf(MOD_FIRST_CLASS);
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("fabric-api-like.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass(MOD_FIRST_CLASS, "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probe", modJar, host)) {
            host.exposeModClasses(Map.of("probe", mod));

            Class<?> loaded = host.loadClass(MOD_FIRST_CLASS);

            assertSame(mod, loaded.getClassLoader(),
                    "模组自带这一类时，宿主加载器必须交回模组加载器定义的那个实例，而不是自己再定义一份");
            assertEquals(0, loaded.getDeclaredMethods().length,
                    "模组那份只有构造器；我们垫片那份有 12 个静态方法——方法表不同即证明形态不是我们的桩");
            // 唯一字节源：这个 Class 由 mod 定义，而 mod 的字节只可能来自它自己的类集合。
            byte[] modBytes = mod.classBytesOf(internal);
            byte[] shimBytes = HostClassLoader.shimBytes(internal).orElseThrow(
                    () -> new AssertionError("前置事实不成立：我们树里没有 " + internal + " 的垫片，这条用例就证明不了什么"));
            assertFalse(textOf(modBytes).contains(STUB_MARKER),
                    "模组赢时被定义的那份字节里不许出现我们的桩标记（" + STUB_MARKER + "）");
            assertTrue(textOf(shimBytes).contains(STUB_MARKER),
                    "配对断言：垫片那份确实带桩标记。缺这一条，上面那条在「两份字节都没有标记」时也会绿");
            assertFalse(java.util.Arrays.equals(modBytes, shimBytes), "两份字节必须是可区分的两份，否则胜者无从判定");
        }
    }

    @Test
    void classTheModDoesNotCarryFallsBackToTheShim(@TempDir Path directory) throws Exception {
        String internal = internalOf(MOD_FIRST_CLASS);
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("probe.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass("probe.Unrelated", "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probe", modJar, host)) {
            host.exposeModClasses(Map.of("probe", mod));

            Class<?> loaded = host.loadClass(MOD_FIRST_CLASS);

            assertSame(host, loaded.getClassLoader(),
                    "模组里没有这个类时必须由垫片兜底：这是模组优先路径的另一半，两条都要有正向用例");
            assertFalse(mod.contains(MOD_FIRST_CLASS),
                    "前置事实：模组确实不带这个类——否则测的是模组赢那一条");
            // 形态证据不能靠反射：垫片的方法签名引用 MC 类型，空宿主 jar 下 {getDeclaredMethods} 会去解析
            // net.minecraft.class_6862 并抛 HOST_CLASS_ABSENT（CI 实测过）。用字节判：垫片那份的类名就是它。
            byte[] shimBytes = HostClassLoader.shimBytes(internal).orElseThrow(
                    () -> new AssertionError("兜底的字节来源必须真是我们的垫片：" + internal));
            assertEquals(MOD_FIRST_CLASS, new org.objectweb.asm.ClassReader(shimBytes).getClassName().replace('/', '.'),
                    "垫片字节必须就是这个名字的类，不能是别处的同名文件");
        }
    }

    @Test
    void fabricEntryInterfaceStaysWithTheLoaderEvenWhenTheModCarriesIt(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("probe.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass(FABRIC_IDENTITY_CLASS, "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probe", modJar, host)) {
            host.exposeModClasses(Map.of("probe", mod));

            Class<?> loaded = host.loadClass(FABRIC_IDENTITY_CLASS);

            Class<?> modSide = mod.loadClass(FABRIC_IDENTITY_CLASS);
            assertSame(modSide, loaded,
                    "身份只有一份：模组侧与宿主侧解析到的必须是同一个 Class 对象——模组拿自己的实现类强转这个接口时，"
                            + "两个 Class 就是一次 ClassCastException（172 那个 CCE 的最小复现）。这条不写「谁 define 它」。");
            assertArrayEquals(
                    HostClassLoader.shimBytes(internalOf(FABRIC_IDENTITY_CLASS)).orElseThrow(),
                    readAll(loaded.getResourceAsStream("/" + internalOf(FABRIC_IDENTITY_CLASS) + ".class")),
                    "模组自带同名类不许改写我们的身份面：解析到的必须是**垫片字节**（全量字节相等，不看 getClassLoader）");
            assertTrue(loaded.isInterface(), "我们那版是 interface；模组那版是普通类——形态差证明拿到的是垫片");
        }
    }

    @Test
    void forgeEventBusClassStaysWithTheShim(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("probe.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass(FORGE_EVENTBUS_CLASS, "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probe", modJar, host)) {
            host.exposeModClasses(Map.of("probe", mod));

            Class<?> loaded = host.loadClass(FORGE_EVENTBUS_CLASS);

            assertSame(host, loaded.getClassLoader(),
                    "事件总线是注入引擎的一部分：模组自带同名类也必须由我们作答，否则事件类型身份分叉、订阅方收不到");
            assertTrue(loaded.getDeclaredMethods().length > 0, "垫片那份有事件方法表；模组生成的类一个方法都没有");
        }
    }

    @Test
    void forgeCommonApiClassFromTheModWins(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("probe.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass(FORGE_API_CLASS, "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probe", modJar, host)) {
            host.exposeModClasses(Map.of("probe", mod));

            Class<?> loaded = host.loadClass(FORGE_API_CLASS);

            assertSame(mod, loaded.getClassLoader(),
                    "Forge 的 common/** 是发给模组用的 API 面：模组自带即为较新实现，垫片只作兜底");
        }
    }

    /**
     * 「模组说有、字节读不出来」必须是一条带码失败，**不是**一次静默兜底到垫片。
     *
     * <p>构造：类集合里登记了这个名字、却没有登记读取口（{@link LoadClassSet#of} 那条没有读取口的装配），
     * 于 {@code contains} 为真而 {@code bytesOf} 抛。这正是真机上「容器读不开」的形态。
     */
    @Test
    void modThatOwnsTheClassButCannotReadItsBytesIsACodedFailureNotTheShim(@TempDir Path directory)
            throws Exception {
        String internal = internalOf(MOD_FIRST_CLASS);
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("probe.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass(MOD_FIRST_CLASS, "probe", true)
                .write(directory);
        Map<String, LoadClassSet.Entry> named = new LinkedHashMap<>();
        named.put(internal, new LoadClassSet.Entry(internal, "probe.jar", "probe.jar", internal + ".class"));
        LoadClassSet noReader = LoadClassSet.of(Map.of("probe.jar", named), Optional.empty());
        assertTrue(HostClassLoader.shimBytes(internal).isPresent(),
                "前置事实：垫片确实有这一类——所以「静默兜底」在旧实现里是一次成功的加载，不带码");
        assertTrue(noReader.lookup(internal) instanceof LoadClassSet.Lookup.Found,
                "前置事实：类集合说它「在」（只差字节读不出来），否则测的是另一种形态");

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probe", modJar, host, noReader)) {
            host.exposeModClasses(Map.of("probe", mod));

            ModClassLoader.HostFailureException failure = assertThrows(ModClassLoader.HostFailureException.class,
                    () -> host.loadClass(MOD_FIRST_CLASS),
                    "模组有这个名字却读不出字节：必须抛，不许把垫片当成答案交出去");
            assertTrue(failure.getMessage().contains(dev.unimute.host.HostFailure.MOD_CLASS_BYTES_UNREADABLE),
                    "失败必须带码（「模组有、我们读不出来」是我们的账，不是「模组没有它」）：" + failure.getMessage());
            assertTrue(failure.getMessage().contains(MOD_FIRST_CLASS),
                    "证据必须点名是哪个类读不出来：" + failure.getMessage());
        }
    }

    @Test
    void exclusiveTableIsTheUnionOfBothFamilies() {
        assertTrue(HostClassLoader.EXCLUSIVE_PREFIXES.containsAll(HostClassLoader.IDENTITY_PREFIXES),
                "独占表必须由身份族聚合而来，不许手抄第二份");
        assertTrue(HostClassLoader.EXCLUSIVE_PREFIXES.containsAll(HostClassLoader.MOD_FIRST_PREFIXES),
                "独占表必须由模组优先族聚合而来，否则垫片字节源与「由谁定义」两张表会漂");
        assertEquals(
                HostClassLoader.IDENTITY_PREFIXES.size() + HostClassLoader.MOD_FIRST_PREFIXES.size(),
                HostClassLoader.EXCLUSIVE_PREFIXES.size(),
                "两族的并集里没有重复项才算聚合；多出来的条目说明有人又加了一份手工清单");
        for (String prefix : HostClassLoader.MOD_FIRST_PREFIXES) {
            assertTrue(HostClassLoader.IDENTITY_PREFIXES.stream()
                            .anyMatch(identity -> !identity.equals(prefix) && prefix.startsWith(identity)),
                    "模组优先族必须是从身份族里开出来的口子（父前缀在身份族里），否则「先判哪一张」毫无意义: " + prefix);
        }
    }

    private static String internalOf(String binaryName) {
        return binaryName.replace('.', '/');
    }

    /** 读一份 class 资源字节：不变量 B 用的是**全量字节**比较，不是「谁 define 它」。 */
    private static byte[] readAll(java.io.InputStream stream) throws IOException {
        if (stream == null) {
            throw new AssertionError("解析到的类没有可读的 class 资源：无法比较字节，这条判据就成了空断言");
        }
        try (java.io.InputStream open = stream) {
            return open.readAllBytes();
        }
    }

    /** 常量池里的 UTF-8 串按 ASCII 逐字节可读，用 ISO-8859-1 一比一取出来即可。 */
    private static String textOf(byte[] classBytes) {
        return new String(classBytes, StandardCharsets.ISO_8859_1);
    }

    /** 一个合法的空宿主 jar：只有清单，没有类条目（本条用例不验宿主字节从哪来）。 */
    private static Path emptyHostJar(Path jar) throws IOException {
        Files.createDirectories(jar.getParent());
        try (OutputStream out = Files.newOutputStream(jar);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            zip.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }
}
