package org.apache.logging.log4j.core.lookup;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.lookup.StrSubstitutor}：
 * 配置字符串里的 {@code ${name}} 替换（含 {@code ${name:-default}} 这种带缺省的写法）。
 *
 * <h2>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）</h2>
 *
 * <pre>
 * public class org.apache.logging.log4j.core.lookup.StrSubstitutor {
 *   public org.apache.logging.log4j.core.lookup.StrSubstitutor();
 *   public org.apache.logging.log4j.core.lookup.StrSubstitutor(java.util.Map&lt;java.lang.String, java.lang.String&gt;);
 *   public org.apache.logging.log4j.core.lookup.StrSubstitutor(java.util.Properties);
 *   public java.lang.String replace(java.lang.String);
 *   public java.lang.String replace(java.lang.Object);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部成员。语义按上游：{@code ${name}} 用变量表里的值替换；
 * 变量不在时**原位保留** {@code ${name}}（上游对「查不到」的答案就是保留原文，不是替换成空串）；
 * {@code ${name:-fallback}} 在变量不在时用 {@code fallback}；{@code $$} 是转义，输出一个 {@code $}。
 *
 * <p><b>没实现</b>：{@code StrMatcher} / {@code StrLookup} 一族（定界符与查找器的可插拔版本）、
 * 递归替换（上游对嵌套替换有循环上限）、{@code ConfigurationAware} 接口——语料对它们零引用。
 * 不支持自定义定界符时，调用方拿到的是 {@code NoSuchMethodError}，不会得到「用了你的定界符但没生效」。
 */
public class StrSubstitutor implements org.apache.logging.log4j.core.config.ConfigurationAware {

    private final Map<String, String> variables;

    /** 上游: 挂上来的配置（{@code setConfiguration}）。我们只记住它，属性替换仍走构造时那张表。 */
    private org.apache.logging.log4j.core.config.Configuration configuration;

    /**
     * 上游: {@code ConfigurationAware#setConfiguration} —— 记下配置。
     *
     * <p>上游在这之后会从配置的 {@code StrLookup} 里取变量；我们没有那条查找链（见类注释），
     * 所以只记下来（可读），替换仍然用构造时给的那张表——不假装从配置里读到了值。
     */
    @Override
    public void setConfiguration(org.apache.logging.log4j.core.config.Configuration configuration) {
        this.configuration = configuration;
    }

    /** 诊断入口：挂上来的配置（没有则为 {@code null}，与上游「没挂」同一取值）。 */
    public org.apache.logging.log4j.core.config.Configuration getConfiguration() {
        return this.configuration;
    }

    public StrSubstitutor() {
        this(new HashMap<>());
    }

    public StrSubstitutor(Map<String, String> variables) {
        this.variables = variables == null ? new HashMap<>() : new HashMap<>(variables);
    }

    public StrSubstitutor(Properties properties) {
        this(toMap(properties));
    }

    /** 上游对 {@code null} 输入的答案就是 {@code null}（不是空串）：表达式直接返回，保持同一个答案。 */
    public String replace(String text) {
        return text == null ? null : substitute(text);
    }

    private String substitute(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int index = 0;
        while (index < text.length()) {
            char character = text.charAt(index);
            if (character == '$' && index + 1 < text.length() && text.charAt(index + 1) == '$') {
                out.append('$');
                index += 2;
                continue;
            }
            int open = character == '$' && index + 1 < text.length() && text.charAt(index + 1) == '{' ? index : -1;
            if (open < 0) {
                out.append(character);
                index++;
                continue;
            }
            int close = text.indexOf('}', open + 2);
            if (close < 0) {
                out.append(text, open, text.length());
                break;
            }
            String expression = text.substring(open + 2, close);
            out.append(resolve(expression));
            index = close + 1;
        }
        return out.toString();
    }

    public String replace(Object value) {
        return value == null ? null : replace(String.valueOf(value));
    }

    /** {@code name} 或 {@code name:-default}。查不到且没有缺省时**保留原文**（上游语义）。 */
    private String resolve(String expression) {
        int separator = expression.indexOf(":-");
        String name = separator < 0 ? expression : expression.substring(0, separator);
        String fallback = separator < 0 ? null : expression.substring(separator + 2);
        String value = variables.get(name);
        if (value != null) {
            return value;
        }
        if (fallback != null) {
            return fallback;
        }
        return "${" + expression + "}";
    }

    private static Map<String, String> toMap(Properties properties) {
        Map<String, String> copy = new HashMap<>();
        for (String name : properties.stringPropertyNames()) {
            copy.put(name, properties.getProperty(name));
        }
        return copy;
    }
}
