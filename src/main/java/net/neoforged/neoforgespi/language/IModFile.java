package net.neoforged.neoforgespi.language;

import java.nio.file.Path;

/** NeoForge 1.21.1 的 {@code IModFile}（事件面用到的资源定位入口）。 */
public interface IModFile {

    Path findResource(String path);
}
