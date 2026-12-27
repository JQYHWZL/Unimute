package org.apache.logging.log4j.core.config;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.config.ConfigurationFactory}：
 * 按配置源造出 {@link Configuration} 的工厂（上游按 {@code log4j2.xml}/{@code .json}/... 各有一个子类）。
 *
 * <h2>为什么是空壳以外的东西：它必须存在，但不提供「造配置」</h2>
 *
 * <p>语料里对它的引用是**类型引用**；本宿主没有 log4j-core 的装配链（见
 * {@code core/impl/Log4jContextFactory}），所以 {@code getConfiguration(...)} 一类成员**不声明**——
 * 声明一个返回 {@code null} 的版本会让调用方以为「配置加载失败」，而真实原因是「我们不加载配置」。
 *
 * <p>对齐：上游是 {@code public abstract class ConfigurationFactory extends
 * core.config.builder.api.ConfigurationBuilderFactory}（2.19.0）。这里不声明父类
 * （{@code ConfigurationBuilderFactory} 要 builder 一整个子树，语料零引用）。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public abstract class ConfigurationFactory {

    public static final String CONFIGURATION_FACTORY_PROPERTY = "log4j.configurationFactory";

    public static final String CONFIGURATION_FILE_PROPERTY = "log4j.configurationFile";

    /**
     * 按配置源造配置（上游 <b>abstract</b> 成员，逐字同签名）。
     *
     * <p>这里同样是抽象的：**没有默认实现**，所以谁想给配置就必须自己实现——不会有人拿到一个返回
     * {@code null} 的假配置，再把它当成「配置加载失败」。这一条与类注释里「不声明返回 null 的版本」
     * 并不矛盾：不声明是「连方法都没有」，抽象是「方法是上游的形状、实现由子类负责」。
     */
    public abstract Configuration getConfiguration(org.apache.logging.log4j.core.LoggerContext context,
            ConfigurationSource source);

    public static final String LOG4J1_CONFIGURATION_FILE_PROPERTY = "log4j.configuration";

    public static final String LOG4J1_EXPERIMENTAL = "log4j1.compatibility";

    public static final String AUTHORIZATION_PROVIDER = "authorizationProvider";

    public static final String CATEGORY = "ConfigurationFactory";

    protected static final String TEST_PREFIX = "log4j2-test";

    protected static final String DEFAULT_PREFIX = "log4j2";

    protected static final String LOG4J1_VERSION = "1";

    protected static final String LOG4J2_VERSION = "2";

    private static volatile org.apache.logging.log4j.core.util.AuthorizationProvider authorizationProvider;

    /** 上游：这个工厂支持哪些配置类型（子类给）。 */
    protected abstract String[] getSupportedTypes();

    /** 上游：测试用前缀（{@code log4j2-test}）。 */
    protected String getTestPrefix() {
        return TEST_PREFIX;
    }

    /** 上游：正式前缀（{@code log4j2}）。 */
    protected String getDefaultPrefix() {
        return DEFAULT_PREFIX;
    }

    /** 上游：本工厂面向的 log4j 版本（{@code 2}）。 */
    protected String getVersion() {
        return LOG4J2_VERSION;
    }

    /** 上游：当前装配的授权提供方；未配置时为 {@code null}。 */
    public static org.apache.logging.log4j.core.util.AuthorizationProvider getAuthorizationProvider() {
        return authorizationProvider;
    }

    /** 上游：按 {@code authorizationProvider} 属性反射造一个授权提供方（未配置时 {@code null}）。 */
    public static org.apache.logging.log4j.core.util.AuthorizationProvider authorizationProvider(
            org.apache.logging.log4j.util.PropertiesUtil properties) {
        String providerClass = properties.getStringProperty(AUTHORIZATION_PROVIDER);
        return providerClass == null || providerClass.isBlank()
                ? null
                : instantiateAuthorizationProvider(providerClass);
    }

    private static org.apache.logging.log4j.core.util.AuthorizationProvider instantiateAuthorizationProvider(
            String providerClass) {
        try {
            return (org.apache.logging.log4j.core.util.AuthorizationProvider) Class.forName(providerClass)
                    .getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("无法实例化授权提供方 " + providerClass, error);
        }
    }

    /**
     * 上游 {@code getInstance()}：懒建默认工厂。本仓没有任何一个 {@code ConfigurationFactory} 子类，
     * 所以这里带码抛 {@code SHIM_MEMBER_UNIMPLEMENTED}，不给一个假实例。
     */
    public static ConfigurationFactory getInstance() {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                        + " ConfigurationFactory#getInstance：本仓没有可用的配置工厂子类");
    }

    /** 上游 {@code getInputFromString(String, ClassLoader)}：把配置串折成 {@link ConfigurationSource}。 */
    protected ConfigurationSource getInputFromString(String config, ClassLoader loader) {
        try {
            java.net.URI uri = java.net.URI.create(config);
            java.net.URL url = uri.getScheme() == null ? new java.net.URL(config) : uri.toURL();
            java.io.File file = "file".equals(url.getProtocol()) ? new java.io.File(url.getPath()) : null;
            return new ConfigurationSource(url.openStream(), file);
        } catch (java.io.IOException | IllegalArgumentException error) {
            throw new IllegalStateException("无法从字符串读取配置源: " + config, error);
        }
    }
}
