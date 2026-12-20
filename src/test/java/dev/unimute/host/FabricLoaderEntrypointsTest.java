package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code FabricLoader#getEntrypoints} 一族必须**返回真实数据**，不是空表、也不是抛异常。
 *
 * <p>2026-12-20 之前这三个方法都抛 {@code UnsupportedOperationException}（「入口点由宿主的登记簿驱动，
 * 不从加载器 API 再取一遍」）。外部批评者指出：真实模组会在自己的 {@code onInitialize} 里调它
 * （模组菜单一类的集成、附属模组发现主模组的入口点），**一调即崩**——而这份数据本来就在宿主的登记簿里。
 *
 * <p>本类钉四件事：拿得到、是同一个对象（身份相等）、容器带得出提供者、{@code invokeEntrypoints} 真的调了。
 */
class FabricLoaderEntrypointsTest {

    private static final AtomicInteger INVOKED = new AtomicInteger();

    /** 探针模组：计数只在 {@code onInitialize} 被真的调用时增加。 */
    public static final class ProbeMod implements ModInitializer {

        @Override
        public void onInitialize() {
            INVOKED.incrementAndGet();
        }
    }

    @AfterEach
    void tearDown() {
        PendingEntrypoints.reset();
        FabricModIndex.reset();
        INVOKED.set(0);
    }

    @Test
    void theEntrypointApiAnswersWithTheRealEntryAndTheSameInstance(@TempDir Path directory) throws IOException {
        PendingEntrypoints session = openSession(directory);

        List<ModInitializer> entries =
                FabricLoader.getInstance().getEntrypoints("main", ModInitializer.class);

        assertEquals(1, entries.size(), () -> "登记了一条 main 入口点，就必须答一条（改前这里是 UOE）: " + entries);
        assertInstanceOf(ProbeMod.class, entries.get(0));
        assertSame(
                entries.get(0),
                FabricLoader.getInstance().getEntrypoints("main", ModInitializer.class).get(0),
                "同一个入口点两次查询必须是同一个对象：模组按 == 判同一性的分支才走得对");
        assertTrue(session != null);
    }

    @Test
    void containersCarryTheProviderMod(@TempDir Path directory) throws IOException {
        openSession(directory);

        List<EntrypointContainer<ModInitializer>> containers =
                FabricLoader.getInstance().getEntrypointContainers("main", ModInitializer.class);

        assertEquals(1, containers.size(), () -> "容器数与入口点条数必须一致: " + containers);
        assertEquals("probemod", containers.get(0).getProvider().getMetadata().getId(),
                "容器要说出是哪个模组提供的——模组菜单显示的就是这个");
        assertTrue(containers.get(0).getDefinition().startsWith("probemod:"),
                "定义串按上游形态给，玩家界面上要看的是它: " + containers.get(0).getDefinition());
    }

    @Test
    void invokeEntrypointsCallsEveryEntrypointOnce(@TempDir Path directory) throws IOException {
        openSession(directory);

        FabricLoader.getInstance().invokeEntrypoints("main", ModInitializer.class, ModInitializer::onInitialize);

        assertEquals(1, INVOKED.get(), "invokeEntrypoints 必须把每个入口点调一遍（照上游语义），不是空转");
    }

    /** 键不认识 → 空表（上游语义：没有这个 key 就是没人登记它），不是异常、也不是「全部」。 */
    @Test
    void anUnknownKeyIsAnEmptyList(@TempDir Path directory) throws IOException {
        openSession(directory);

        assertEquals(List.of(), FabricLoader.getInstance().getEntrypoints("nobody-uses-this", ModInitializer.class));
        assertEquals(
                List.of(),
                FabricLoader.getInstance().getEntrypointContainers("nobody-uses-this", ModInitializer.class));
    }

    /** 登记簿还没建就查询：抛「我们还没准备好」，不许折成空表（那会被读成「一个入口点都没有」）。 */
    @Test
    void askingBeforeTheRegistryExistsIsNotAnEmptyList() {
        PendingEntrypoints.reset();

        IllegalStateException failure = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class,
                () -> FabricLoader.getInstance().getEntrypoints("main", ModInitializer.class));
        assertTrue(failure.getMessage().contains("还没有建立入口点登记簿"), failure.getMessage());
    }

    /** 建一次加载的登记簿：一张空制品（类从父加载器可见）+ 一条 Fabric 形态的 main 入口点。 */
    private static PendingEntrypoints openSession(Path directory) throws IOException {
        Path jar = emptyJar(directory);
        UmIr.Mod mod = probeMod();
        FabricModIndex.install(List.of(mod), Map.of("probemod.jar", jar), directory);
        ModClassLoader loader =
                ModClassLoader.open("probemod", jar, FabricLoaderEntrypointsTest.class.getClassLoader());
        EntrypointInvoker invoker = new EntrypointInvoker(NeoForgeEntrypointArguments.declared());
        PendingEntrypoints session = PendingEntrypoints.open(invoker, line -> {});
        session.register("probemod", loader, List.of(new UmIr.Entrypoint(
                UmIr.Slot.INIT,
                ProbeMod.class.getName(),
                "onInitialize",
                "()V",
                net.fabricmc.api.ModInitializer.class.getName(),
                ProbeMod.class.getName().replace('.', '/') + ".class",
                new UmIr.Origin("fabric", "fabric.mod.json", "/entrypoints/main/0"))));
        return session;
    }

    private static Path emptyJar(Path directory) throws IOException {
        Path jar = directory.resolve("probemod.jar");
        Files.createDirectories(directory);
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("fabric.mod.json"));
            out.write("{\"schemaVersion\":1,\"id\":\"probemod\",\"version\":\"1.0.0\"}"
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.closeEntry();
        }
        return jar;
    }

    private static UmIr.Mod probeMod() {
        return new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact("probemod.jar", "0".repeat(64), 1L),
                new UmIr.Identity("probemod", "1.0.0", "probemod", List.of(), List.of()),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }
}
