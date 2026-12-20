package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 侧别语义在两种描述符格式里必须给出同一个结论：{@code side} 是「这条依赖在哪一侧才检查」，
 * 不是一个可以按方言各判一次的字段。
 *
 * <p>2026-12-20 之前的真形态（同一份语义、两套判据）：
 *
 * <ul>
 *   <li>{@code META-INF/mods.toml}（Forge）：承载成 {@code SideDeclaration}，转换器据此判模组侧别；</li>
 *   <li>{@code META-INF/neoforge.mods.toml}（NeoForge）：记成<b>未映射声明</b>
 *       （{@code LOADER_DEFECT}），经缺口台账无码落到 {@code UNMAPPED_DECLARATIONS}，<b>整件拒绝</b>。</li>
 * </ul>
 *
 * <p>于是同一个模组、同一份依赖声明，只因为描述符换个文件名，就从「装得上」变成「被拒」。
 * 改后：取值判据与结构化读写只有一处（{@link DependencyMappingResult#sideDeclaration}），
 * 两种方言都承载。本类逐条比对两份结果，任何一边退回「未映射」都会红。
 */
class DependencySideParityTest {

    private static final String SIDEDEPENDENCY = """
            modId = "jei"
            mandatory = false
            versionRange = "[15,)"
            side = "CLIENT"
            """;

    @Test
    void theSameSideDeclarationIsCarriedInBothDescriptorFormats() {
        DependencyMappingResult forge = new ForgeModsToml().parse("""
                modLoader="javafml"
                loaderVersion="[47,)"
                license="MIT"

                [[mods]]
                modId="examplemod"
                version="1.0.0"

                [[dependencies.examplemod]]""" + "\n" + SIDEDEPENDENCY);

        DependencyMappingResult neo = new NeoForgeModsToml().parse("""
                modLoader="javafml"
                loaderVersion="[1,)"
                license="MIT"

                [[dependencies.examplemod]]
                modId = "jei"
                type = "optional"
                versionRange = "[15,)"
                side = "CLIENT"
                """);

        assertTrue(forge.complete(), () -> "Forge 那份不该有未映射: " + forge.unmapped());
        assertTrue(neo.complete(), () -> "NeoForge 那份同样不该有未映射（改前这里就是缺陷）: " + neo.unmapped());

        assertEquals(1, forge.sideDeclarations().size(), () -> "Forge 要承载 side: " + forge.sideDeclarations());
        assertEquals(1, neo.sideDeclarations().size(), () -> "NeoForge 要承载 side: " + neo.sideDeclarations());

        DependencyMappingResult.SideDeclaration fromForge = forge.sideDeclarations().get(0);
        DependencyMappingResult.SideDeclaration fromNeo = neo.sideDeclarations().get(0);
        assertEquals("CLIENT", fromForge.side(), "两份的取值必须一致");
        assertEquals("CLIENT", fromNeo.side(), "同一份 side 在 NeoForge 里也是 CLIENT");
        assertEquals("examplemod", fromForge.owner());
        assertEquals("examplemod", fromNeo.owner());
        assertEquals(
                fromForge.side(),
                fromNeo.side(),
                "同一语义两种方言必须给同一结论——各判一次就会出现今天这种一边承载一边拒绝");
    }

    /** {@code side="BOTH"} 与缺省同义：两份都不留痕、都不拒，但都要记下这条声明（混排判定要用）。 */
    @Test
    void bothIsInertInBothFormats() {
        DependencyMappingResult forge = new ForgeModsToml().parse("""
                modLoader="javafml"
                loaderVersion="[47,)"
                license="MIT"

                [[mods]]
                modId="examplemod"
                version="1.0.0"

                [[dependencies.examplemod]]
                modId = "jei"
                mandatory = false
                side = "BOTH"
                """);

        DependencyMappingResult neo = new NeoForgeModsToml().parse("""
                modLoader="javafml"
                loaderVersion="[1,)"
                license="MIT"

                [[dependencies.examplemod]]
                modId = "jei"
                type = "optional"
                side = "BOTH"
                """);

        assertTrue(forge.complete() && neo.complete());
        assertEquals("BOTH", forge.sideDeclarations().get(0).side());
        assertEquals("BOTH", neo.sideDeclarations().get(0).side());
    }

    /** 取值不在 BOTH/CLIENT/SERVER 之内：两份都是块结构缺陷（{@code MOD_DEFECT}），码与理由同一口径。 */
    @Test
    void anInvalidSideValueIsAMetadataDefectInBothFormats() {
        DependencyMappingResult forge = new ForgeModsToml().parse("""
                modLoader="javafml"
                loaderVersion="[47,)"
                license="MIT"

                [[mods]]
                modId="examplemod"
                version="1.0.0"

                [[dependencies.examplemod]]
                modId = "jei"
                mandatory = false
                side = "CLIENT_ONLY"
                """);

        DependencyMappingResult neo = new NeoForgeModsToml().parse("""
                modLoader="javafml"
                loaderVersion="[1,)"
                license="MIT"

                [[dependencies.examplemod]]
                modId = "jei"
                type = "optional"
                side = "CLIENT_ONLY"
                """);

        assertTrue(
                forge.unmapped().stream().anyMatch(item -> item.declaration().endsWith(".side")),
                () -> "Forge 侧非法取值要点到字段: " + forge.unmapped());
        assertTrue(
                neo.unmapped().stream().anyMatch(item -> item.declaration().endsWith(".side")),
                () -> "NeoForge 侧非法取值同样要点到字段: " + neo.unmapped());
    }

    /** 侧别声明不改变依赖本身的承载：这条依赖仍然进 IR（拒或丢都不是「承载」）。 */
    @Test
    void theDependencyItselfIsStillMappedAlongsideTheSideDeclaration() {
        DependencyMappingResult neo = new NeoForgeModsToml().parse("""
                modLoader="javafml"
                loaderVersion="[1,)"
                license="MIT"

                [[dependencies.examplemod]]
                modId = "jei"
                type = "optional"
                versionRange = "[15,)"
                side = "SERVER"
                """);

        assertTrue(neo.complete(), () -> "不该有未映射: " + neo.unmapped());
        List<UmIr.Dependency> dependencies = neo.dependencies();
        assertEquals(1, dependencies.size());
        assertEquals("jei", dependencies.get(0).modId());
        assertEquals(UmIr.DependencyKind.RECOMMENDS, dependencies.get(0).kind());
        assertEquals("SERVER", neo.sideDeclarations().get(0).side());
    }
}
