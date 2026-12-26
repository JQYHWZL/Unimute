// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/ModMismatchEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.event.IModBusEvent;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import net.neoforged.neoforgespi.language.IModInfo;
/**
 * NeoForge 1.21.1 模组版本不一致事件垫片。
 *
 * upstream: NeoForge 1.21.1 net.neoforged.neoforge.event.ModMismatchEvent —— MismatchedVersionInfo.wasUpgrade() 中 newVersion == null 表示「缺失版本」分支（同 record 的 isMissing() 即判 newVersion == null），缺失不算升级故返回 false，随后才比较版本大小，与上游原实现一致。
 */
public class ModMismatchEvent extends Event implements IModBusEvent {
    
    private final net.minecraft.class_32.class_7411 levelDirectory;

    
    private final HashMap<String, MismatchedVersionInfo> versionDifferences;

    
    private final HashMap<String, ModContainer> resolved;

    
    public ModMismatchEvent(net.minecraft.class_32.class_7411 levelDirectory, Map<String, ArtifactVersion> previousVersions, Map<String, ArtifactVersion> missingVersions) {
        this.levelDirectory = levelDirectory;
        this.resolved = new HashMap<>(previousVersions.size());
        this.versionDifferences = new HashMap<>();
        previousVersions.forEach((modId, version) -> versionDifferences.put(modId, new MismatchedVersionInfo(version, ModList.get()
                .getModContainerById(modId)
                .map(ModContainer::getModInfo)
                .map(IModInfo::getVersion)
                .orElse(null))));

        missingVersions.forEach((modId, version) -> versionDifferences.put(modId, new MismatchedVersionInfo(version, null)));
    }

    
    public net.minecraft.class_32.class_7411 getLevelDirectory() {
        return this.levelDirectory;
    }

    
    
    public ArtifactVersion getPreviousVersion(String modId) {
        var versionDifference = this.versionDifferences.get(modId);

        return versionDifference != null ? versionDifference.oldVersion() : null;
    }

    
    public ArtifactVersion getCurrentVersion(String modId) {
        var versionDifference = this.versionDifferences.get(modId);

        return versionDifference != null ? versionDifference.newVersion() : null;
    }

    
    public void markResolved(String modId) {
        final var resolvedBy = ModLoadingContext.get().getActiveContainer();
        resolved.putIfAbsent(modId, resolvedBy);
    }

    
    public boolean wasResolved(String modId) {
        return this.resolved.containsKey(modId);
    }

    public Optional<MismatchedVersionInfo> getVersionDifference(String modid) {
        return Optional.ofNullable(this.versionDifferences.get(modid));
    }

    public Optional<ModContainer> getResolver(String modid) {
        return Optional.ofNullable(this.resolved.get(modid));
    }

    public boolean anyUnresolved() {
        return resolved.size() < versionDifferences.size();
    }

    public Stream<MismatchResolutionResult> getUnresolved() {
        return versionDifferences.keySet().stream()
                .filter(modid -> !resolved.containsKey(modid))
                .map(unresolved -> new MismatchResolutionResult(unresolved, versionDifferences.get(unresolved), null))
                .sorted(Comparator.comparing(MismatchResolutionResult::modid));
    }

    public boolean anyResolved() {
        return !resolved.isEmpty();
    }

    public Stream<MismatchResolutionResult> getResolved() {
        return resolved.keySet().stream()
                .filter(versionDifferences::containsKey)
                .map(modid -> new MismatchResolutionResult(modid, versionDifferences.get(modid), resolved.get(modid)))
                .sorted(Comparator.comparing(MismatchResolutionResult::modid));
    }

    public record MismatchResolutionResult(String modid, MismatchedVersionInfo versionDifference,  ModContainer resolver) {
        public boolean wasSelfResolved() {
            return resolver != null && resolver.getModId().equals(modid);
        }
    }

    public record MismatchedVersionInfo(ArtifactVersion oldVersion,  ArtifactVersion newVersion) {
        public boolean isMissing() {
            return newVersion == null;
        }

        public boolean wasUpgrade() {
            if (newVersion == null) return false;
            return newVersion.compareTo(oldVersion) > 0;
        }
    }
}
