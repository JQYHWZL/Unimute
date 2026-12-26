// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/settings/IKeyConflictContext.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.settings;

public interface IKeyConflictContext {
    
    boolean isActive();

    
    boolean conflicts(IKeyConflictContext other);
}
