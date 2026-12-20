package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import net.minecraftforge.client.model.generators.IGeneratedBlockState;
import net.minecraftforge.resource.PathPackResources;
import org.junit.jupiter.api.Test;

/**
 * forge 批次 5b：客户端事件的两枚嵌套类型、{@code ServerStatusPing}、{@code PathPackResources}、
 * {@code IGeneratedBlockState}、{@code RenderTypeHelper} 与握手/资源包的窄面。
 *
 * <p>语料里真实被调用的只有 {@code PathPackResources(String, boolean, Path)}（2 处）与
 * {@code RenderTypeHelper#getEntityRenderType(...)}（1 处），其余是类型引用。
 */
class ForgeClientNetworkSurfaceTest {

    @Test
    void pathPackResourcesResolvesUnderItsRoot() {
        Path root = Path.of("build", "pak");
        PathPackResources pack = new PathPackResources("unimute", false, root);
        assertEquals(root, pack.getSource());
        assertEquals(root.resolve("assets").resolve("unimute"),
                (Path) protectedCall(pack, "resolve", new Class<?>[] {String[].class},
                        (Object) new String[] {"assets", "unimute"}),
                "resolve 按段拼到根下（上游把它定成 protected，测试包不同 → 反射碰它）");
        assertTrue(pack.toString().contains("unimute"));
        assertThrows(IllegalArgumentException.class, () -> new PathPackResources(" ", false, root),
                "空包名当场拒（否则它在资源列表里无法被点名）");
    }

    @Test
    void generatedBlockStateIsAnInterfaceWithToJson() {
        IGeneratedBlockState state = new IGeneratedBlockState() {
            @Override
            public JsonObject toJson() {
                JsonObject json = new JsonObject();
                json.addProperty("variants", "");
                return json;
            }
        };
        assertEquals("", state.toJson().get("variants").getAsString());
    }


    /** 上游把这个成员定成 `protected`，测试包不同 → 按上游形态只能用反射碰它。 */
    private static Object protectedCall(Object target, String name, Class<?>[] types, Object... args) {
        try {
            java.lang.reflect.Method method = target.getClass().getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (ReflectiveOperationException unreachable) {
            throw new IllegalStateException(name + " 反射调用失败", unreachable);
        }
    }
}
