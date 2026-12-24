package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 平台身份查询按**提问模组自己的来源格式**作答，不再三问全 false。
 *
 * <p>真机后果：模组里 {@code if (FabricLoader.getInstance().isModLoaded("forge"))} 或
 * {@code Platform.isForge()} 一路 false，于是走到另一条分支（甚至 {@code orElseThrow()} 直接抛），
 * 而日志里一行都没有。判据（唯一主导原则）：Forge 料答 Forge、Fabric 料答 Fabric，{@code minecraft} 恒在，
 * {@code neoforge} 在 1.20.1 上恒 {@code false}。
 */
class IdentityQueriesAnswerBySourceFormatTest {

    @AfterEach
    void leaveContext() {
        HostBridge.leave();
    }

    @Test
    void identityQueriesAnswerByTheAskingModsSourceFormat(@TempDir Path directory) {
        UmIr.Mod fabricMod = mod("fabricmod", "FABRIC");
        UmIr.Mod forgeMod = mod("forgemod", "FORGE");
        FabricModIndex.install(List.of(fabricMod, forgeMod), Map.of(), directory);

        HostBridge.enter("fabricmod");
        assertTrue(FabricLoader.getInstance().isModLoaded("minecraft"), "minecraft 恒在");
        assertTrue(FabricLoader.getInstance().isModLoaded("fabricloader"),
                "Fabric 料必须答 fabricloader=true（否则模组走错分支）");
        assertFalse(FabricLoader.getInstance().isModLoaded("forge"),
                "Fabric 料不许答 forge=true");

        HostBridge.enter("forgemod");
        assertTrue(FabricLoader.getInstance().isModLoaded("forge"),
                "Forge 料必须答 forge=true");
        assertFalse(FabricLoader.getInstance().isModLoaded("fabricloader"),
                "Forge 料不许答 fabricloader=true");
        assertTrue(FabricLoader.getInstance().isModLoaded("minecraft"), "minecraft 恒在");
        assertFalse(FabricLoader.getInstance().isModLoaded("neoforge"),
                "1.20.1 上不答 NeoForge（答 true 会把模组推进未实现的 net.neoforged 面）");
    }

    private static UmIr.Mod mod(String id, String sourceLoader) {
        return new UmIr.Mod(
                UmIr.VERSION,
                sourceLoader,
                new UmIr.Artifact(id + ".jar", "0".repeat(64), 128L),
                new UmIr.Identity(id, "1.0.0", id),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }
}
