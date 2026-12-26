// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/common/util/TriState.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.common.util;

public enum TriState {
    
    TRUE,
    
    DEFAULT,
    
    FALSE;


    public boolean isTrue() {
        return this == TRUE;
    }

    public boolean isDefault() {
        return this == DEFAULT;
    }

    public boolean isFalse() {
        return this == FALSE;
    }
}
