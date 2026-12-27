package net.minecraftforge.forgespi.language;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;

/**
 * Maven 版本范围串的薄包装（对标 {@code net.minecraftforge:forgespi:7.0.1} 里同名类，按反编译源对齐）：
 * 解析失败记 fatal 并包成 {@link RuntimeException} 抛出。
 */
public final class MavenVersionAdapter {
    private static final Logger LOGGER = LogManager.getLogger();

    private MavenVersionAdapter() {
    }

    public static VersionRange createFromVersionSpec(String spec) {
        try {
            return VersionRange.createFromVersionSpec(spec);
        } catch (InvalidVersionSpecificationException e) {
            LOGGER.fatal("Failed to parse version spec {}", spec, e);
            throw new RuntimeException("Failed to parse spec", e);
        }
    }
}
