package org.apache.logging.log4j.core.config;

import java.io.File;
import java.io.InputStream;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.config.ConfigurationSource}：
 * 「配置从哪儿来」的载体（一个输入流 + 它对应的文件）。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public class org.apache.logging.log4j.core.config.ConfigurationSource {
 *   public static final org.apache.logging.log4j.core.config.ConfigurationSource NULL_SOURCE;
 *   public org.apache.logging.log4j.core.config.ConfigurationSource(java.io.InputStream, java.io.File);
 *   public java.io.File getFile();
 *   public java.io.InputStream getInputStream();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部。{@link #NULL_SOURCE} 是**真实例**（空流 + 无文件），上游对「没有配置源」
 * 的答案也是这个对象而不是 {@code null}；{@link #getFile()} 在无文件时返回 {@code null}（上游如此）。
 *
 * <p><b>没实现</b>：{@code COMPOSITE_SOURCE}、{@code (InputStream, Path)} 构造器、{@code URI}/{@code URL}
 * 一族与 {@code getSystemProperties}/{@code getLocation}。语料里对它们零引用，且都服务于
 * 「配置加载器」那条我们不走的路（见 {@code core/impl/Log4jContextFactory}）。
 */
public class ConfigurationSource {

    public static final ConfigurationSource NULL_SOURCE =
            new ConfigurationSource(InputStream.nullInputStream(), (File) null);

    private final InputStream stream;

    private final File file;

    public ConfigurationSource(InputStream stream, File file) {
        if (stream == null) {
            throw new IllegalArgumentException("配置流不得为空：上游用 NULL_SOURCE 表示「没有配置」，不用 null");
        }
        this.stream = stream;
        this.file = file;
    }

    public File getFile() {
        return file;
    }

    public InputStream getInputStream() {
        return stream;
    }
}
