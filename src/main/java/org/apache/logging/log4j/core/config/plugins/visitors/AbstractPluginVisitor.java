package org.apache.logging.log4j.core.config.plugins.visitors;

import java.lang.annotation.Annotation;
import java.lang.reflect.Member;
import java.util.Map;
import java.util.Objects;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.lookup.StrSubstitutor;
import org.apache.logging.log4j.status.StatusLogger;
import org.apache.logging.log4j.util.Strings;

/**
 * {@link PluginVisitor} 的公共基类（对标 log4j-core 2.19.0 的
 * {@code org.apache.logging.log4j.core.config.plugins.visitors.AbstractPluginVisitor}）。
 *
 * <p>成员与上游一致；两处按本仓可用的面做了等价实现（都有说明）：
 * <ul>
 *   <li>{@code convert}：上游调 {@code TypeConverters.convert(...)}，本仓该静态方法未落地，
 *       这里按类型做等价的解析（基本类型/包装类型/Character/Boolean/字符串，其余回退 {@code value}）；</li>
 *   <li>{@code appendKeyDqValue}：上游的 {@code StringBuilders.appendKeyDqValue}，这里实现同一形状
 *       （{@code key="value"}）。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public abstract class AbstractPluginVisitor<A extends Annotation> implements PluginVisitor<A> {

    protected static final Logger LOGGER = StatusLogger.getLogger();

    protected final Class<A> clazz;
    protected A annotation;
    protected String[] aliases;
    protected Class<?> conversionType;
    protected StrSubstitutor substitutor;
    protected Member member;

    protected AbstractPluginVisitor(final Class<A> clazz) {
        this.clazz = clazz;
    }

    @SuppressWarnings("unchecked")
    @Override
    public PluginVisitor<A> setAnnotation(final Annotation anAnnotation) {
        final Annotation a = Objects.requireNonNull(anAnnotation, "No annotation was provided");
        if (this.clazz.isInstance(a)) {
            this.annotation = (A) a;
        }
        return this;
    }

    @Override
    public PluginVisitor<A> setAliases(final String... someAliases) {
        this.aliases = someAliases;
        return this;
    }

    @Override
    public PluginVisitor<A> setConversionType(final Class<?> aConversionType) {
        this.conversionType = Objects.requireNonNull(aConversionType, "No conversion type class was provided");
        return this;
    }

    @Override
    public PluginVisitor<A> setStrSubstitutor(final StrSubstitutor aSubstitutor) {
        this.substitutor = Objects.requireNonNull(aSubstitutor, "No StrSubstitutor was provided");
        return this;
    }

    @Override
    public PluginVisitor<A> setMember(final Member aMember) {
        this.member = aMember;
        return this;
    }

    protected static String removeAttributeValue(final Map<String, String> attributes, final String name,
            final String... aliases) {
        for (final Map.Entry<String, String> entry : attributes.entrySet()) {
            final String key = entry.getKey();
            final String value = entry.getValue();
            if (key.equalsIgnoreCase(name)) {
                attributes.remove(key);
                return value;
            }
            if (aliases != null) {
                for (final String alias : aliases) {
                    if (key.equalsIgnoreCase(alias)) {
                        attributes.remove(key);
                        return value;
                    }
                }
            }
        }
        return null;
    }

    protected Object convert(final String value, final Object defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        final String trimmed = Strings.trimToNull(value);
        if (conversionType == null || conversionType == String.class || conversionType == Object.class) {
            return value;
        }
        if (conversionType == int.class || conversionType == Integer.class) {
            return Integer.valueOf(trimmed);
        }
        if (conversionType == long.class || conversionType == Long.class) {
            return Long.valueOf(trimmed);
        }
        if (conversionType == boolean.class || conversionType == Boolean.class) {
            return Boolean.valueOf(trimmed);
        }
        if (conversionType == float.class || conversionType == Float.class) {
            return Float.valueOf(trimmed);
        }
        if (conversionType == double.class || conversionType == Double.class) {
            return Double.valueOf(trimmed);
        }
        if (conversionType == byte.class || conversionType == Byte.class) {
            return Byte.valueOf(trimmed);
        }
        if (conversionType == short.class || conversionType == Short.class) {
            return Short.valueOf(trimmed);
        }
        if (conversionType == char.class || conversionType == Character.class) {
            return trimmed.charAt(0);
        }
        return value;
    }

    /** 上游 {@code StrSubstitutor.replace(event, value)} 的等价写法（本仓 StrSubstitutor 只有 String 版）。 */
    protected String replace(final LogEvent event, final String value) {
        return value == null ? null : substitutor.replace(value);
    }

    /** 上游 {@code StringBuilders.appendKeyDqValue(log, key, value)} 的等价写法。 */
    protected static void appendKeyDqValue(final StringBuilder log, final String key, final Object value) {
        log.append(key).append("=\"").append(value).append('"');
    }
}
