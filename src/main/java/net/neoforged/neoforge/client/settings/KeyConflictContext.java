// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/settings/KeyConflictContext.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.settings;

public enum KeyConflictContext implements IKeyConflictContext {
    
    UNIVERSAL {
        @Override
        public boolean isActive() {
            return true;
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return true;
        }
    },

    
    GUI {
        @Override
        public boolean isActive() {
            return net.minecraft.class_310.method_1551().field_1755 != null;
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return this == other;
        }
    },

    
    IN_GAME {
        @Override
        public boolean isActive() {
            return !GUI.isActive();
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return this == other;
        }
    }
}
