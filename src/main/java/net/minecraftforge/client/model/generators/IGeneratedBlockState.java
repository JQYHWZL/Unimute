package net.minecraftforge.client.model.generators;


/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28（client/model/generators；上游字节 mojmap+SRG→intermediary 投影后反编译移植）
 */
import com.google.gson.JsonObject;
import org.jetbrains.annotations.VisibleForTesting;

@VisibleForTesting
public interface IGeneratedBlockState {
    public JsonObject toJson();
}

