package dev.unimute.host.early;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 对照用例：两个「早期阶段」形态的次序与缺席语义。
 *
 * <ol>
 *   <li><b>启动服务阶段</b>：上游次序 {@code initialize → beginScanning → completeScan → onLoad → transformers}
 *       （{@code FMLServiceProvider.java:43-84}）。这里断言我们的台账行次序与之逐字一致，
 *       且一个服务抛出不会吞掉后面阶段。</li>
 *   <li><b>早期窗口</b>：上游「不是客户端目标 / 没有 provider ⇒ DummyProvider，不是错误」
 *       （{@code ImmediateWindowHandler.java:25-52}），以及「交接点原版构造器」这一档我们只能给码
 *       （{@code Window.java.patch:8-9} 属 313 的补丁面）。</li>
 * </ol>
 */
class LaunchStageOrderTest {

    @AfterEach
    void clear() {
        LaunchServices.reset();
        EarlyWindow.reset();
        EarlyTransforms.reset();
    }

    @Test
    void stagesAppearInTheUpstreamOrder() {
        List<String> called = new ArrayList<>();
        LaunchServices.install(List.of(new LaunchServices.Service() {
            @Override
            public String name() {
                return "probe";
            }

            @Override
            public void initialize(LaunchServices.Facts facts) {
                called.add("initialize");
            }

            @Override
            public void beginScanning(LaunchServices.Facts facts) {
                called.add("beginScanning");
            }

            @Override
            public void completeScan(LaunchServices.Facts facts) {
                called.add("completeScan");
            }

            @Override
            public void onLoad(LaunchServices.Facts facts) {
                called.add("onLoad");
            }

            @Override
            public List<EarlyTransforms.Transformer> transformers() {
                called.add("transformers");
                return List.of();
            }
        }));

        LaunchServices.Facts facts = new LaunchServices.Facts(3, 2, 1, 0);
        for (LaunchServices.Stage stage : LaunchServices.Stage.values()) {
            LaunchServices.run(stage, facts);
        }

        assertEquals(List.of("initialize", "beginScanning", "completeScan", "onLoad", "transformers"), called,
                "阶段次序必须与上游逐字一致");
        List<String> lines = LaunchServices.evidenceLines();
        assertEquals(10, lines.size(), "五个阶段各一行阶段行 + 每个服务一行: " + lines);
        assertTrue(lines.get(0).startsWith("launch-service phase=INITIALIZE"), "第一行是 INITIALIZE: " + lines);
        assertTrue(lines.get(8).startsWith("launch-service phase=TRANSFORMERS"), "最后一段是 TRANSFORMERS: " + lines);
        assertTrue(lines.get(9).contains("service=probe") && lines.get(9).contains("state=OK"),
                "服务行要点名与结局: " + lines);
    }

    @Test
    void aThrowingServiceDoesNotSwallowTheNextStages() {
        LaunchServices.install(List.of(
                new LaunchServices.Service() {
                    @Override
                    public String name() {
                        return "broken";
                    }

                    @Override
                    public void initialize(LaunchServices.Facts facts) {
                        throw new IllegalStateException("u314: service exploded");
                    }
                },
                new LaunchServices.Service() {
                    @Override
                    public String name() {
                        return "healthy";
                    }

                    @Override
                    public void completeScan(LaunchServices.Facts facts) {
                        // 只为证明后面阶段照旧推进；断言看台账。
                    }
                }));

        LaunchServices.Facts facts = new LaunchServices.Facts(1, 1, 0, 0);
        LaunchServices.run(LaunchServices.Stage.INITIALIZE, facts);
        LaunchServices.run(LaunchServices.Stage.COMPLETE_SCAN, facts);

        List<String> lines = LaunchServices.evidenceLines();
        assertTrue(lines.stream().anyMatch(line -> line.contains("service=broken") && line.contains("state=FAILED")),
                "抛出的服务要留失败行: " + lines);
        assertTrue(lines.stream().anyMatch(line -> line.contains("service=healthy") && line.contains("state=OK")),
                "其余服务与后续阶段照旧推进: " + lines);
    }

    @Test
    void nonClientTargetFallsBackToDummyWithoutAnError() {
        EarlyWindow.load("unimuteserver", new String[0], List.of());

        assertEquals(EarlyWindow.State.DUMMY, EarlyWindow.state(), "不是客户端目标 ⇒ 空实现（上游同样语义）");
        assertNull(EarlyWindow.provider(), "空实现态没有 provider");
        assertTrue(EarlyWindow.evidenceLines().get(1).contains("state=DUMMY"), "要写清是哪一档: "
                + EarlyWindow.evidenceLines());
        // tick 在空实现态也必须可调：调用方不用判空。
        EarlyWindow.ticker().run();
    }

    @Test
    void aProviderIsInitializedOnceAndHandoffStillReportsItsCode() {
        int[] initialized = {0};
        EarlyWindow.Provider provider = new EarlyWindow.Provider() {
            @Override
            public String name() {
                return "probewindow";
            }

            @Override
            public Runnable initialize(String[] arguments) {
                initialized[0]++;
                return () -> {};
            }

            @Override
            public long setupMinecraftWindow(
                    java.util.function.IntSupplier width,
                    java.util.function.IntSupplier height,
                    java.util.function.Supplier<String> title,
                    java.util.function.LongSupplier monitor) {
                throw new AssertionError("交接不可用时不许被调到：那说明有人假装交接成功了");
            }
        };

        EarlyWindow.load("unimuteclient", new String[0], List.of(provider));

        assertEquals(1, initialized[0], "initialize 只调一次");
        assertEquals(EarlyWindow.State.READY, EarlyWindow.state(), "选中了 provider 就是 READY");
        assertEquals(EarlyWindow.HANDOFF_UNAVAILABLE, EarlyWindow.handoffCode(),
                "交接点在原版 Window 构造器里（313 的补丁面）：必须给码，不许返回「可用」");
        assertTrue(EarlyWindow.evidenceLines().stream()
                        .anyMatch(line -> line.contains("state=READY") && line.contains("handoff=unavailable")),
                "台账要同时写出状态与交接不可用: " + EarlyWindow.evidenceLines());
    }

    @Test
    void aProviderThatFailsToStartDoesNotKillTheLaunch() {
        EarlyWindow.load("unimuteclient", new String[0], List.of(new EarlyWindow.Provider() {
            @Override
            public String name() {
                return "brokenwindow";
            }

            @Override
            public Runnable initialize(String[] arguments) {
                throw new IllegalStateException("u314: no GL here");
            }

            @Override
            public long setupMinecraftWindow(
                    java.util.function.IntSupplier width,
                    java.util.function.IntSupplier height,
                    java.util.function.Supplier<String> title,
                    java.util.function.LongSupplier monitor) {
                return 0L;
            }
        }));

        assertEquals(EarlyWindow.State.DUMMY, EarlyWindow.state(), "起不来就退回空实现，不把启动打死");
        assertTrue(EarlyWindow.evidenceLines().stream().anyMatch(line -> line.contains("state=FAILED")),
                "失败要留行并带原因: " + EarlyWindow.evidenceLines());
    }
}
