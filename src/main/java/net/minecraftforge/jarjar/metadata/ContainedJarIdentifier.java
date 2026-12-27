package net.minecraftforge.jarjar.metadata;


/**
 * <p>upstream: net.minecraftforge:JarJar{Selector,Metadata,FileSystems}:0.3.19（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import java.util.Objects;

public final class ContainedJarIdentifier
{
    private final String group;
    private final String artifact;

    public ContainedJarIdentifier(String group, String artifact)
    {
        this.group = group;
        this.artifact = artifact;
    }

    public String group() {return group;}

    public String artifact() {return artifact;}

    @Override
    public boolean equals(Object obj)
    {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        final ContainedJarIdentifier that = (ContainedJarIdentifier) obj;
        return Objects.equals(this.group, that.group) &&
                 Objects.equals(this.artifact, that.artifact);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(group, artifact);
    }

    @Override
    public String toString()
    {
        return "ContainedJarIdentifier[" +
                 "group=" + group + ", " +
                 "artifact=" + artifact + ']';
    }
}
