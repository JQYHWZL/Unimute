package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.HostCodes;
import dev.unimute.host.ClientHooks;
import dev.unimute.host.HostBridge;
import dev.unimute.host.HostEvents;
import dev.unimute.host.HostRegistry;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 模组登记的资源重载监听器**真的并进原版重载列表、真的被调用、拿到的资源管理器里查得到模组提供的条目**。
 *
 * <h2>修的是什么</h2>
 *
 * <p>此前 {@code RegisterClientReloadListenersEvent#registerReloadListener} 只把对象收进事件自己的字段、
 * 打一行 {@code reload-listeners collected=N}，然后没有任何一张会被调用的列表里出现它——
 * 注册返回成功、运行期永不调用。玩家的资源包列表里因此看不到模组加的东西，
 * 日志里那句「collected」读起来却像已经生效。
 *
 * <h2>为什么这里没有客户端类型</h2>
 *
 * <p>{@code class_3302} / {@code class_3300} 是 {@code compileOnly}：测试运行期没有客户端 jar，
 * 引用一次就是 {@code NoClassDefFoundError}（{@code PackMergeTest} 里记着同一条边界）。
 * 所以 <b>产品路径与用例走的是同一段代码</b>：{@link ReloadListeners#addTo} 并列表、
 * {@link ReloadListeners#fire} 调用监听器——真实的 {@code class_3302} 只在宿主边界
 * （{@link ReloadListenerFanout} 与垫片事件）上被包成 {@link ReloadListeners.Listener}，
 * 那一层是纯转发，没有第二条判据。
 *
 * <h2>资源管理器那一半</h2>
 *
 * <p>用例里的管理器桩只做一件事：按<b>真的模组 jar</b> 的条目回答 {@code probemod:probe.txt → assets/probemod/probe.txt}。
 * 产品里交到监听器手上的是原版 {@code ResourceManager}，它之所以查得到模组条目，是因为 {@code PackMount}
 * 把每个被接受的模组 jar 挂成了资源包（那条由 {@code PackMergeTest} / {@code PackMount} 自己的用例钉着）。
 * 两段事实在这里拼起来：**监听器拿到的是重载管线交下来的那一份管理器**（同一性断言），
 * **那一份管理器查得到模组条目**（内容断言）。
 */
class ReloadListenerMergeTest {

    /** 用例里的 fanout 占位物：产品里是 {@link ReloadListenerFanout#INSTANCE}（它引用客户端类型，测试期载不进来）。 */
    private static final Object FANOUT = new Object();

    @AfterEach
    void clear() {
        HostBridge.reset();
        ReloadListeners.reset();
    }

    @Test
    void aRegisteredListenerIsCalledOnReloadAndFindsTheModEntry(@TempDir Path root) throws IOException {
        Path jar = modJar(root, "assets/probemod/probe.txt", "from-probemod");
        ModJarManager manager = new ModJarManager(jar);
        List<Object> seenManagers = new ArrayList<>();
        List<String> seenContent = new ArrayList<>();

        List<Object> reloadListeners = new ArrayList<>(List.of("vanilla-listener"));
        String printed = capture(() -> {
            ReloadListeners.register(
                    "probemod",
                    "probemod.ProbeReloadListener",
                    new Object(),
                    call -> {
                        seenManagers.add(call.resourceManager());
                        manager.read("probemod:probe.txt")
                                .map(bytes -> new String(bytes, StandardCharsets.UTF_8))
                                .ifPresent(seenContent::add);
                        return CompletableFuture.completedFuture(null);
                    });
            ResourceReloadDispatch.begin(manager, reloadListeners, Optional.of(FANOUT));
            // 原版管线做的事：把这 张列表里的每一项都准备一遍。这里就是「重载后它被调用」那一步。
            ReloadListeners.fire(new ReloadListeners.Call(null, manager, null, null, null, null))
                    .completed()
                    .join();
        });

        assertEquals(2, reloadListeners.size(), "我们的 fanout 必须真的追加进原版那张列表: " + reloadListeners);
        assertSame(FANOUT, reloadListeners.get(1), "并进去的必须是会被原版调用的那个对象，且排在原版监听器之后");
        assertEquals(List.of(manager), seenManagers, "登记过的监听器必须被调用，且拿到重载管线交下来的那一份管理器");
        assertEquals(List.of("from-probemod"), seenContent, "监听器用拿到的资源管理器必须查得到模组 jar 里的条目");
        assertTrue(printed.contains("resource-reload kind=client point=CLIENT_RESOURCES"), "自证行必须在: " + printed);
        assertTrue(printed.contains("listeners=1 merged=1"), "自证行必须写出「登记几条、并进几个」: " + printed);
        assertTrue(printed.contains("reload-listeners registered=1 listener=probemod.ProbeReloadListener mod=probemod"),
                "登记时就要留下一条可核对的证据: " + printed);
    }

    @Test
    void withNoRegistrationNothingIsMergedAndTheVanillaListStaysAsItIs() {
        List<Object> reloadListeners = new ArrayList<>(List.of("vanilla-listener"));

        ReloadListeners.Merge merge = ReloadListeners.addTo(reloadListeners, Optional.of(FANOUT));

        assertEquals(0, merge.inserted(), "没有模组登记时不许往原版列表里塞东西");
        assertEquals(0, merge.registered(), "自证行的 listeners=0 是结论：本次没有任何模组登记重载监听器");
        assertEquals(List.of("vanilla-listener"), reloadListeners, "原版那张列表一格都不许动: " + reloadListeners);
    }

    @Test
    void theSameListenerObjectRegisteredTwiceIsMergedOnce() {
        Object original = new Object();
        ReloadListeners.register("probemod", "probemod.A", original, call -> CompletableFuture.completedFuture(null));
        ReloadListeners.register("probemod", "probemod.A", original, call -> CompletableFuture.completedFuture(null));

        assertEquals(1, ReloadListeners.size(), "同一个对象登记两次只算一条：否则它的重载器在一次重载里跑两遍");

        List<Object> reloadListeners = new ArrayList<>();
        assertEquals(1, ReloadListeners.addTo(reloadListeners, Optional.of(FANOUT)).inserted(), "并进去一次");
        assertEquals(1, reloadListeners.size(), "重复登记不许多出来一个条目: " + reloadListeners);
    }

    @Test
    void aListenerThatThrowsIsReportedWithACodeAndFailsTheReload() {
        ReloadListeners.register("probemod", "probemod.Broken", new Object(), call -> {
            throw new IllegalStateException("探测用异常");
        });

        ReloadListeners.Result result = ReloadListeners.fire(
                new ReloadListeners.Call(null, new Object(), null, null, null, null));

        assertEquals(1, result.failures().size(), "同步抛出必须记成一条失败，不许静默跳过");
        assertTrue(result.failures().get(0).contains("probemod.Broken"), "失败行要指名是哪一条监听器: " + result.failures());
        assertThrows(Exception.class, () -> result.completed().join(), "这次重载必须判失败，不许让玩家以为重载成功了");
        assertTrue(
                HostBridge.gaps().stream().anyMatch(gap -> HostCodes.CLIENT_HOOK_FAILED.equals(gap.code())),
                "失败必须进缺口台账（带码），不是只在控制台一闪而过: " + HostBridge.gaps());
    }

    @Test
    void anImmutableReloadListIsRefusedWithACodeInsteadOfBeingSilentlySkipped() {
        ReloadListeners.register("probemod", "probemod.Probe", new Object(), call -> CompletableFuture.completedFuture(null));

        String printed = capture(() -> ResourceReloadDispatch.begin(new Object(), List.of(), Optional.of(FANOUT)));

        assertTrue(printed.contains("reload-listeners merged=0 registered=1"), "没并进去必须写在日志里: " + printed);
        assertTrue(
                HostBridge.gaps().stream()
                        .anyMatch(gap -> HostCodes.CLIENT_HOOK_FAILED.equals(gap.code())
                                && "client-resource-reload".equals(gap.subject())),
                "重载列表不可写是加载器侧接线问题，必须带码记账: " + HostBridge.gaps());
    }

    @Test
    void upstreamListenersAlreadyInTheListAreNotAddedTwice() {
        ReloadListeners.register("probemod", "probemod.Probe", new Object(), call -> CompletableFuture.completedFuture(null));
        List<Object> reloadListeners = new ArrayList<>(List.of("vanilla-listener"));
        ReloadListeners.addTo(reloadListeners, Optional.of(FANOUT));

        ReloadListeners.Merge second = ReloadListeners.addTo(reloadListeners, Optional.of(FANOUT));

        assertEquals(0, second.inserted(), "同一张列表里不追加第二次");
        assertFalse(second.note().isEmpty(), "不追加要说明原因，不能给一个空结论");
        assertEquals(2, reloadListeners.size(), "列表长度不许变: " + reloadListeners);
    }

    /**
     * 接口解析不到时**带码记账、返回空**，不返回一个「看起来能用」的壳。
     *
     * <p>这条用例在测试运行期真的走一遍那条路：测试 classpath 上没有客户端 jar（{@code compileOnly}），
     * 所以 {@code ReloadListenerFanout.forManager} 必然解析不到 {@code net.minecraft.class_3302}。
     * 判据是「空 + 一条带码缺口」，不是「不抛就算过」。
     */
    @Test
    void anUnresolvableListenerInterfaceIsRefusedWithACodeInsteadOfAFakeObject() {
        Optional<Object> fanout = ReloadListenerFanout.forManager(new Object());

        assertTrue(fanout.isEmpty(), "解析不到接口时不许造一个假对象交给原版");
        assertTrue(
                HostBridge.gaps().stream().anyMatch(gap -> HostCodes.CLIENT_HOOK_FAILED.equals(gap.code())
                        && "client-resource-reload".equals(gap.subject())
                        && gap.detail().contains("net.minecraft.class_3302")),
                "解析不到必须带码记账并点名那个接口: " + HostBridge.gaps());
    }

    @Test
    void anUnresolvableListenerInterfaceMeansNothingIsMergedAndTheLineSaysWhy() {
        ReloadListeners.register("probemod", "probemod.Probe", new Object(), call -> CompletableFuture.completedFuture(null));
        List<Object> reloadListeners = new ArrayList<>(List.of("vanilla-listener"));

        ReloadListeners.Merge merge = ReloadListeners.addTo(reloadListeners, Optional.empty());

        assertEquals(0, merge.inserted(), "fanout 造不出来时一个都不许塞进原版列表");
        assertEquals(1, merge.registered(), "登记条数照实报，别让「没并进去」看起来像「没登记」");
        assertFalse(merge.note().isEmpty(), "没并进去必须说明原因，不能给一个空结论");
        assertEquals(List.of("vanilla-listener"), reloadListeners, "原版那张列表一格都不许动: " + reloadListeners);
    }

    /**
     * 接缝本身：重载入口必须真的把「重载列表」交下去、必须投一次登记事件，垫片必须真的把监听器交进登记表。
     *
     * <p>这三处是这条链上唯三会被人手改回去的地方：删掉一个实参、或者让垫片重新「只收着不交出」，
     * 上面那几条行为用例仍然会绿（它们直接调登记表），而玩家看到的又是「注册了但从不调用」。
     */
    @Test
    void theReloadEntryPointAndTheShimActuallyHandThingsOver() throws IOException {
        String hook = Files.readString(Path.of("src/main/java/dev/unimute/host/builtin/ResourceReloadHook.java"));
        assertTrue(hook.contains("ClientReloadListenersEvent.fireOnce(this)"),
                "重载入口必须投一次登记事件，否则模组永远交不出监听器");
        assertTrue(hook.contains("ResourceReloadDispatch.begin(this, reloadListeners, ReloadListenerFanout.forManager(this))"),
                "重载入口必须把原版这张列表交下去并把 fanout 一起交进去，并入才可能真的发生");

        String shim = Files.readString(
                Path.of("src/main/java/net/minecraftforge/client/event/RegisterClientReloadListenersEvent.java"));
        assertTrue(shim.contains("ReloadListeners.register("),
                "垫片的 registerReloadListener 必须真的交给登记表，不许只收进自己字段");
        assertTrue(shim.contains("method_25931("),
                "登记时必须给出上游签名的调用形状，否则重载里拿不到 barrier / 资源管理器");
    }

    /** 把这一段的 stdout 收下来（自证行就在里面），跑完原样还原。 */
    private static String capture(Runnable action) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
            action.run();
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    /** 造一个模组形状的 jar：一个资源条目 + 一份能让它被当成资源包的 pack.mcmeta。 */
    private static Path modJar(Path root, String entry, String content) throws IOException {
        Path jar = root.resolve("probemod-1.0.jar");
        try (OutputStream raw = Files.newOutputStream(jar);
                ZipOutputStream zip = new ZipOutputStream(raw)) {
            zip.putNextEntry(new ZipEntry("pack.mcmeta"));
            zip.write("{\"pack\":{\"pack_format\":15,\"description\":\"probemod\"}}".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }

    /**
     * 资源管理器桩：按模组 jar 的条目回答「这个资源 id 的内容是什么」。
     *
     * <p>产品里交到监听器手上的是原版 {@code ResourceManager}（模组 jar 由 {@code PackMount} 挂成包）。
     * 这里只复现它的读取语义：{@code <namespace>:<path>} 在客户端资源里对应 {@code assets/<namespace>/<path>}。
     */
    private static final class ModJarManager {

        private final Path jar;

        ModJarManager(Path jar) {
            this.jar = jar;
        }

        Optional<byte[]> read(String resourceId) {
            int colon = resourceId.indexOf(':');
            String namespace = colon < 0 ? "minecraft" : resourceId.substring(0, colon);
            String path = colon < 0 ? resourceId : resourceId.substring(colon + 1);
            String entry = "assets/" + namespace + "/" + path;
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                ZipEntry found = zip.getEntry(entry);
                if (found == null) {
                    return Optional.empty();
                }
                return Optional.of(zip.getInputStream(found).readAllBytes());
            } catch (IOException unreadable) {
                throw new UncheckedIOException("用例自己的 jar 读不出来: " + entry, unreadable);
            }
        }
    }
}
