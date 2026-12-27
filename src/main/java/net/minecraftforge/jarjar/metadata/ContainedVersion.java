package net.minecraftforge.jarjar.metadata;


/**
 * <p>upstream: net.minecraftforge:JarJar{Selector,Metadata,FileSystems}:0.3.19（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;

import java.util.Objects;

public final class ContainedVersion
{
    private final VersionRange    range;
    private final ArtifactVersion artifactVersion;

    public ContainedVersion(VersionRange range, ArtifactVersion artifactVersion)
    {
        this.range = range;
        this.artifactVersion = artifactVersion;
    }

    public VersionRange range() {return range;}

    public ArtifactVersion artifactVersion() {return artifactVersion;}

    @Override
    public boolean equals(Object obj)
    {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        final ContainedVersion that = (ContainedVersion) obj;
        return Objects.equals(this.range, that.range) &&
                 Objects.equals(this.artifactVersion, that.artifactVersion);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(range, artifactVersion);
    }

    @Override
    public String toString()
    {
        return "ContainedVersion[" +
                 "range=" + range + ", " +
                 "artifactVersion=" + artifactVersion + ']';
    }
}
