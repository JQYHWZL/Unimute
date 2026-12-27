package org.apache.logging.log4j.core.pattern;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.pattern.RegexReplacement}：
 * 「按正则替换」的封装，{@code %replace{%msg}{regex}{sub}」用它。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0）</h2>
 *
 * <pre>
 * public final class org.apache.logging.log4j.core.pattern.RegexReplacement {
 *   public java.lang.String format(java.lang.String);
 *   public java.lang.String toString();
 *   public static org.apache.logging.log4j.core.pattern.RegexReplacement createRegexReplacement(
 *       java.util.regex.Pattern, java.lang.String);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：全部三条。{@link #format(String)} 用 {@link Matcher#replaceAll} 做替换
 * （上游就是这一句，替换串里的 {@code $1}/{@code \}} 语义因此与 JDK 正则一致）；
 * {@link #createRegexReplacement} 在 {@code pattern} 为 {@code null} 时抛
 * {@link IllegalArgumentException}（上游同样拒绝，因为空正则会让每次 format 都炸在别处）。
 *
 * <p><b>没实现</b>：无。上游构造器是私有的，取实例的入口就是 {@code createRegexReplacement}。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public final class RegexReplacement {

    private final Pattern pattern;

    private final String substitution;

    private RegexReplacement(Pattern pattern, String substitution) {
        this.pattern = pattern;
        this.substitution = substitution;
    }

    public static RegexReplacement createRegexReplacement(Pattern pattern, String substitution) {
        if (pattern == null) {
            throw new IllegalArgumentException("正则不得为空：上游同样拒绝一个空 Pattern");
        }
        if (substitution == null) {
            throw new IllegalArgumentException("替换串不得为空：空替换串应当写成 \"\"，而不是 null");
        }
        return new RegexReplacement(pattern, substitution);
    }

    /** 上游对 {@code null} 输入的答案就是 {@code null}：表达式直接返回，保持同一个答案。 */
    public String format(String input) {
        return input == null ? null : pattern.matcher(input).replaceAll(substitution);
    }

    @Override
    public String toString() {
        return "RegexReplacement[" + pattern.pattern() + " -> " + substitution + "]";
    }
}
