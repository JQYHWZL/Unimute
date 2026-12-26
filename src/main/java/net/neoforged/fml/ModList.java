package net.neoforged.fml;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** NeoForge 1.21.1 的 {@code ModList}（只承载事件面用到的按 id 查容器）。 */
public final class ModList {

    private static final ModList INSTANCE = new ModList();

    private final Map<String, ModContainer> containers = new LinkedHashMap<>();

    private ModList() {
    }

    public static ModList get() {
        return INSTANCE;
    }

    public Optional<ModContainer> getModContainerById(String modId) {
        return Optional.ofNullable(containers.get(modId));
    }
}
