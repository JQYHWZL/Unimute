package org.apache.logging.log4j.core.config;

import java.util.Objects;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.config.Property}：
 * 配置里声明的一条「键 → 值」属性（供 {@code ${name}} 插值用）。
 *
 * <p>上游 {@code javap -p} 原文：两个静态常量（{@code EMPTY_ARRAY}/{@code NULL_PROPERTY_NAME}）、
 * 三个字段（{@code name}/{@code value}/{@code isValue}）、{@code newProperty} 两个重载、
 * {@code getName}/{@code getValue}/{@code isValue}/{@code equals}/{@code hashCode}/{@code toString}。
 *
 * <p><b>已实现</b>：全部。{@code isValue} 区分「值是字面量」与「值要再插值」两档——
 * 上游的语义就是这一个 boolean，没有别的隐藏状态。
 */
public class Property {

    /** 上游: 空数组常量（配置里没有属性时用它，避免每次造空表）。 */
    public static final Property[] EMPTY_ARRAY = new Property[0];

    /** 上游: 「没有名字」的哨兵名。 */
    public static final String NULL_PROPERTY_NAME = "\0null\0";

    private final String name;

    private final String value;

    private final boolean isValue;

    public static Property createProperty(String name, String value) {
        return createProperty(name, value, false);
    }

    public static Property createProperty(String name, String value, boolean isValue) {
        return new Property(name, value, isValue);
    }

    /** 上游的别名（{@code newProperty} 与 {@code createProperty} 是同一件事）。 */
    public static Property newProperty(String name, String value) {
        return createProperty(name, value, false);
    }

    /** 上游的别名。 */
    public static Property newProperty(String name, String value, boolean isValue) {
        return createProperty(name, value, isValue);
    }

    private Property(String name, String value, boolean isValue) {
        this.name = Objects.requireNonNull(name, "name");
        this.value = Objects.requireNonNull(value, "value");
        this.isValue = isValue;
    }

    public String getName() {
        return this.name;
    }

    public String getValue() {
        return this.value;
    }

    public boolean isValue() {
        return this.isValue;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Property that)) {
            return false;
        }
        return this.isValue == that.isValue && this.name.equals(that.name) && this.value.equals(that.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.name, this.value, this.isValue);
    }

    @Override
    public String toString() {
        return this.name + "=" + this.value;
    }
}
