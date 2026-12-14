package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;
import java.security.CodeSource;
import org.junit.jupiter.api.Test;

/**
 * 钩子目标必须是**原版字节**，不是我们自己的同名垫片。
 *
 * <p><b>为什么要有这条</b>：`ModelBakeryHook` 要打的是原版 `net.minecraft.class_1088`
 * （`ModelBakery`）。只要这一族里有人「顺手」提供了同 FQN 的类，类加载解析到它，钩子就会打在
 * 我们自己的假实现上——注入「成功」、`APPLIED` 上涨、行为却是错的，而且报错会落在离真相很远的地方。
 * 判据不能是「类取到了」，只能是「字节来自哪」。
 *
 * <p><b>这条判据在什么输入上会红</b>：
 * <ul>
 *   <li>`class_1088` 的 `CodeSource` 为空（没有域，来源不可知）→ 红；</li>
 *   <li>来源文件名不是原版派生的两份之一（`minecraft-1.20.1-intermediary.jar` /
 *       `minecraft-1.20.1-intermediary-forge-widened.jar`）→ 红。落进 `build/classes/...`、
 *       垫片目录或任何 `net/fabricmc/**` 产物都算红：那说明钩子打在了我们自己的实现上。</li>
 * </ul>
 */
class VanillaProvenanceGameTest {

    /** 原版 `ModelBakery`；`ModelBakeryHook` 的注入目标。 */
    private static final String MODEL_BAKERY = "net.minecraft.class_1088";

    /** 允许的两份来源：仓里 vendored 的原版派生 jar，与由它加宽出来的构建产物。 */
    private static final String[] VANILLA_DERIVED = {
        "minecraft-1.20.1-intermediary.jar", "minecraft-1.20.1-intermediary-forge-widened.jar"
    };

    @Test
    void modelBakeryComesFromTheVanillaDerivedJar() throws Exception {
        Class<?> bakery = Class.forName(MODEL_BAKERY, false, getClass().getClassLoader());
        CodeSource source = bakery.getProtectionDomain().getCodeSource();
        assertNotNull(source, "class_1088 没有 CodeSource：来源不可知，不许当成「原版」放行");
        URL location = source.getLocation();
        assertNotNull(location, "class_1088 的 CodeSource 没有 location：来源不可知");
        String path = location.getPath().replace('\\', '/');
        boolean vanilla = false;
        for (String allowed : VANILLA_DERIVED) {
            if (path.endsWith(allowed)) {
                vanilla = true;
                break;
            }
        }
        assertTrue(
                vanilla,
                () -> "钩子目标必须来自原版派生 jar，实际来源是 " + path
                        + "；落在我们的构建产物或垫片目录里，说明 ModelBakeryHook 打在了自己的假实现上");
        System.out.println("vanilla-provenance target=" + MODEL_BAKERY + " codeSource=" + location);
    }
}
