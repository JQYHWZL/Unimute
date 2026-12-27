package net.minecraftforge.jarjar.metadata.json;


/**
 * <p>upstream: net.minecraftforge:JarJar{Selector,Metadata,FileSystems}:0.3.19（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import net.minecraftforge.jarjar.metadata.ContainedJarMetadata;
import net.minecraftforge.jarjar.metadata.Metadata;

import java.lang.reflect.Type;
import java.util.List;

public class MetadataSerializer implements JsonSerializer<Metadata>, JsonDeserializer<Metadata>
{
    private static final TypeToken<List<ContainedJarMetadata>> LIST_TOKEN = new TypeToken<List<ContainedJarMetadata>>() {};

    @Override
    public Metadata deserialize(final JsonElement json, final Type typeOfT, final JsonDeserializationContext context) throws JsonParseException
    {
        if (!json.isJsonObject())
            throw new JsonParseException("Expected object");

        final JsonObject jsonObject = json.getAsJsonObject();
        final List<ContainedJarMetadata> jars = context.deserialize(jsonObject.get("jars"), LIST_TOKEN.getType());
        return new Metadata(jars);
    }

    @Override
    public JsonElement serialize(final Metadata src, final Type typeOfSrc, final JsonSerializationContext context)
    {
        final JsonObject json = new JsonObject();
        json.add("jars", context.serialize(src.jars()));
        return json;
    }
}
