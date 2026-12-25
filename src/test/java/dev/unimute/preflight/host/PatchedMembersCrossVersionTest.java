package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.version.TierCodes;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 1.20.1 → 1.21.1 补丁成员跨版本映射：能找到、找不到就带码拒绝而不是猜。 */
class PatchedMembersCrossVersionTest {

    @Test
    void mapsA1201PatchMemberToIts1211Equivalent() {
        Map<String, PatchedMembersCrossVersion.Row> index =
                PatchedMembersCrossVersion.byKey(PatchedMembersCrossVersion.bundledRows());
        PatchedMembersCrossVersion.Resolution resolution = PatchedMembersCrossVersion.resolve(
                index,
                "1.20.1",
                "forge",
                "47.4.28",
                "net/minecraft/world/entity/LivingEntity",
                "getCapability",
                "(Lnet/minecraftforge/common/capabilities/Capability;Lnet/minecraft/core/Direction;)Lnet/minecraftforge/common/util/LazyOptional;",
                "method");
        PatchedMembersCrossVersion.Resolution.Mapped mapped =
                assertInstanceOf(PatchedMembersCrossVersion.Resolution.Mapped.class, resolution);
        assertEquals("CARRY", mapped.row().tier());
        assertEquals("1.21.1", mapped.row().targetMcVersion());
        assertEquals("net/minecraft/world/entity/LivingEntity", mapped.row().targetOwnerMojmap());
        assertEquals("getCapability", mapped.row().targetName());
        assertFalse(mapped.row().targetPatchedSha256().isBlank());
    }

    @Test
    void missingOrAmbiguousMappingIsRefusedWithACodeInsteadOfGuessed() {
        Map<String, PatchedMembersCrossVersion.Row> index =
                PatchedMembersCrossVersion.byKey(PatchedMembersCrossVersion.bundledRows());
        PatchedMembersCrossVersion.Resolution missing = PatchedMembersCrossVersion.resolve(
                index, "1.20.1", "forge", "47.4.28", "net/minecraft/DoesNotExist", "nope", "()V", "method");
        PatchedMembersCrossVersion.Resolution.Unmapped unmapped =
                assertInstanceOf(PatchedMembersCrossVersion.Resolution.Unmapped.class, missing);
        assertEquals(TierCodes.UNMAPPABLE, unmapped.code());
        PatchedMembersCrossVersion.Resolution knownUnmappable = PatchedMembersCrossVersion.resolve(
                index,
                "1.20.1",
                "forge",
                "47.4.28",
                "com/mojang/blaze3d/vertex/BufferBuilder",
                "putBulkData",
                "(Ljava/nio/ByteBuffer;)V",
                "method");
        PatchedMembersCrossVersion.Resolution.Unmapped refused =
                assertInstanceOf(PatchedMembersCrossVersion.Resolution.Unmapped.class, knownUnmappable);
        assertEquals(TierCodes.UNMAPPABLE, refused.code());
        assertTrue(refused.reason().length() > 0, "带码拒绝必须给出理由");
    }

    @Test
    void bothLoaderVersionsCarryTheirOwnVersionColumns() {
        List<PatchedMemberTable.Row> rows = PatchedMemberTable.bundledRows();
        List<PatchedMemberTable.Row> forge1201 = rows.stream()
                .filter(row -> row.mcVersion().equals("1.20.1") && row.loader().equals("forge"))
                .toList();
        List<PatchedMemberTable.Row> forge1211 = rows.stream()
                .filter(row -> row.mcVersion().equals("1.21.1") && row.loader().equals("forge"))
                .toList();
        assertEquals(1643, forge1201.size());
        assertEquals(1585, forge1211.size());
        assertTrue(forge1201.stream().allMatch(row -> row.loaderVersion().equals("47.4.28")));
        assertTrue(forge1211.stream().allMatch(row -> row.loaderVersion().equals("52.1.20")));
        assertTrue(
                forge1211.stream()
                        .anyMatch(row -> row.ownerMojmap().equals("net/minecraft/world/item/Item")
                                && row.name().equals("renderProperties")),
                "1.21.1 表里应包含 Item#renderProperties");
    }
}
