package net.minecraftforge.forgespi.locating;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.forgespi.language.IModInfo;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;

/**
 * 上游 forgespi 7.0.1 的 {@code net.minecraftforge.forgespi.locating.ForgeFeature}：
 * 以「特性名 → 测试器」注册的特性表（模组描述符里的 {@code [特性:值]} 依赖约束靠它求值）。
 * 未注册的特性落到 {@code MissingFeatureTest}（恒假 / 值 "NONE"）。
 */
public class ForgeFeature {

    private static final Map<String, IFeatureTest<?>> features = new HashMap<>();
    private static final MissingFeatureTest MISSING = new MissingFeatureTest();

    private ForgeFeature() {
    }

    public static <T> void registerFeature(String featureName, IFeatureTest<T> featureTest) {
        if (features.putIfAbsent(featureName, featureTest) != null) {
            throw new IllegalArgumentException("ForgeFeature with name " + featureName + " exists");
        }
    }

    public static boolean testFeature(Dist side, Bound bound) {
        return features.getOrDefault(bound.featureName(), MISSING).testSideWithString(side, bound.featureBound());
    }

    public static Object featureValue(Bound bound) {
        return features.getOrDefault(bound.featureName(), MISSING).featureValue();
    }

    /** 上游：描述符里一条特性约束（特性名 + 约束值 + 所在模组信息）。 */
    public record Bound(String featureName, String featureBound, IModInfo modInfo) {
        @SuppressWarnings("unchecked")
        public <T> T bound() {
            return (T) features.getOrDefault(this.featureName, MISSING).convertFromString(this.featureBound);
        }
    }

    private record MissingFeatureTest() implements IFeatureTest<Object> {
        @Override
        public IModInfo.DependencySide applicableSides() {
            return IModInfo.DependencySide.BOTH;
        }

        @Override
        public String featureValue() {
            return "NONE";
        }

        @Override
        public boolean test(Object o) {
            return false;
        }

        @Override
        public Object convertFromString(String value) {
            return null;
        }
    }

    public interface IFeatureTest<F> extends Predicate<F> {
        IModInfo.DependencySide applicableSides();

        F convertFromString(String var1);

        String featureValue();

        default boolean testSideWithString(Dist side, String value) {
            return !this.applicableSides().isContained(side) || this.test(this.convertFromString(value));
        }
    }

    public record BooleanFeatureTest(IModInfo.DependencySide applicableSides, boolean value) implements IFeatureTest<Boolean> {
        @Override
        public boolean test(Boolean aBoolean) {
            return aBoolean.equals(this.value);
        }

        @Override
        public String featureValue() {
            return Boolean.toString(this.value);
        }

        @Override
        public Boolean convertFromString(String value) {
            return Boolean.parseBoolean(value);
        }
    }

    public record VersionFeatureTest(IModInfo.DependencySide applicableSides, ArtifactVersion version) implements IFeatureTest<VersionRange> {
        public static VersionFeatureTest forVersionString(IModInfo.DependencySide side, String version) {
            return new VersionFeatureTest(side, new DefaultArtifactVersion(version));
        }

        @Override
        public String featureValue() {
            return this.version.toString();
        }

        @Override
        public boolean test(VersionRange versionRange) {
            return versionRange.containsVersion(this.version);
        }

        @Override
        public VersionRange convertFromString(String value) {
            try {
                return VersionRange.createFromVersionSpec(value);
            } catch (InvalidVersionSpecificationException e) {
                throw new IllegalArgumentException(e);
            }
        }
    }
}
