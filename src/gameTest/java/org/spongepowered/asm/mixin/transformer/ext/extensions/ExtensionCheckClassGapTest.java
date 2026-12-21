package org.spongepowered.asm.mixin.transformer.ext.extensions;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.RegistryBridge;
import org.junit.jupiter.api.Test;

/**
 * {@code ExtensionCheckClass#checkActive} 答 {@code false}（这一层校验没启用）时必须同时**记一行缺口**。
 *
 * <h2>为什么</h2>
 *
 * <p>{@code false} 让下面三条带码抛永远走不到，于是「我们没做这一层校验」被藏在「未启用」后面，
 * 报表上看起来一切正常。这条用例钉住「答 false 的那一次必须留下记录」。
 */
class ExtensionCheckClassGapTest {

    @Test
    void inactiveStillLeavesACountableRecord() {
        ExtensionCheckClass extension = new ExtensionCheckClass();

        assertFalse(extension.checkActive(null), "这一层校验在本宿主确实没启用：false 是事实");

        StringBuilder recorded = new StringBuilder();
        for (var gap : RegistryBridge.gapsForTest()) {
            recorded.append(gap).append('\n');
        }
        assertTrue(recorded.toString().contains("ExtensionCheckClass#checkActive"),
                "「未启用」必须伴随一条可数记录：" + recorded);
    }
}
