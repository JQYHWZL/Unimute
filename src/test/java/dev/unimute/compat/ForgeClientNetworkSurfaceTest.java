package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.class_2960;
import net.minecraftforge.client.model.generators.IGeneratedBlockState;
import net.minecraftforge.network.ServerStatusPing;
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
    void serverStatusPingIsAValueObject() {
        class_2960 channel = new class_2960("unimute", "probe");
        ServerStatusPing.ChannelData data = new ServerStatusPing.ChannelData(channel, "1", true);
        ServerStatusPing ping = new ServerStatusPing(Map.of(channel, data), Map.of("unimute", "0.1"), 3, false);

        assertEquals(1, ping.channels().size());
        assertEquals("0.1", ping.mods().get("unimute"));
        assertEquals(3, ping.getFMLNetworkVersion());
        assertFalse(ping.isTruncated());
        assertTrue(data.required());
        assertEquals("1", data.version());
        assertEquals(channel, data.res());

        ServerStatusPing same = new ServerStatusPing(Map.of(channel, data), Map.of("unimute", "0.1"), 3, false);
        assertEquals(ping, same, "同内容即相等");
        assertEquals(ping.hashCode(), same.hashCode());
        assertNotEquals(ping, new ServerStatusPing(Map.of(), Map.of(), 3, false), "通道不同就不相等");
    }

    @Test
    void pathPackResourcesResolvesUnderItsRoot() {
        Path root = Path.of("build", "pak");
        PathPackResources pack = new PathPackResources("unimute", false, root);
        assertEquals(root, pack.getSource());
        assertEquals(root.resolve("assets").resolve("unimute"), pack.resolve("assets", "unimute"),
                "resolve 按段拼到根下");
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

}
