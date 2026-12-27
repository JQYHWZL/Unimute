package net.minecraftforge.jarjar.metadata.json;


/**
 * <p>upstream: net.minecraftforge:JarJar{Selector,Metadata,FileSystems}:0.3.19（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import com.google.gson.*;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;

import java.lang.reflect.Type;

public class ArtifactVersionSerializer implements JsonSerializer<ArtifactVersion>, JsonDeserializer<ArtifactVersion>
{
    @Override
    public ArtifactVersion deserialize(final JsonElement json, final Type typeOfT, final JsonDeserializationContext context) throws JsonParseException
    {
        if (!json.isJsonPrimitive()) {
            throw new JsonParseException("Expected a string, but got: " + json);
        }

        return new DefaultArtifactVersion(json.getAsString());
    }

    @Override
    public JsonElement serialize(final ArtifactVersion src, final Type typeOfSrc, final JsonSerializationContext context)
    {
        return new JsonPrimitive(src.toString());
    }
}
