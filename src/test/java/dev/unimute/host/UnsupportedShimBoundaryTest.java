package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 明确不支持的垫片子树不许被端上桌：{@code org/spongepowered/asm/launch/**} 来自第三方 mixin 包，
 * 引用的是 1.12 时代的 {@code net/minecraft/launchwrapper/**}，1.20.1 根本没有那些类。
 *
 * <p>端上去的后果不是「不工作」，是**必然在链接期炸**——那会让一个注定失败的入口看起来像受支持。
 * 剔掉之后，模组来要这类名，得到的是点名类名的 {@code HOST_CLASS_ABSENT}，那是正确的失败形态。
 *
 * <p>两条一起断言，缺一条这条边界就可能是「把整族都剔了」：
 * ① 那一子树一个字节都不端；② 同族其它垫片（{@code org/spongepowered/asm/mixin/**}）照旧由我们定义。
 */
class UnsupportedShimBoundaryTest {

    private static final Path CLIENT_JAR = RealHostInputs.clientJar();
    private static final Path MAPPINGS = RealHostInputs.mappings();
    private static final Path MIXIN_JAR = RealHostInputs.mixinJar();

    private static final String TWEAKER = "org.spongepowered.asm.launch.MixinTweaker";
    private static final String MIXIN_ANNOTATION = "org.spongepowered.asm.mixin.Mixin";

    @Test
    void launchWrapperShimsAreNotServed() throws Exception {
        assumeRealJars();
        Map<String, byte[]> exclusive = HostClassLoader.readExclusiveLibraryClasses(List.of(MIXIN_JAR));
        assertFalse(exclusive.isEmpty(), "混入包本身有独占包前缀的类，这份集会空说明读的时候就已经错了");
        for (String internal : exclusive.keySet()) {
            assertFalse(internal.startsWith("org/spongepowered/asm/launch/"),
                    "1.20.1 不存在 launchwrapper，这一子树不许被端上桌: " + internal);
        }
        assertTrue(exclusive.keySet().stream().anyMatch(name -> name.startsWith("org/spongepowered/asm/mixin/")),
                "同族其它垫片照旧要在（否则就是把整族都剔了）: " + exclusive.keySet().size() + " 个类");
    }

    /** 模组来要那一族时，得到的是点名类名的 {@code HOST_CLASS_ABSENT}，不是一次注定失败的链接。 */
    @Test
    void askingForTheTweakerFailsWithTheClassName() throws Exception {
        assumeRealJars();
        try (HostClassLoader loader = HostClassLoader.openRemapped(
                CLIENT_JAR, Map.of(), IntermediaryNames.load(MAPPINGS, CLIENT_JAR), List.of(MIXIN_JAR))) {
            ClassNotFoundException refused = assertThrows(
                    ClassNotFoundException.class, () -> loader.loadClass(TWEAKER),
                    "1.12 时代的 tweaker 入口在 1.20.1 不存在，必须带码拒绝而不是定义一份注定链接失败的字节");
            assertTrue(refused.getMessage().contains(TWEAKER),
                    "拒绝要点名类名，读的人才知道差的是哪一个: " + refused.getMessage());
            assertNotNull(loader.loadClass(MIXIN_ANNOTATION).getName(),
                    "同族垫片（注解）必须仍然可以定义: " + MIXIN_ANNOTATION);
        }
    }

    /**
     * 三样输入缺任一就红——**包括混入包**。
     *
     * <p>混入包曾经是唯一取不到的那样（不在原版版本 json 里、仓里也没有），只能以痕迹 skip 存在。
     * 现在 {@code scripts/fetch-mojang-inputs.sh} 按登记的 sha256 把它抓进
     * {@code build/mojang-inputs/libraries}（{@code LOADER_LIBRARIES}，坐标与哈希取自
     * {@code libs/shim-upstream-surface-*.properties}），所以它不再是「取不到的东西」，
     * 也就不再允许以 skip 存在（UNIM-204 G-2/G-1）。
     */
    private static void assumeRealJars() {
        RealHostInputs.requireWithMixin();
    }
}
