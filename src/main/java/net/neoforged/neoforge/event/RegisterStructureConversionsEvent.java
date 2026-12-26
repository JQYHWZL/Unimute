// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/RegisterStructureConversionsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import com.google.common.base.Preconditions;
import java.util.Locale;
import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
public class RegisterStructureConversionsEvent extends Event {
    private final Map<String, net.minecraft.class_7046.class_7047> map;

    
    public RegisterStructureConversionsEvent(Map<String, net.minecraft.class_7046.class_7047> map) {
        this.map = map;
    }

    
    public void register(String oldStructureID, net.minecraft.class_7046.class_7047 conversion) {
        Preconditions.checkNotNull(oldStructureID, "Original structure ID must not be null");
        Preconditions.checkArgument(oldStructureID.toLowerCase(Locale.ROOT).equals(oldStructureID),
                "Original structure ID should be in all lowercase");
        Preconditions.checkNotNull(conversion, "Structure conversion must not be null");
        Preconditions.checkNotNull(conversion.fallback(), "Fallback structure ID in structure conversion must not be null");
        if (map.putIfAbsent(oldStructureID.toLowerCase(Locale.ROOT), conversion) != null) {
            throw new IllegalArgumentException("Conversion has already been registered for structure " + oldStructureID);
        }
    }
}
