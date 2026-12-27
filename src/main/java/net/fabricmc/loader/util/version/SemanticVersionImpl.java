package net.fabricmc.loader.util.version;

import java.util.Optional;
import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.util.version.SemanticVersionImpl}
 * （已弃用的旧包名版本）：包一层 {@link SemanticVersion} 作答。
 *
 * <p>依据：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p -c}——字段
 * {@code private final SemanticVersion parent}；公开构造器
 * {@code (String, boolean)} 调 {@code SemanticVersion.parse(string)}（第二个参数上游不读）；
 * 其余成员逐个转发 {@code parent}；{@code equalsComponentsExactly} 按段数最大值逐段比。
 *
 * <p>实现情况：全部公开成员按上游字节逐条实现；未实现成员：无。
 */
@Deprecated
public class SemanticVersionImpl implements SemanticVersion {

    private final SemanticVersion parent;

    protected SemanticVersionImpl() {
        this.parent = null;
    }

    public SemanticVersionImpl(String version, boolean storeX) throws VersionParsingException {
        this.parent = SemanticVersion.parse(version);
    }

    @Override
    public int getVersionComponentCount() {
        return parent.getVersionComponentCount();
    }

    @Override
    public int getVersionComponent(int position) {
        return parent.getVersionComponent(position);
    }

    @Override
    public Optional<String> getPrereleaseKey() {
        return parent.getPrereleaseKey();
    }

    @Override
    public Optional<String> getBuildKey() {
        return parent.getBuildKey();
    }

    @Override
    public String getFriendlyString() {
        return parent.getFriendlyString();
    }

    @Override
    public boolean equals(Object o) {
        return parent.equals(o);
    }

    @Override
    public int hashCode() {
        return parent.hashCode();
    }

    @Override
    public String toString() {
        return parent.toString();
    }

    @Override
    public boolean hasWildcard() {
        return parent.hasWildcard();
    }

    public boolean equalsComponentsExactly(SemanticVersionImpl other) {
        for (int i = 0; i < Math.max(getVersionComponentCount(), other.getVersionComponentCount()); i++) {
            if (getVersionComponent(i) != other.getVersionComponent(i)) {
                return false;
            }
        }

        return true;
    }

    @Override
    public int compareTo(Version o) {
        return parent.compareTo(o);
    }
}
