package net.fabricmc.fabric.api.tag.convention.v1;

/**
 * 上游 {@code fabric-api 0.92.2+1.20.1} 的 {@code net.fabricmc.fabric.api.tag.convention.v1.ConventionalBlockTags}：
 * 约定标签（{@code c:*} 命名空间）的 {@code TagKey} 常量表。
 *
 * <p>依据：上游字节码（{@code javap -p -c}）——每个字段都是
 * {@code TagRegistration.BLOCK_TAG_REGISTRATION.registerCommon("<name>")}，字段名与注册名逐条取自 {@code <clinit>}。
 */
public final class ConventionalBlockTags {

    private ConventionalBlockTags() {
    }

    public static final net.minecraft.class_6862<net.minecraft.class_2248> ORES = register("ores");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> QUARTZ_ORES = register("quartz_ores");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> BOOKSHELVES = register("bookshelves");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> CHESTS = register("chests");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> GLASS_BLOCKS = register("glass_blocks");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> GLASS_PANES = register("glass_panes");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> SHULKER_BOXES = register("shulker_boxes");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> WOODEN_BARRELS = register("wooden_barrels");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> BUDDING_BLOCKS = register("budding_blocks");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> BUDS = register("buds");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> CLUSTERS = register("clusters");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> VILLAGER_JOB_SITES = register("villager_job_sites");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> SANDSTONE_BLOCKS = register("sandstone_blocks");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> SANDSTONE_SLABS = register("sandstone_slabs");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> SANDSTONE_STAIRS = register("sandstone_stairs");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> RED_SANDSTONE_BLOCKS = register("red_sandstone_blocks");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> RED_SANDSTONE_SLABS = register("red_sandstone_slabs");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> RED_SANDSTONE_STAIRS = register("red_sandstone_stairs");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> UNCOLORED_SANDSTONE_BLOCKS = register("uncolored_sandstone_blocks");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> UNCOLORED_SANDSTONE_SLABS = register("uncolored_sandstone_slabs");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> UNCOLORED_SANDSTONE_STAIRS = register("uncolored_sandstone_stairs");
    public static final net.minecraft.class_6862<net.minecraft.class_2248> MOVEMENT_RESTRICTED = register("movement_restricted");

    private static net.minecraft.class_6862<net.minecraft.class_2248> register(String name) {
        return net.fabricmc.fabric.impl.tag.convention.TagRegistration.BLOCK_TAG_REGISTRATION.registerCommon(name);
    }
}
