package net.minecraftforge.jarjar.metadata.json;


/**
 * <p>upstream: net.minecraftforge:JarJar{Selector,Metadata,FileSystems}:0.3.19（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import com.google.gson.*;
import net.minecraftforge.jarjar.metadata.ContainedJarIdentifier;

import java.lang.reflect.Type;

public class ContainedJarIdentifierSerializer implements JsonSerializer<ContainedJarIdentifier>, JsonDeserializer<ContainedJarIdentifier>
{
    @Override
    public ContainedJarIdentifier deserialize(final JsonElement json, final Type typeOfT, final JsonDeserializationContext context) throws JsonParseException
    {
        if (!json.isJsonObject())
            throw new JsonParseException("Expected object");

        final JsonObject jsonObject = json.getAsJsonObject();
        final String group = jsonObject.get("group").getAsString();
        final String artifact = jsonObject.get("artifact").getAsString();
        return new ContainedJarIdentifier(group, artifact);
    }

    @Override
    public JsonElement serialize(final ContainedJarIdentifier src, final Type typeOfSrc, final JsonSerializationContext context)
    {
        final JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("group", src.group());
        jsonObject.addProperty("artifact", src.artifact());
        return jsonObject;
    }
}
