package net.minecraftforge.client.model.generators;


/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28（client/model/generators；上游字节 mojmap+SRG→intermediary 投影后反编译移植）
 */
import java.util.Objects;
import net.minecraft.class_1792;
import net.minecraft.class_2960;
import net.minecraft.class_7784;
import net.minecraftforge.client.model.generators.ItemModelBuilder;
import net.minecraftforge.client.model.generators.ModelFile;
import net.minecraftforge.client.model.generators.ModelProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.NotNull;

public abstract class ItemModelProvider
extends ModelProvider<ItemModelBuilder> {
    public ItemModelProvider(class_7784 output, String modid, ExistingFileHelper existingFileHelper) {
        super(output, modid, "item", ItemModelBuilder::new, existingFileHelper);
    }

    public ItemModelBuilder basicItem(class_1792 item) {
        return this.basicItem(Objects.requireNonNull(ForgeRegistries.ITEMS.getKey((Object)item)));
    }

    public ItemModelBuilder basicItem(class_2960 item) {
        return (ItemModelBuilder)((ItemModelBuilder)((ItemModelBuilder)this.getBuilder(item.toString())).parent(new ModelFile.UncheckedModelFile("item/generated"))).texture("layer0", class_2960.method_60655(item.method_12836(), "item/" + item.method_12832()));
    }

    @NotNull
    public String method_10321() {
        return "Item Models: " + this.modid;
    }
    // region forge1211gen2 net/minecraftforge/client/model/generators/ItemModelProvider
    public java.lang.String getName() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.generators.ItemModelProvider#getName()Ljava/lang/String;");
    }
    // endregion forge1211gen2
}

