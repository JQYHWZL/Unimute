package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.MappingProfile;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * refmap 里<b>上游 AP 真的会写</b>、我们此前记成「读不懂」的那几种条目：四种形态逐条钉住。
 *
 * <p>来由（1.20.1 语料 45 件实测，12 件制品因此背 {@code METADATA_KEY_UNSUPPORTED}）：
 *
 * <ul>
 *   <li>{@code <init> -> <init>}（create、Steam_Rails、porting_lib…）：构造器名不改的 identity 对照；</li>
 *   <li>{@code LONG_CROSS -> LONG_CROSS:L…VoxelShape;}（Steam_Rails）：字段名以 {@code L} 开头，
 *       被 {@code L<class>;member} 的判据按首字母吞掉；</li>
 *   <li>{@code Lnet/…/ProfiledResourceReload;<init> -> net/minecraft/class_4010}（fabric-resource-loader-v0）：
 *       {@code @At("NEW")} 落点的<b>类级</b>对照（上游 {@code remapNewTarget}，值是裸类名）；</li>
 *   <li>{@code (Ljava/util/List;…)L…DataPackSettings; -> (Ljava/util/List;…)L…class_5359;}（同上）：
 *       构造器描述符的 NEW 落点，值是整串替换后的描述符。</li>
 * </ul>
 *
 * <p>四项都按上游语义读出来（不是「放行」）：identity 查得到自己、字段条目进成员表、两种 NEW 落点进类改名表，
 * 描述符写法另外按原文进成员表；真正读不懂的值（{@code "???"}）照旧记账。
 */
class RefMapUnreadableFormsTest {

    private static final String MIXIN = "me/example/mixin/AccessorMixin";

    private static RefMap refMap(String json) throws Exception {
        return RefMap.parse(
                json.getBytes(StandardCharsets.UTF_8), SrgMapping.shared(), MappingProfile.minecraft1201());
    }

    @Test
    void initIdentityEntryResolvesItselfInsteadOfBeingUnreadable() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "%s": {
                      "<init>": "<init>"
                    }
                  }
                }
                """.formatted(MIXIN));

        assertEquals(List.of(), map.unreadableValues(), "identity 对照是合法 refmap 值：" + map.unreadableValues());
        RefMap.Resolved resolved = map.resolve(MIXIN, "<init>");
        assertEquals("<init>", resolved == null ? null : resolved.member(), "构造器名不改：查得到自己");
    }

    @Test
    void fieldWhoseNameStartsWithLIsStillAFieldEntry() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "%s": {
                      "LONG_CROSS": "LONG_CROSS:Lnet/minecraft/world/phys/shapes/VoxelShape;",
                      "LONG_ORTHO": "LONG_ORTHO:Lnet/minecraft/world/phys/shapes/VoxelShape;"
                    }
                  }
                }
                """.formatted(MIXIN));

        assertEquals(List.of(), map.unreadableValues(), "字段名以 L 开头不是「L<class>;member」形态：" + map.unreadableValues());
        assertEquals("LONG_CROSS:Lnet/minecraft/world/phys/shapes/VoxelShape;",
                map.resolve(MIXIN, "LONG_CROSS").member(), "字段条目要能按原名查到");
        assertFalse(map.hasClassRenames(), "字段值不是类名，不许顺手写进类改名表：" + map.unreadableValues());
    }

    @Test
    void constructorSelectorClassMappingRenamesTheClassWithoutBecomingAMember() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "net/fabricmc/fabric/mixin/resource/loader/SimpleResourceReloadMixin": {
                      "Lnet/minecraft/resource/ProfiledResourceReload;<init>": "net/minecraft/class_4010"
                    }
                  }
                }
                """);

        assertEquals(List.of(), map.unreadableValues(), "NEW 落点的类级对照是合法值：" + map.unreadableValues());
        assertEquals("net.minecraft.class_4010",
                map.renameClass("net.fabricmc.fabric.mixin.resource.loader.SimpleResourceReloadMixin",
                        "net.minecraft.resource.ProfiledResourceReload"),
                "值里那个类就是这个类运行期的名字");
        assertNull(map.resolve("net/fabricmc/fabric/mixin/resource/loader/SimpleResourceReloadMixin",
                        "Lnet/minecraft/resource/ProfiledResourceReload;<init>"),
                "类名不是成员名：不许把它收进成员表（否则成员翻译会把类名当成员交下去）");
    }

    @Test
    void constructorDescriptorNewTargetKeepsItsWholeTextRemapAndTheClassRename() throws Exception {
        String key = "(Ljava/util/List;Ljava/util/List;)Lnet/minecraft/resource/DataPackSettings;";
        String value = "(Ljava/util/List;Ljava/util/List;)Lnet/minecraft/class_5359;";
        RefMap map = refMap("""
                {
                  "mappings": {
                    "net/fabricmc/fabric/mixin/resource/loader/TestServerMixin": {
                      "%s": "%s"
                    }
                  }
                }
                """.formatted(key, value));

        assertEquals(List.of(), map.unreadableValues(), "构造器描述符的 NEW 落点对照是合法值：" + map.unreadableValues());
        RefMap.Resolved resolved =
                map.resolve("net/fabricmc/fabric/mixin/resource/loader/TestServerMixin", key);
        assertEquals(value, resolved == null ? null : resolved.member(),
                "运行期是把整条描述符换掉，原文必须查得到（NEW 落点按返回类型认类）");
        assertEquals("net.minecraft.class_5359",
                map.renameClass("net.fabricmc.fabric.mixin.resource.loader.TestServerMixin",
                        "net.minecraft.resource.DataPackSettings"),
                "返回类型那个类同样进了类改名表");
    }

    @Test
    void genuinelyBrokenValueIsStillRecorded() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "%s": {
                      "mystery": "???"
                    }
                  }
                }
                """.formatted(MIXIN));

        assertEquals(1, map.unreadableValues().size(), "形态确实坏掉的值仍要逐条记账：不许为了清零而放宽判据");
        assertTrue(map.unreadableValues().get(0).contains("mystery"), () -> map.unreadableValues().toString());
    }
}
