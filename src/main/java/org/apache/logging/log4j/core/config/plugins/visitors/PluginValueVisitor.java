package org.apache.logging.log4j.core.config.plugins.visitors;

import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.Node;
import org.apache.logging.log4j.core.config.plugins.PluginValue;
import org.apache.logging.log4j.util.Strings;

/**
 * {@code @PluginValue} 的访问器（对标 log4j-core 2.19.0 的
 * {@code org.apache.logging.log4j.core.config.plugins.visitors.PluginValueVisitor}）。
 *
 * <p>行为与上游一致：优先取元素值，其次按名取属性；两者都写时打一条错误日志并采用元素值；
 * 按注解的 {@code substitute} 决定是否展开变量。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public class PluginValueVisitor extends AbstractPluginVisitor<PluginValue> {

    public PluginValueVisitor() {
        super(PluginValue.class);
    }

    @Override
    public Object visit(final Configuration configuration, final Node node, final LogEvent event,
            final StringBuilder log) {
        final String name = this.annotation.value();
        final String elementValue = node.getValue();
        final String attributeValue = (String) node.getAttributes().get(name);
        String rawValue;
        if (Strings.isNotEmpty(elementValue)) {
            if (Strings.isNotEmpty(attributeValue)) {
                LOGGER.error("Configuration contains {} with both attribute value ({}) AND element"
                        + " value ({}). Please specify only one value. Using the element value.",
                        node.getName(), attributeValue, elementValue);
            }
            rawValue = elementValue;
        } else {
            rawValue = removeAttributeValue(node.getAttributes(), name);
        }
        final String value = this.annotation.substitute() ? replace(event, rawValue) : rawValue;
        appendKeyDqValue(log, name, value);
        return value;
    }
}
