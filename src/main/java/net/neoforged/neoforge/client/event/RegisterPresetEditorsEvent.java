// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RegisterPresetEditorsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.event.IModBusEvent;
// 上游用的是 `org.slf4j.Logger` + `org.slf4j.LoggerFactory`（NeoForge 全线用 slf4j，不是 log4j）。
// 移植时漏了两个 import，`Logger`/`LogManager` 都成了裸名——**而 `LogManager` 在 log4j 里有同名类**，
// 于是这里就算补错了包也编得过，只是日志跑进另一套系统。所以两个 import 一起补，并指名 slf4j。
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
public class RegisterPresetEditorsEvent extends Event implements IModBusEvent {
    private static final Logger LOGGER = LoggerFactory.getLogger(RegisterPresetEditorsEvent.class);

    private final Map<net.minecraft.class_5321<net.minecraft.class_7145>, net.minecraft.class_5293> editors;

    
    public RegisterPresetEditorsEvent(Map<net.minecraft.class_5321<net.minecraft.class_7145>, net.minecraft.class_5293> editors) {
        this.editors = editors;
    }

    
    public void register(net.minecraft.class_5321<net.minecraft.class_7145> key, net.minecraft.class_5293 editor) {
        net.minecraft.class_5293 old = this.editors.put(key, editor);
        if (old != null) {
            LOGGER.debug("net.minecraft.class_5293 {} overridden by mod {}", key.method_29177(), ModLoadingContext.get().getActiveNamespace());
        }
    }
}
