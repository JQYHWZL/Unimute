package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * refmap 的类改名表必须能从**成员条目**里推出来：类名与成员要来自同一侧。
 *
 * <p>来由是真实制品锚（`fabric-rendering-v1-0.92.12`，见 `handoffs/refmap-direction-evidence.md`）：
 * 那份 refmap 只有成员条目，键里带源侧 yarn owner、值里带靶侧 owner：
 *
 * <pre>
 * "Lnet/minecraft/client/render/WorldRenderer;reload()V" -> "Lnet/minecraft/class_761;method_3279()V"
 * </pre>
 *
 * 而类改名表此前只认「裸类名条目」，于是类名停在 `WorldRenderer`（yarn）、成员却是 `method_3279`（intermediary），
 * 最终报出 `WorldRenderer#method_3279` 这种两边各取一半的目标。
 *
 * <p>两个方向：成员条目能推出类改名（本笔修的）；显式裸类名条目优先，不被成员条目覆盖。
 */
class RefMapClassFromMemberEntriesTest {

    private static final String MIXIN = "net.fabricmc.fabric.mixin.client.rendering.WorldRendererMixin";

    @Test
    void classRenameIsDerivedFromMemberEntriesWhenNoBareEntryExists() throws Exception {
        String json = """
                {
                  "mappings": {
                    "%s": {
                      "Lnet/minecraft/client/render/WorldRenderer;reload()V":
                        "Lnet/minecraft/class_761;method_3279()V"
                    }
                  },
                  "data": { "named:intermediary": {} }
                }
                """.formatted(MIXIN.replace('.', '/'));

        RefMap refMap = RefMap.parse(json.getBytes(StandardCharsets.UTF_8));

        assertEquals(
                "net.minecraft.class_761",
                refMap.renameClass(MIXIN, "net.minecraft.client.render.WorldRenderer"),
                "成员条目的键里有源侧 owner、值里有靶侧 owner，类改名必须从这里推出来（否则报出两边各取一半的目标）");
    }

    @Test
    void anExplicitBareClassEntryStillWins() throws Exception {
        String json = """
                {
                  "mappings": {
                    "%s": {
                      "net.minecraft.client.render.WorldRenderer": "net/minecraft/class_9999",
                      "Lnet/minecraft/client/render/WorldRenderer;reload()V":
                        "Lnet/minecraft/class_761;method_3279()V"
                    }
                  },
                  "data": { "named:intermediary": {} }
                }
                """.formatted(MIXIN.replace('.', '/'));

        RefMap refMap = RefMap.parse(json.getBytes(StandardCharsets.UTF_8));

        assertEquals(
                "net.minecraft.class_9999",
                refMap.renameClass(MIXIN, "net.minecraft.client.render.WorldRenderer"),
                "显式裸类名条目是制品直接写的对照，成员条目推出的那一条不许覆盖它");
    }
}
