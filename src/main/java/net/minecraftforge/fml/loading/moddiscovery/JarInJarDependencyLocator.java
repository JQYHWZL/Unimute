package net.minecraftforge.fml.loading.moddiscovery;

import net.minecraftforge.forgespi.language.IModInfo;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;

/**
 * Jar-in-Jar 依赖定位器（对标 Forge 1.20.1 / 47.4.28
 * {@code net.minecraftforge.fml.loading.moddiscovery.JarInJarDependencyLocator}）。
 *
 * <p>本文件只写上游包内 record {@code ModWithVersionRange}：(模组元数据, 要求版本区间, 实到版本)，纯数据。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class JarInJarDependencyLocator {

    /** 上游包内 record {@code JarInJarDependencyLocator.ModWithVersionRange}：一条 JiJ 依赖匹配。纯数据。 */
    record ModWithVersionRange(IModInfo modInfo, VersionRange versionRange, ArtifactVersion artifactVersion) {
    }
}
