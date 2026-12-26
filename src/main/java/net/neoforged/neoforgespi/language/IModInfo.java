package net.neoforged.neoforgespi.language;

import org.apache.maven.artifact.versioning.ArtifactVersion;

/** NeoForge 1.21.1 的 {@code IModInfo}（事件面用到的元数据入口）。 */
public interface IModInfo {

    String getModId();

    ArtifactVersion getVersion();

    IModFileInfo getOwningFile();
}
