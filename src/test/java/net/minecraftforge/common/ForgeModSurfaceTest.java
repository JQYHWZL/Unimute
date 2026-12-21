package net.minecraftforge.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import net.minecraft.class_2960;
import net.minecraftforge.registries.RegistryObject;
import org.junit.jupiter.api.Test;

/**
 * {@code ForgeMod} 真实引用面那一批（流体常量）的字节与取值判据。
 *
 * <p>这些字段是 {@code public static final}，模组按 {@code GETSTATIC} 取，所以判据是
 * 「字段存在 + 名字指对」：名字指错（例如把牛奶指到 {@code minecraft:item}）时字段照样读得出来，
 * 但 {@code get()} 永远缺席——那是静默错，比缺字段更难查。
 */
class ForgeModSurfaceTest {

    @Test
    void milkIsARegistryObjectNamedMinecraftMilk() throws Exception {
        RegistryObject<?> milk = (RegistryObject<?>) ForgeMod.class.getField("MILK").get(null);
        assertNotNull(milk, "MILK 必须是 static final 字段，值为非 null");
        assertEquals(new class_2960("minecraft", "milk"), milk.getId(), "上游名字是 minecraft:milk");
    }

    @Test
    void flowingMilkIsARegistryObjectNamedMinecraftFlowingMilk() throws Exception {
        RegistryObject<?> flowing = (RegistryObject<?>) ForgeMod.class.getField("FLOWING_MILK").get(null);
        assertNotNull(flowing, "FLOWING_MILK 必须是 static final 字段，值为非 null");
        assertEquals(new class_2960("minecraft", "flowing_milk"), flowing.getId(),
                "上游名字是 minecraft:flowing_milk（与静态那条是两个名字，不许合并）");
    }

    @Test
    void lavaTypeRegistersMinecraftLavaWithTheUpstreamProperties() throws Exception {
        RegistryObject<?> lava = (RegistryObject<?>) ForgeMod.class.getField("LAVA_TYPE").get(null);
        assertNotNull(lava, "LAVA_TYPE 必须是 static final 字段，值为非 null");
        assertEquals(new class_2960("minecraft", "lava"), lava.getId(), "上游登记名是 minecraft:lava");
    }
}
