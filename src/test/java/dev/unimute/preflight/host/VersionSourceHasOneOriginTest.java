package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * 目标版本只许有一个来源：契约版本表（{@code LoaderIdentity}）。这两处此前各自写死了字面量，
 * 表换了以后它们还按旧版找档案/建包——拿到的是一份与身份答复不一致的东西。
 *
 * <p>闸门只看「选版本」的这两处，不做全仓字面量扫描（垫片的 javadoc 里提到版本号是说明，不是来源）。
 */
class VersionSourceHasOneOriginTest {

    @Test
    void theTwoVersionSelectorsTakeTheirVersionFromTheContractTable() throws IOException {
        String mappingProfile = source("src/main/java/dev/unimute/preflight/host/MappingProfile.java");
        String bundleMain = source("src/main/java/dev/unimute/preflight/host/PreflightTableBundleMain.java");

        assertFalse(mappingProfile.contains("require(\"1.20.1\")"),
                "MappingProfile 的档案查找不许再写死版本字面量：改走 LoaderIdentity.minecraft()");
        assertTrue(mappingProfile.contains("LoaderIdentity.minecraft()"),
                "MappingProfile 必须真的从契约版本表取（否则这道闸门只是没有字面量）");

        assertFalse(bundleMain.contains("\"1.20.1\" : firstOrNull"),
                "PreflightTableBundleMain 的默认 MC 版本不许写死");
        assertFalse(bundleMain.contains("\"47.4.28\" : firstOrNull"),
                "PreflightTableBundleMain 的默认加载器版本不许写死");
        assertTrue(bundleMain.contains("LoaderIdentity.minecraft()") && bundleMain.contains("LoaderIdentity.versionOf("),
                "两处默认值都必须来自契约版本表");
    }

    private static String source(String path) throws IOException {
        return Files.readString(Path.of(path));
    }
}
