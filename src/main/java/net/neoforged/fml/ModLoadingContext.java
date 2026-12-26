package net.neoforged.fml;

/** NeoForge 1.21.1 的 {@code ModLoadingContext}（只承载事件面读取的活动命名空间/容器）。 */
public final class ModLoadingContext {

    private static final ModLoadingContext INSTANCE = new ModLoadingContext();

    private String activeNamespace = "minecraft";
    private ModContainer activeContainer = new ModContainer("minecraft", null);

    private ModLoadingContext() {
    }

    public static ModLoadingContext get() {
        return INSTANCE;
    }

    public String getActiveNamespace() {
        return activeNamespace;
    }

    public ModContainer getActiveContainer() {
        return activeContainer;
    }
}
