package net.minecraftforge.common.world;

import net.minecraft.class_3195;

/**
 * 一个结构「可被模组改写」的那份信息（对标 Forge 1.20.1 / 47.4.28
 * {@code net.minecraftforge.common.world.ModifiableStructureInfo}，成员按 {@code javap -p -c} 逐条对齐）。
 *
 * <p>上游是 {@code class ModifiableStructureInfo}：持有一份原始 {@link StructureInfo} 与一份改写后的
 * {@code modifiedStructureInfo}（初始为 {@code null}）；{@code get()} 在未改写时回原始值。
 * 本文件把嵌套的 {@code StructureInfo}（record）与 {@code StructureInfo.Builder} 按上游语义写全。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class ModifiableStructureInfo {

    private final StructureInfo originalStructureInfo;

    private StructureInfo modifiedStructureInfo;

    public ModifiableStructureInfo(StructureInfo originalStructureInfo) {
        this.originalStructureInfo = originalStructureInfo;
    }

    public StructureInfo get() {
        return modifiedStructureInfo == null ? originalStructureInfo : modifiedStructureInfo;
    }

    public StructureInfo getOriginalStructureInfo() {
        return originalStructureInfo;
    }

    public StructureInfo getModifiedStructureInfo() {
        return modifiedStructureInfo;
    }

    /**
     * 上游 {@code ModifiableStructureInfo.StructureInfo}（record）：一份 {@code Structure.StructureSettings}。
     * 纯数据，record 自带的构造器/访问器/equals/hashCode/toString 与上游字节一致。
     */
    public record StructureInfo(class_3195.class_7302 structureSettings) {

        /**
         * 上游 {@code StructureInfo.Builder}：拷一份 {@code StructureSettingsBuilder} 后重建。
         * {@code build()} 依赖 {@code StructureSettingsBuilder#build()}——那个成员在仓里生成的构建器上尚未落地。
         */
        public static class Builder {

            private final StructureSettingsBuilder structureSettings;

            private Builder(StructureSettingsBuilder structureSettings) {
                this.structureSettings = structureSettings;
            }

            public static Builder copyOf(StructureInfo info) {
                throw new UnsupportedOperationException(
                        dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                                + " StructureInfo$Builder#copyOf：StructureSettingsBuilder 在仓里生成的壳上缺上游的 copyOf(StructureSettings)");
            }

            public StructureInfo build() {
                throw new UnsupportedOperationException(
                        dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                                + " StructureInfo$Builder#build：StructureSettingsBuilder 在仓里生成的壳上缺上游的 build()");
            }

            public StructureSettingsBuilder getStructureSettings() {
                return structureSettings;
            }
        }
    }
}
