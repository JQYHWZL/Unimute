package net.neoforged.neoforge.common;

/** NeoForge 1.21.1 的 {@code EffectCure}（效果解除原因类型占位，事件面只引用类型）。 */
public final class EffectCure {

    private final String name;

    public EffectCure(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }
}
