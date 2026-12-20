/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/modlauncher/java/org/spongepowered/asm/service/modlauncher/Blackboard.java
 *
 * 本文件原样抄入后内部化。改动：上游把属性存在 ModLauncher 的 {@code TypesafeMap} 黑板里；
 * 我们运行期没有 ModLauncher（唯一主导原则：上游加载器不进运行期），所以换成**我们自己的一张表**，
 * 键对象由本类自己造（上游的键也由本类造，只是底层落点不同）。四条语义逐条保留，包括最容易被抄错的那条：
 * {@code setProperty} 是 {@code computeIfAbsent} 语义——**同一个键第二次写入不会覆盖第一次**。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本运行时的 {@link IGlobalPropertyService} 实现：一张并发表 + 按名缓存的键对象。
 *
 * <p>为什么不是走 {@code MixinServiceAbstract} 的 {@code Modules}：那套是 mixin 服务的扩展点，
 * 属性袋本身没有任何宿主依赖，一张表就是它的全部内容。
 *
 * <p><b>与上游逐条对齐</b>（上游 {@code Blackboard}）：
 * <ul>
 *   <li>{@code resolveKey(name)}：按名缓存，同一个名字永远拿到同一个键对象
 *       （模组用 {@code ==} 比键是合法写法，必须成立）；</li>
 *   <li>{@code getProperty(key)}：等价于 {@code getProperty(key, null)}；</li>
 *   <li>{@code setProperty(key, value)}：**只在键不存在时写入**（上游 {@code computeIfAbsent}）；</li>
 *   <li>{@code getPropertyString(key, defaultValue)}：直接转发 {@code getProperty(key, defaultValue)}（上游同一句）。</li>
 * </ul>
 */
public final class PropertyStore implements IGlobalPropertyService {

    /** 上游 {@code Blackboard.Key}：包着一层名字的键；没有可读面（{@link IPropertyKey} 是空标记接口）。 */
    static final class Key implements IPropertyKey {

        private final String name;

        Key(String name) {
            this.name = name;
        }

        @Override
        public String toString() {
            return this.name;
        }
    }

    private final Map<String, IPropertyKey> keys = new ConcurrentHashMap<>();

    private final Map<IPropertyKey, Object> values = new ConcurrentHashMap<>();

    @Override
    public IPropertyKey resolveKey(String name) {
        if (name == null) {
            throw new IllegalArgumentException("属性键名不得为空：上游按名字取/造键，空名字会让所有空名键撞成一个");
        }
        return this.keys.computeIfAbsent(name, Key::new);
    }

    @Override
    public <T> T getProperty(IPropertyKey key) {
        return getProperty(key, null);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getProperty(IPropertyKey key, T defaultValue) {
        if (key == null) {
            return defaultValue;
        }
        Object value = this.values.get(key);
        return value == null ? defaultValue : (T) value;
    }

    @Override
    public void setProperty(IPropertyKey key, Object value) {
        if (key == null) {
            throw new IllegalArgumentException("属性键不得为空：上游的黑板以键为索引，空键无处可落");
        }
        if (value == null) {
            // 上游 computeIfAbsent 不接受 null 值（会抛 NPE）；这里同样拒绝，而不是把 null 当成「删掉」
            throw new IllegalArgumentException("属性值不得为空：上游 computeIfAbsent 对 null 值是未定义形态");
        }
        this.values.putIfAbsent(key, value);
    }

    @Override
    public String getPropertyString(IPropertyKey key, String defaultValue) {
        return getProperty(key, defaultValue);
    }
}
