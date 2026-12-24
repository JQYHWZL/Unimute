package org.apache.logging.log4j.core.config.plugins.visitors;

import java.lang.annotation.Annotation;
import java.lang.reflect.Member;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.Node;
import org.apache.logging.log4j.core.lookup.StrSubstitutor;

/**
 * 插件字段的取值访问器（对标 log4j-core 2.19.0 的
 * {@code org.apache.logging.log4j.core.config.plugins.visitors.PluginVisitor}）。
 *
 * <p>成员按上游 2.19.0 原文逐条声明。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public interface PluginVisitor<A extends Annotation> {

    PluginVisitor<A> setAnnotation(Annotation annotation);

    PluginVisitor<A> setAliases(String... aliases);

    PluginVisitor<A> setConversionType(Class<?> conversionType);

    PluginVisitor<A> setStrSubstitutor(StrSubstitutor substitutor);

    PluginVisitor<A> setMember(Member member);

    Object visit(Configuration configuration, Node node, LogEvent event, StringBuilder log);
}
