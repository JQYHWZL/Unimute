package net.neoforged.neoforge.attachment;

import net.minecraft.class_2487;

/**
 * NeoForge 1.21.1 的 {@code LevelAttachmentsSavedData}：关卡级附件的存档槽（名字 {@code neoforge_data_attachments}）。
 *
 * <p>{@link #init} 按上游语义在 {@code level.getDataStorage()} 上建出这个存档槽并读回旧标签（1.20.1 的
 * {@code DimensionDataStorage.computeIfAbsent(loader, factory, name)}）。
 * 关卡对象本身要实现 {@link IAttachmentHolder} 才谈得上读写附件；1.20.1 的 {@code Level} 还没被注入这条接口，
 * 因此这里只负责把槽位建出来。
 */
public final class LevelAttachmentsSavedData extends net.minecraft.class_18 {

    private static final String NAME = "neoforge_data_attachments";

    private final net.minecraft.class_3218 level;

    private LevelAttachmentsSavedData(net.minecraft.class_3218 level) {
        this.level = level;
    }

    private LevelAttachmentsSavedData(net.minecraft.class_3218 level, class_2487 tag) {
        this(level);
    }

    public static void init(net.minecraft.class_3218 level) {
        level.method_17983().method_17924(
                new net.minecraft.class_18.class_8645<>(
                        () -> new LevelAttachmentsSavedData(level),
                        (tag, registries) -> new LevelAttachmentsSavedData(level, tag),
                        null),
                NAME);
    }

    @Override
    public class_2487 method_75(class_2487 tag, net.minecraft.class_7225.class_7874 registries) {
        if (level instanceof IAttachmentHolder holder) {
            class_2487 serialized = holder.serializeAttachments(null);
            if (serialized != null) {
                tag.method_10566("attachments", serialized);
            }
        }
        return tag;
    }

    @Override
    public boolean method_79() {
        return true;
    }
}
