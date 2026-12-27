package org.apache.logging.log4j.core.config.plugins.visitors;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.Node;
import org.apache.logging.log4j.core.config.plugins.PluginElement;
import org.apache.logging.log4j.core.config.plugins.util.PluginType;

/**
 * {@code @PluginElement} 的访问器（对标 log4j-core 2.19.0 的
 * {@code org.apache.logging.log4j.core.config.plugins.visitors.PluginElementVisitor}）。
 *
 * <p>行为与上游一致：数组型按元素名或类型匹配全部子节点并反射建数组（空表返回空数组），
 * 单体按名找第一个匹配的子节点，否则返回 {@code null} 并在调试行写 {@code name=null}。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public class PluginElementVisitor extends AbstractPluginVisitor<PluginElement> {

    public PluginElementVisitor() {
        super(PluginElement.class);
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public Object visit(final Configuration configuration, final Node node, final LogEvent event,
            final StringBuilder log) {
        final String name = this.annotation.value();
        if (this.conversionType.isArray()) {
            setConversionType(this.conversionType.getComponentType());
            final List<Object> values = new ArrayList<>();
            final Collection<Node> used = new ArrayList<>();
            log.append("={");
            boolean first = true;
            for (final Object childObject0 : node.getChildren()) {
                final Node child = (Node) childObject0;
                final PluginType<?> childType = child.getType();
                if (name.equalsIgnoreCase(childType.getElementName())
                        || this.conversionType.isAssignableFrom(childType.getPluginClass())) {
                    if (!first) {
                        log.append(", ");
                    }
                    first = false;
                    used.add(child);
                    final Object childObject = child.getObject();
                    if (childObject == null) {
                        LOGGER.error("Null object returned for {} in {}.", child.getName(), node.getName());
                        continue;
                    }
                    if (childObject.getClass().isArray()) {
                        log.append(Arrays.toString((Object[]) childObject)).append('}');
                        node.getChildren().removeAll(used);
                        return childObject;
                    }
                    log.append(child.toString());
                    values.add(childObject);
                }
            }
            log.append('}');
            if (!values.isEmpty() && !this.conversionType.isAssignableFrom(values.get(0).getClass())) {
                LOGGER.error("Attempted to assign attribute {} to list of type {} which is incompatible with {}.",
                        name, values.get(0).getClass(), this.conversionType);
                return null;
            }
            node.getChildren().removeAll(used);
            final Object[] array = (Object[]) Array.newInstance(this.conversionType, values.size());
            for (int i = 0; i < array.length; i++) {
                array[i] = values.get(i);
            }
            return array;
        }
        final Node namedNode = findNamedNode(name, node.getChildren());
        if (namedNode == null) {
            log.append(name).append("=null");
            return null;
        }
        log.append(namedNode.getName()).append('(').append(namedNode.toString()).append(')');
        node.getChildren().remove(namedNode);
        return namedNode.getObject();
    }

    @SuppressWarnings("rawtypes")
    private Node findNamedNode(final String name, final Iterable children) {
        for (final Object o : children) {
            final Node child = (Node) o;
            final PluginType<?> childType = child.getType();
            if (name.equalsIgnoreCase(childType.getElementName())
                    || this.conversionType.isAssignableFrom(childType.getPluginClass())) {
                return child;
            }
        }
        return null;
    }
}
