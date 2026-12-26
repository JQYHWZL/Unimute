package net.neoforged.fml;

import net.neoforged.neoforgespi.language.IModInfo;

/** NeoForge 1.21.1 的 {@code ModContainer}（只承载事件面读取的元数据入口）。 */
public class ModContainer {

    private final String modId;
    private final IModInfo info;

    public ModContainer(String modId, IModInfo info) {
        this.modId = modId;
        this.info = info;
    }

    public String getModId() {
        return modId;
    }

    public IModInfo getModInfo() {
        return info;
    }
}
