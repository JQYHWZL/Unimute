package net.fabricmc.loader.metadata;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.loader.api.metadata.ContactInformation;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.metadata.MapBackedContactInformation}：
 * 用一张 {@code String→String} 表作答的联系方式。
 *
 * <p>依据：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p -c}——构造器把入参经
 * {@code Collections.unmodifiableMap} 收进私有字段；{@code get(key)} 是
 * {@code Optional.ofNullable(map.get(key))}；{@code asMap()} 直接返回那张只读表。
 *
 * <p>实现情况：三个成员全部实现（逐字节对齐上游）；未实现成员：无。
 */
public class MapBackedContactInformation implements ContactInformation {

    private final Map<String, String> map;

    public MapBackedContactInformation(Map<String, String> map) {
        this.map = Collections.unmodifiableMap(map);
    }

    @Override
    public Optional<String> get(String key) {
        return Optional.ofNullable(map.get(key));
    }

    @Override
    public Map<String, String> asMap() {
        return map;
    }
}
