package net.fabricmc.loader.api;

import java.util.Collection;

/**
 * 上游 {@code fabric-loader 0.20.1} 的 {@code MappingResolver} 面（类型由我们提供）。
 *
 * <p>实现是 {@code dev.unimute.host.HostMappingResolver}：答案全部来自宿主本次启动真实装配的映射表
 * （投影表 + Yarn 表 + 启动期登记的 official 表），不做「返回入参」式的假映射——表里查不到这一条时
 * 原样返回是上游 {@code MappingResolver} javadoc 写明的语义，不是编一个名字出来。语义与口径见实现类注释。
 */
public interface MappingResolver {

    Collection<String> getNamespaces();

    String getCurrentRuntimeNamespace();

    String mapClassName(String namespace, String className);

    String unmapClassName(String targetNamespace, String className);

    String mapFieldName(String namespace, String owner, String name, String descriptor);

    String mapMethodName(String namespace, String owner, String name, String descriptor);
}
