package net.minecraftforge.client.model.generators;


/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28（client/model/generators；上游字节 mojmap+SRG→intermediary 投影后反编译移植）
 */
import com.google.gson.JsonObject;
import net.minecraft.class_2960;
import net.minecraftforge.client.model.generators.ModelBuilder;
import net.minecraftforge.common.data.ExistingFileHelper;

public class BlockModelBuilder
extends ModelBuilder<BlockModelBuilder> {
    public BlockModelBuilder(class_2960 outputLocation, ExistingFileHelper existingFileHelper) {
        super(outputLocation, existingFileHelper);
    }

    @Override
    public JsonObject toJson() {
        return super.toJson();
    }
}

