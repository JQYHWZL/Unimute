package net.minecraftforge.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import net.minecraftforge.registries.RegistryObject;
import org.junit.jupiter.api.Test;

/**
 * {@code ForgeMod} 真实引用面那一批（流体常量）的字节判据。
 *
 * <p>这些字段是 {@code public static final}，模组按 {@code GETSTATIC} 取，所以判据落在
 * <b>字段存在 + 擦除后类型 + static final</b> 上：类型写错（例如声明成 {@code IForgeRegistry}）时，
 * 模组那条 {@code RegistryObject.get()} 在链接期就 {@code NoSuchFieldError}，与「没有这个字段」同一族。
 *
 * <p><b>为什么不去读字段的值</b>：本用例只做 {@code getField}，不触发 {@code ForgeMod} 的类初始化——
 * 初始化里要建 {@code ResourceLocation}（{@code new class_2960(...)} 与 {@code RegistryObject.create} 的
 * 解引用），而测试源里那份 {@code net.minecraft.class_2960} 影子桩是冻结文件、只实现 {@code toString()}
 * （见 {@code TestStubsMustNotShadowTheVanillaJarTest} 的 ACCEPTED 条目）。取值层的验证留给真实语料跑。
 */
class ForgeModSurfaceTest {

    @Test
    void lavaTypeIsAPublicStaticFinalRegistryObject() throws Exception {
        Field lava = ForgeMod.class.getField("LAVA_TYPE");
        assertEquals(RegistryObject.class, lava.getType(),
                "上游字段描述符是 Lnet/minecraftforge/registries/RegistryObject;（泛型参数擦除后就是这个类）");
        assertTrue(Modifier.isStatic(lava.getModifiers()), "上游 access=25：必须 static");
        assertTrue(Modifier.isFinal(lava.getModifiers()), "上游 access=25：必须 final");
    }
}
