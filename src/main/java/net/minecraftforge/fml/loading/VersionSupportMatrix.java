package net.minecraftforge.fml.loading;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.BiPredicate;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;

/**
 * 版本兼容矩阵（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 *
 * <p>先问 {@code standardLookup}；不满足时再查本类登记的覆盖项（键 {@code <type>.<lookupId>}）。
 * 上游在 {@code mcVersion == 1.20.1} 时登记一条 {@code mod.forge = 47.1.79}——按原样带上，
 * 版本串取自 {@link FMLLoader#versionInfo()} 而不是写死。
 */
public class VersionSupportMatrix {
    private static final HashMap<String, List<ArtifactVersion>> overrideVersions = new HashMap<>();

    private static void add(String key, String value) {
        overrideVersions.computeIfAbsent(key, k -> new ArrayList<>()).add(new DefaultArtifactVersion(value));
    }

    public static <T> boolean testVersionSupportMatrix(VersionRange declaredRange, String lookupId, String type,
            BiPredicate<String, VersionRange> standardLookup) {
        if (standardLookup.test(lookupId, declaredRange)) {
            return true;
        }
        List<ArtifactVersion> custom = overrideVersions.get(type + "." + lookupId);
        return custom != null && custom.stream().anyMatch(declaredRange::containsVersion);
    }

    static {
        if (FMLLoader.versionInfo().mcVersion().equals("1.20.1")) {
            VersionSupportMatrix.add("mod.forge", "47.1.79");
        }
    }
    // region forge1211gen2 net/minecraftforge/fml/loading/VersionSupportMatrix
    public  static boolean testVersionSupportMatrix(org.apache.maven.artifact.versioning.VersionRange a0, java.lang.String a1, java.lang.String a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.VersionSupportMatrix#testVersionSupportMatrix(Lorg/apache/maven/artifact/versioning/VersionRange;Ljava/lang/String;Ljava/lang/String;)Z");
    }
    // endregion forge1211gen2
}
