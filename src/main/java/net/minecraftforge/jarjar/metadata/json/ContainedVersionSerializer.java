package net.minecraftforge.jarjar.metadata.json;


/**
 * <p>upstream: net.minecraftforge:JarJar{Selector,Metadata,FileSystems}:0.3.19（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import com.google.gson.*;
import net.minecraftforge.jarjar.metadata.ContainedVersion;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;

import java.lang.reflect.Type;

public class ContainedVersionSerializer implements JsonSerializer<ContainedVersion>, JsonDeserializer<ContainedVersion>
{
    @Override
    public ContainedVersion deserialize(final JsonElement json, final Type typeOfT, final JsonDeserializationContext context) throws JsonParseException
    {
        if (!json.isJsonObject())
            throw new JsonParseException("Expected object");

        final JsonObject jsonObject = json.getAsJsonObject();
        final VersionRange range = context.deserialize(jsonObject.get("range"), VersionRange.class);
        final ArtifactVersion artifactVersion = context.deserialize(jsonObject.get("artifactVersion"), ArtifactVersion.class);
        return new ContainedVersion(range, artifactVersion);
    }

    @Override
    public JsonElement serialize(final ContainedVersion src, final Type typeOfSrc, final JsonSerializationContext context)
    {
        final JsonObject jsonObject = new JsonObject();
        jsonObject.add("range", context.serialize(src.range()));
        jsonObject.add("artifactVersion", context.serialize(src.artifactVersion()));
        return jsonObject;
    }
}
