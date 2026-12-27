package net.minecraftforge.client.model.obj;

import com.google.common.collect.Maps;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.util.Map;
import net.minecraft.class_310;
import net.minecraft.class_2960;
import net.minecraft.class_3298;
import net.minecraft.class_3300;
import net.minecraft.class_4013;
import net.minecraft.class_3518;
import net.minecraftforge.client.model.geometry.IGeometryLoader;
import net.minecraftforge.client.model.obj.ObjMaterialLibrary;
import net.minecraftforge.client.model.obj.ObjModel;
import net.minecraftforge.client.model.obj.ObjTokenizer;

public class ObjLoader
implements IGeometryLoader,
class_4013 {
    public static ObjLoader INSTANCE = new ObjLoader();
    private final Map<ObjModel.ModelSettings, ObjModel> modelCache = Maps.newConcurrentMap();
    private final Map<class_2960, ObjMaterialLibrary> materialCache = Maps.newConcurrentMap();
    private class_3300 manager = class_310.method_1551().method_1478();

    public void method_14491(class_3300 resourceManager) {
        this.modelCache.clear();
        this.materialCache.clear();
        this.manager = resourceManager;
    }

    @Override
    public ObjModel read(JsonObject jsonObject, JsonDeserializationContext deserializationContext) {
        if (!jsonObject.has("model")) {
            throw new JsonParseException("OBJ Loader requires a 'model' key that points to a valid .OBJ model.");
        }
        String modelLocation = jsonObject.get("model").getAsString();
        boolean automaticCulling = class_3518.method_15258((JsonObject)jsonObject, (String)"automatic_culling", (boolean)true);
        boolean shadeQuads = class_3518.method_15258((JsonObject)jsonObject, (String)"shade_quads", (boolean)true);
        boolean flipV = class_3518.method_15258((JsonObject)jsonObject, (String)"flip_v", (boolean)false);
        boolean emissiveAmbient = class_3518.method_15258((JsonObject)jsonObject, (String)"emissive_ambient", (boolean)true);
        String mtlOverride = class_3518.method_15253((JsonObject)jsonObject, (String)"mtl_override", null);
        return this.loadModel(new ObjModel.ModelSettings(class_2960.method_60654(modelLocation), automaticCulling, shadeQuads, flipV, emissiveAmbient, mtlOverride));
    }

    public ObjModel loadModel(ObjModel.ModelSettings settings) {
        return this.modelCache.computeIfAbsent(settings, data -> {
            class_3298 resource = (class_3298) this.manager.method_14486(settings.modelLocation()).orElseThrow();
            try (ObjTokenizer tokenizer = new ObjTokenizer(resource.method_14482())) {
                return ObjModel.parse(tokenizer, settings);
            } catch (IOException e) {
                throw new RuntimeException("Could not read OBJ model", e);
            }
        });
    }

    public ObjMaterialLibrary loadMaterialLibrary(class_2960 materialLocation) {
        return this.materialCache.computeIfAbsent(materialLocation, location -> {
            class_3298 resource = (class_3298) this.manager.method_14486(location).orElseThrow();
            try (ObjTokenizer rdr = new ObjTokenizer(resource.method_14482())) {
                return new ObjMaterialLibrary(rdr);
            } catch (IOException e) {
                throw new RuntimeException("Could not read OBJ material library", e);
            }
        });
    }
    // region forge1211gen net/minecraftforge/client/model/obj/ObjLoader
    public void onResourceManagerReload(net.minecraft.class_3300 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.obj.ObjLoader#onResourceManagerReload(Lnet/minecraft/class_3300;)V");
    }
    // endregion forge1211gen
}
