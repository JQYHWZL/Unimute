package dev.unimute.inject.patch.canonical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 规范补丁表：Forge 解析、NeoForge 解析、跨版本坐标、两家别名合并成一条。 */
class CanonicalPatchTableTest {

    private static final CanonicalPatchTable TABLE = loadRepoTable();

    private static CanonicalPatchTable loadRepoTable() {
        try {
            return CanonicalPatchTable.load(Path.of("rules", "canonical-patches.tsv"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException("读不到 rules/canonical-patches.tsv", e);
        }
    }

    /** 判据一：规范补丁能解析到 Forge 的钩子。 */
    @Test
    void canonicalBlockBreakResolvesToForgeHook() {
        List<CanonicalPatchTable.Resolution> hits = TABLE.resolve("block.break.hook", "1.20.1", CanonicalPatch.Loader.FORGE);
        assertEquals(1, hits.size());
        CanonicalPatchTable.Resolution hit = hits.get(0);
        assertEquals("net.minecraft.server.level.ServerPlayerGameMode", hit.patch().targetClass());
        assertEquals("destroyBlock", hit.patch().targetMember());
        assertEquals("(Lnet/minecraft/core/BlockPos;)Z", hit.patch().targetDescriptor());
        assertEquals("HEAD", hit.patch().position());
        assertTrue(hit.alias().hook().startsWith("net.minecraftforge.common.ForgeHooks#onBlockBreakEvent"));
        assertEquals("patches/minecraft/net/minecraft/server/level/ServerPlayerGameMode.java.patch:27",
                hit.alias().evidence());
    }

    /** 判据二：同一条规范补丁也能解析到 NeoForge 的钩子（1.20.1 同一行；1.21.1 另一版本行）。 */
    @Test
    void sameCanonicalPatchResolvesToNeoForgeHook() {
        CanonicalPatchTable.Resolution forge = TABLE.resolve("block.break.hook", "1.20.1", CanonicalPatch.Loader.FORGE).get(0);
        List<CanonicalPatchTable.Resolution> neo1201 = TABLE.resolve("block.break.hook", "1.20.1", CanonicalPatch.Loader.NEOFORGE);
        assertEquals(1, neo1201.size());
        assertEquals(forge.patch().mergeKey(), neo1201.get(0).patch().mergeKey());
        assertEquals("patches/minecraft/net/minecraft/server/level/ServerPlayerGameMode.java.patch:29",
                neo1201.get(0).alias().evidence());

        List<CanonicalPatchTable.Resolution> neo1211 = TABLE.resolve("block.break.hook", "1.21.1", CanonicalPatch.Loader.NEOFORGE);
        assertEquals(1, neo1211.size());
        assertTrue(neo1211.get(0).alias().hook()
                .startsWith("net.neoforged.neoforge.common.CommonHooks#fireBlockBreak"));
    }

    /** 判据三：跨版本（1.20.1 → 1.21.1）目标能对上，别名按版本参数化；描述符不同的功能也按版本分开写。 */
    @Test
    void targetSurvivesAcrossVersionsAndAliasIsParameterized() {
        CanonicalPatchTable.Resolution v1201 = TABLE.resolve("block.break.hook", "1.20.1", CanonicalPatch.Loader.NEOFORGE).get(0);
        CanonicalPatchTable.Resolution v1211 = TABLE.resolve("block.break.hook", "1.21.1", CanonicalPatch.Loader.NEOFORGE).get(0);
        assertEquals(v1201.patch().targetClass(), v1211.patch().targetClass());
        assertEquals(v1201.patch().targetMember(), v1211.patch().targetMember());
        assertEquals(v1201.patch().targetDescriptor(), v1211.patch().targetDescriptor());
        assertEquals(v1201.patch().position(), v1211.patch().position());
        assertNotEquals(v1201.alias().hook(), v1211.alias().hook());

        List<CanonicalPatchTable.Resolution> cap1201 = TABLE.resolve("entity.capability.attach", "1.20.1", CanonicalPatch.Loader.NEOFORGE);
        assertEquals(2, cap1201.size());
        List<CanonicalPatchTable.Resolution> cap1211 = TABLE.resolve("entity.capability.attach", "1.21.1", CanonicalPatch.Loader.NEOFORGE);
        assertEquals(1, cap1211.size());
        assertEquals("getCapability", cap1211.get(0).patch().targetMember());
        assertTrue(cap1211.get(0).patch().targetDescriptor().contains("EntityCapability"));
        assertTrue(cap1201.stream().anyMatch(r -> r.alias().hook()
                .startsWith("net.minecraftforge.common.capabilities.ICapabilityProvider#getCapability")));

        CanonicalPatchTable.Resolution hurt1201 = TABLE.resolve("living.damage.hook", "1.20.1", CanonicalPatch.Loader.NEOFORGE).get(0);
        CanonicalPatchTable.Resolution hurt1211 = TABLE.resolve("living.damage.hook", "1.21.1", CanonicalPatch.Loader.NEOFORGE).get(0);
        assertEquals(hurt1201.patch().targetClass(), hurt1211.patch().targetClass());
        assertEquals(hurt1201.patch().targetDescriptor(), hurt1211.patch().targetDescriptor());
        assertTrue(hurt1211.alias().hook().contains("CommonHooks#onLivingDamagePre"));
    }

    /** 判据四：同一条原版方法的同一位置只应用一次；两家别名合并在一个应用项里。 */
    @Test
    void bothLoaderAliasesCollapseToOneApplication() {
        List<CanonicalPatchTable.Application> apps = TABLE.applications(
                "1.20.1", List.of(CanonicalPatch.Loader.FORGE, CanonicalPatch.Loader.NEOFORGE));
        Set<String> keys = new HashSet<>();
        for (CanonicalPatchTable.Application app : apps) {
            assertTrue(keys.add(app.mergeKey()), "同一合键产出了两条应用项：" + app.mergeKey());
        }
        List<CanonicalPatchTable.Application> blockBreak = apps.stream()
                .filter(a -> a.functionId().equals("block.break.hook"))
                .toList();
        assertEquals(1, blockBreak.size());
        assertEquals(List.of(CanonicalPatch.Loader.FORGE, CanonicalPatch.Loader.NEOFORGE), blockBreak.get(0).loaders());

        assertEquals(1, TABLE.applications("1.20.1", List.of(CanonicalPatch.Loader.FORGE)).stream()
                .filter(a -> a.functionId().equals("block.break.hook")).count());
        assertTrue(TABLE.applications("1.21.1", List.of(CanonicalPatch.Loader.FORGE)).isEmpty());
    }

    /** 两个不同功能抢同一处原版位置：建表即失败（CANONICAL_PATCH_CONFLICT），不静默覆盖。 */
    @Test
    void twoFunctionsOnSameSiteAreRejected() {
        String header = String.join("\t", CanonicalPatchTable.COLUMNS);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> CanonicalPatchTable.parse(List.of(header, row("a.one"), row("b.two"))));
        assertTrue(error.getMessage().contains("CANONICAL_PATCH_CONFLICT"));
        assertTrue(error.getMessage().contains("a.one"));
        assertTrue(error.getMessage().contains("b.two"));
    }

    /** 铺开后的表：常用事件钩子在 1.20.1 上 Forge 与 NeoForge 两家都能解析。 */
    @Test
    void expandedTableResolvesCommonHooksForBothLoaders() {
        assertTrue(TABLE.patches().size() >= 28);
        for (String fn : List.of("living.knockback", "living.death", "player.logged_in", "explosion.start",
                "creative_tab.build_contents", "item.tooltip")) {
            assertEquals(1, TABLE.resolve(fn, "1.20.1", CanonicalPatch.Loader.FORGE).size(), fn);
            assertEquals(1, TABLE.resolve(fn, "1.20.1", CanonicalPatch.Loader.NEOFORGE).size(), fn);
        }
    }

    /** 与 416 的补丁成员表对得上：非 member.* 的 canonical_patch_id 必须是本表的 function id。 */
    @Test
    void patchedMemberTableCanonicalIdsMatchCanonicalFunctions() throws java.io.IOException {
        Path dir = Path.of("src", "main", "resources", "patched-members");
        java.util.Properties manifest = new java.util.Properties();
        try (java.io.Reader reader = java.nio.file.Files.newBufferedReader(dir.resolve("manifest.properties"))) {
            manifest.load(reader);
        }
        String file = manifest.getProperty("table.forge-1.20.1-47.4.28.file");
        List<String> lines = java.nio.file.Files.readAllLines(dir.resolve(file));
        Set<String> functions = new HashSet<>();
        for (CanonicalPatch patch : TABLE.patches()) {
            functions.add(patch.functionId());
        }
        int mapped = 0;
        boolean entityCapability = false;
        boolean blockEntityCapability = false;
        for (String line : lines) {
            if (line.startsWith("#") || line.isBlank()) {
                continue;
            }
            String id = line.split("\t", -1)[16];
            if (id.startsWith("member.")) {
                continue;
            }
            mapped++;
            assertTrue(functions.contains(id), "补丁成员表的 canonical_patch_id 不在规范补丁表里：" + id);
            entityCapability |= id.equals("entity.capability.attach");
            blockEntityCapability |= id.equals("blockentity.capability.attach");
        }
        assertTrue(mapped >= 29, "已对齐的成员行数：" + mapped);
        assertTrue(entityCapability);
        assertTrue(blockEntityCapability);
    }

    private static String row(String functionId) {
        return String.join("\t",
                functionId, "1.20.1", "net.minecraft.world.level.Level", "tick", "()V", "HEAD",
                "hook();", "a.b.C#d()V", "event", "p:1", "-", "-", "-", "summary");
    }
}
