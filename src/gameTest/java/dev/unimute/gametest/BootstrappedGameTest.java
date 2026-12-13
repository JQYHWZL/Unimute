package dev.unimute.gametest;

import net.minecraft.class_155;
import net.minecraft.class_2966;
import org.junit.jupiter.api.BeforeAll;

/**
 * 带真原版类型的用例共用的环境初始化：碰注册表之前必须先把游戏 bootstrap 起来。
 *
 * <p><b>为什么必须集中一处</b>：{@code class_7923}（Registries）在 {@code <clinit>} 里就调
 * {@code class_2966}（Bootstrap）的校验，没 bootstrap 时抛
 * {@code IllegalArgumentException: Not bootstrapped}，而它会从任意一条碰 {@code class_1799}
 * （ItemStack）之类的断言里炸出来——症状指向用例，根因在环境。放在基类里，下一个套件不会再踩同一个坑。
 *
 * <p>{@code class_2966.method_12851()} 自带幂等 guard（已 bootstrap 就直接返回），
 * 所以多个套件各自继承本类、各自触发 {@code @BeforeAll} 时不会二次初始化注册表，
 * 也不必在这里再加一层「只跑一次」的标记。
 */
public abstract class BootstrappedGameTest {

    /**
     * 版本探测 + 注册表 bootstrap。
     *
     * <p>两条的顺序照原版启动：先 {@code class_155.method_36208()}（tryDetectVersion）把游戏版本填进
     * {@code SharedConstants}，再 {@code class_2966.method_12851()}（bootStrap）建注册表。
     */
    @BeforeAll
    static void bootstrapGameRegistries() {
        class_155.method_36208();
        class_2966.method_12851();
    }
}
