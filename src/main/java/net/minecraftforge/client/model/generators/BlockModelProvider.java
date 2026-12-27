package net.minecraftforge.client.model.generators;


/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28（client/model/generators；上游字节 mojmap+SRG→intermediary 投影后反编译移植）
 */
import net.minecraft.class_7784;
import net.minecraftforge.client.model.generators.BlockModelBuilder;
import net.minecraftforge.client.model.generators.ModelProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import org.jetbrains.annotations.NotNull;

public abstract class BlockModelProvider
extends ModelProvider<BlockModelBuilder> {
    public BlockModelProvider(class_7784 output, String modid, ExistingFileHelper existingFileHelper) {
        super(output, modid, "block", BlockModelBuilder::new, existingFileHelper);
    }

    @NotNull
    public String method_10321() {
        return "Block Models: " + this.modid;
    }
    // region forge1211gen2 net/minecraftforge/client/model/generators/BlockModelProvider
    public java.lang.String getName() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.generators.BlockModelProvider#getName()Ljava/lang/String;");
    }
    // endregion forge1211gen2
}

