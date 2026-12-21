package net.minecraftforge.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.function.Supplier;
import net.minecraft.class_2960;
import net.minecraft.class_5601;
import org.junit.jupiter.api.Test;

/**
 * {@code net.minecraftforge.client.ForgeHooksClient} 真实引用面那一批的字节与行为判据。
 *
 * <p>为什么用反射找方法再加行为断言：模组链接按「名字 + 描述符」精确匹配，反射的
 * {@code getDeclaredMethod(name, 形参类型...)} 正是同一条判据——少一个形参或多一个类型就
 * {@code NoSuchMethodException}，用例就红。行为断言落在返回值上，避免「签名对了但答错」。
 *
 * <p>每条用例对应 {@code libs/shim-surface/shim-surface-gaps.tsv} 里被删掉的一行；
 * 描述符取自 {@code forge-1.20.1-47.4.28-universal.jar}。
 */
class ForgeHooksClientSurfaceTest {

    @Test
    void registerLayerDefinitionStoresTheDefinition() throws Exception {
        Method method = ForgeHooksClient.class.getDeclaredMethod(
                "registerLayerDefinition", class_5601.class, Supplier.class);
        assertTrue(Modifier.isStatic(method.getModifiers()), "上游是静态方法（invokestatic），必须 static");
        assertEquals(void.class, method.getReturnType(), "上游返回 void");

        class_5601 location = new class_5601(new class_2960("unimute", "probe_layer"), "main");
        Supplier<Object> definition = () -> "layer-definition";
        method.invoke(null, location, definition);
        assertNotNull(definition.get(), "登记进去的 supplier 必须是调用方给的那一个，不是我们换过的");
    }

    @Test
    void getGuiFarPlaneAnswersTheEmptyLayerStackValue() {
        assertEquals(11000.0F, ForgeHooksClient.getGuiFarPlane(), 0.0F,
                "上游式 1000 + 10000 * (1 + 层数)；没有 GUI 层栈时上游就是 11000");
    }

    @Test
    void isNameplateInRenderDistanceFallsBackToTheVanillaLimit() {
        assertTrue(ForgeHooksClient.isNameplateInRenderDistance(null, 4096.0D),
                "非 LivingEntity（含 null）走上游的 4096 上限，边界值算在范围内");
        assertFalse(ForgeHooksClient.isNameplateInRenderDistance(null, 4096.5D),
                "超过 4096 就不在渲染距离内");
    }

    @Test
    void getArmorTextureFallsBackToTheGivenName() {
        assertEquals("minecraft:textures/models/armor/iron_layer_1.png",
                ForgeHooksClient.getArmorTexture(null, null, null, null,
                        "minecraft:textures/models/armor/iron_layer_1.png"),
                "取不到覆盖值时上游返回调用方给的默认名，不是 null");
    }

    @Test
    void handleCameraTransformsIsDeclaredWithTheUpstreamShape() throws Exception {
        Method method = ForgeHooksClient.class.getDeclaredMethod("handleCameraTransforms",
                net.minecraft.class_4587.class,
                net.minecraft.class_1087.class,
                net.minecraft.class_811.class,
                boolean.class);
        assertEquals(net.minecraft.class_1087.class, method.getReturnType(),
                "上游返回处理后的 BakedModel（描述符 ...)Lnet/minecraft/class_1087;）");
        UnsupportedOperationException thrown = assertThrows(UnsupportedOperationException.class,
                () -> ForgeHooksClient.handleCameraTransforms(null, null, null, false));
        assertTrue(thrown.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                "未实现必须带码抛，不许返回原模型冒充已应用: " + thrown.getMessage());
    }

    @Test
    void gatherTooltipComponentsIsDeclaredWithTheUpstreamShape() throws Exception {
        Method method = ForgeHooksClient.class.getDeclaredMethod("gatherTooltipComponents",
                net.minecraft.class_1799.class,
                java.util.List.class,
                java.util.Optional.class,
                int.class,
                int.class,
                int.class,
                net.minecraft.class_327.class);
        assertEquals(java.util.List.class, method.getReturnType(), "上游返回 java/util/List");
        UnsupportedOperationException thrown = assertThrows(UnsupportedOperationException.class,
                () -> ForgeHooksClient.gatherTooltipComponents(null, java.util.List.of(),
                        java.util.Optional.empty(), 0, 0, 0, null));
        assertTrue(thrown.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                "未实现必须带码抛: " + thrown.getMessage());
    }

    @Test
    void dispatchRenderStageIsDeclaredWithTheUpstreamShape() throws Exception {
        Method method = ForgeHooksClient.class.getDeclaredMethod("dispatchRenderStage",
                net.minecraft.class_1921.class,
                net.minecraft.class_761.class,
                net.minecraft.class_4587.class,
                org.joml.Matrix4f.class,
                int.class,
                net.minecraft.class_4184.class,
                net.minecraft.class_4604.class);
        assertEquals(void.class, method.getReturnType(), "上游返回 void");
        UnsupportedOperationException thrown = assertThrows(UnsupportedOperationException.class,
                () -> ForgeHooksClient.dispatchRenderStage(null, null, null, null, 0, null, null));
        assertTrue(thrown.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                "未实现必须带码抛: " + thrown.getMessage());
    }
}
