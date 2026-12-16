package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1 的 NeoForge 入口点参数类型**不许**出现 {@code net/neoforged}：那是 1.21 线的包名。
 *
 * <p>为什么这条判据单独存在：1.20.1 的 NeoForge 与 Forge 共用 {@code net.minecraftforge.**}
 * （{@code net/minecraftforge/eventbus/api/IEventBus.class} 在 1.20.1 世代的 {@code eventbus-6.0.5.jar}、
 * {@code net/minecraftforge/fml/ModContainer.class} 在 {@code fmlcore-1.20.1-47.4.28.jar}；真实制品
 * {@code geckolib-neoforge-1.20.1-4.4.9.jar} 全件 {@code Lnet/neoforged/} 引用为 0），而
 * {@code net/neoforged/**} 是 1.21 线（{@code cloth-config-15.0.140-neoforge.jar} 里 91 个类引用它）。
 *
 * <p>写错的后果不是「多认识一个类型」，而是**正常模组的入口点参数被我们判成不知道的类型**，
 * 于是整个构造函数被拒——玩家看到的是「加载器不认识这个模组」，而模组是对的。
 *
 * <p>判据卡在声明源 {@link NeoForgeEntrypointArguments#SUPPLIED_TYPES} 上（预检与运行时都只读它），
 * 不卡在某个字符串常量上：换名字时只要还留在 1.21 的包名前缀里，这条就红。
 */
class NeoForgeEntrypointTypeNamesTest {

    private static final String WRONG_LINE_PREFIX = "net/neoforged/";

    @Test
    void theSuppliedTypesOf1201StayOnTheForgePackages() {
        List<String> wrong = NeoForgeEntrypointArguments.SUPPLIED_TYPES.stream()
                .filter(type -> type.startsWith(WRONG_LINE_PREFIX))
                .toList();
        assertEquals(List.of(), wrong,
                "1.20.1 的 NeoForge 入口点参数不许用 net/neoforged（那是 1.21 线的包名）：" + wrong);
        assertTrue(NeoForgeEntrypointArguments.SUPPLIED_TYPES.stream()
                        .allMatch(type -> type.startsWith("net/minecraftforge/")),
                "两个句柄都该在 net/minecraftforge 下，实际 " + NeoForgeEntrypointArguments.SUPPLIED_TYPES);
    }

    @Test
    void theBusAndTheContainerNameTheTypesThatUpstreamBytesDeclare() {
        assertEquals("net/minecraftforge/eventbus/api/IEventBus", NeoForgeEntrypointArguments.EVENT_BUS,
                "上游字节：1.20.1 世代 eventbus-6.0.5.jar 里就这个条目名");
        assertEquals("net/minecraftforge/fml/ModContainer", NeoForgeEntrypointArguments.MOD_CONTAINER,
                "上游字节：fmlcore-1.20.1-47.4.28.jar 里就这个条目名");
        assertFalse(NeoForgeEntrypointArguments.SUPPLIED_TYPES.isEmpty(), "声明源不许为空：空了就等于所有带参入口点都被拒");
    }
}
