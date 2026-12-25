package dev.unimute.inject.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.AtKind;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InjectionPointSurfaceTest {

    private static final String HEADER = "row_id\tloader\tmc_version\tloader_version\ttarget_class\ttarget_class_official"
            + "\ttarget_method\ttarget_method_official\ttarget_descriptor\tposition\tanchor\tanchor_ordinal\tbyte_offset"
            + "\tinserted_owner\tinserted_name\tinserted_descriptor\tinserted_owner_canonical\tinserted_name_canonical"
            + "\tinserted_descriptor_canonical\thook_family\tpatch_evidence\tsource_evidence\tcanonical_patch\n";
    private static final String ROW = "IP-test1\tforge\t1.20.1\t47.4.28\tnet/minecraft/class_3225"
            + "\tnet/minecraft/server/level/ServerPlayerGameMode\tmethod_14266\tdestroyBlock"
            + "\t(Lnet/minecraft/class_2338;)Z\tBEFORE_INVOKE\tnet/minecraft/class_3225#method_14268()Z\t0\t22"
            + "\tnet/minecraftforge/common/ForgeHooks\tonBlockBreakEvent"
            + "\t(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/GameType;"
            + "Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;)I"
            + "\tnet/minecraftforge/common/ForgeHooks\tonBlockBreakEvent"
            + "\t(Lnet/minecraft/class_1937;Lnet/minecraft/class_1934;Lnet/minecraft/class_3222;Lnet/minecraft/class_2338;)I"
            + "\tloader-hook\tminecraft/net/minecraft/server/level/ServerPlayerGameMode.java.patch:27"
            + "\tbyte-diff:fcf268af:net/minecraft/server/level/ServerPlayerGameMode#m_9280_"
            + "(Lnet/minecraft/core/BlockPos;)Z@22\tblock.break.hook\n";

    private Path writeSurface(Path dir, String row) throws IOException {
        Path file = dir.resolve("surface.tsv");
        Files.writeString(file, HEADER + row, StandardCharsets.UTF_8);
        return file;
    }

    @Test
    void sameVersionLookupFindsInsertedCall(@TempDir Path dir) throws IOException {
        InjectionPointSurface surface = InjectionPointSurface.load(writeSurface(dir, ROW));
        var found = surface.lookup("forge", "1.20.1", "net/minecraft/class_3225",
                "method_14266", "(Lnet/minecraft/class_2338;)Z");
        assertInstanceOf(InjectionPointSurface.LookupResult.Found.class, found);
        assertEquals(1, ((InjectionPointSurface.LookupResult.Found) found).rows().size());
    }

    @Test
    void fabricHasNoInjectionPointSurfaceByDesign(@TempDir Path dir) throws IOException {
        InjectionPointSurface surface = InjectionPointSurface.load(writeSurface(dir, ROW));
        var refused = surface.lookup("fabric", "1.20.1", "net/minecraft/class_3225",
                "method_14266", "(Lnet/minecraft/class_2338;)Z");
        assertInstanceOf(InjectionPointSurface.LookupResult.Refused.class, refused);
        assertEquals(InjectionPointSurface.LOADER_HAS_NO_SURFACE,
                ((InjectionPointSurface.LookupResult.Refused) refused).code());
    }

    @Test
    void mixinInvokeTargetLandsOnInsertedCall(@TempDir Path dir) throws IOException {
        InjectionPointSurface surface = InjectionPointSurface.load(writeSurface(dir, ROW));
        var result = InjectionPointLanding.check(surface, InjectionPointSurface.Loader.FORGE, "1.20.1",
                "net/minecraft/class_3225", "method_14266", "(Lnet/minecraft/class_2338;)Z",
                new InjectionPointLanding.Request(AtKind.INVOKE,
                        Optional.of("Lnet/minecraftforge/common/ForgeHooks;onBlockBreakEvent"
                                + "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/GameType;"
                                + "Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;)I"),
                        OptionalInt.empty()));
        assertInstanceOf(InjectionPointLanding.Result.Lands.class, result);
    }

    @Test
    void missingCrossVersionMappingIsRefusedWithCode(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("cross.tsv");
        Files.writeString(file, "mapping_id\tloader\tfrom_version\tto_version\tfrom_row_id\tto_row_id\tstatus\tcode\tevidence\n",
                StandardCharsets.UTF_8);
        InjectionPointCrossVersion cross = InjectionPointCrossVersion.load(file);
        var result = cross.map(InjectionPointSurface.Loader.FORGE, "1.20.1", "1.21.1", "IP-test1");
        assertInstanceOf(InjectionPointCrossVersion.Result.Refused.class, result);
        assertEquals(InjectionPointCrossVersion.UNMAPPED,
                ((InjectionPointCrossVersion.Result.Refused) result).code());
    }

    @Test
    void malformedRowIsRejectedWithLineNumber(@TempDir Path dir) throws IOException {
        Path file = writeSurface(dir, "IP-short\tforge\n");
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> InjectionPointSurface.load(file));
        assertTrue(failure.getMessage().contains("第 2 行"));
    }
}
