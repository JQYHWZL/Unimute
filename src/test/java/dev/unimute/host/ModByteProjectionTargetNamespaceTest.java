package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 投影目标命名空间不再写死 intermediary：默认仍是 intermediary，切到 mojmap（26.x 去混淆线）之后，
 * 表头 `intermediary mojmap` 的链表被认成投影表（PROJECTION），别认不出来。
 */
class ModByteProjectionTargetNamespaceTest {

    @Test
    void theDefaultTargetStaysIntermediary() {
        String previous = System.getProperty(ModByteProjection.TARGET_PROPERTY);
        try {
            System.clearProperty(ModByteProjection.TARGET_PROPERTY);
            if (System.getenv(ModByteProjection.TARGET_ENVIRONMENT) == null) {
                assertEquals("intermediary", ModByteProjection.projectionTarget());
            }
        } finally {
            restore(previous);
        }
    }

    @Test
    void mojmapTargetRecognisesTheChainTableAsAProjectionTable(@TempDir Path dir) throws IOException {
        Path tiny = dir.resolve("chain.tiny");
        Files.writeString(
                tiny,
                "tiny\t2\t0\tintermediary\tmojmap\n"
                        + "c\tnet/minecraft/class_10\tnet/minecraft/world/level/pathfinder/PathComputationType\n",
                StandardCharsets.UTF_8);
        String previous = System.getProperty(ModByteProjection.TARGET_PROPERTY);
        try {
            System.setProperty(ModByteProjection.TARGET_PROPERTY, "mojmap");
            assertEquals("mojmap", ModByteProjection.projectionTarget());
            assertEquals(ModByteProjection.Role.PROJECTION, ModByteProjection.requireHeader(tiny).role());
        } finally {
            restore(previous);
        }
    }

    @Test
    void unknownTargetNamespaceIsRefused() {
        String previous = System.getProperty(ModByteProjection.TARGET_PROPERTY);
        try {
            System.setProperty(ModByteProjection.TARGET_PROPERTY, "yarn");
            assertThrows(IllegalStateException.class, ModByteProjection::projectionTarget);
        } finally {
            restore(previous);
        }
    }

    private static void restore(String previous) {
        if (previous == null) {
            System.clearProperty(ModByteProjection.TARGET_PROPERTY);
        } else {
            System.setProperty(ModByteProjection.TARGET_PROPERTY, previous);
        }
    }
}
