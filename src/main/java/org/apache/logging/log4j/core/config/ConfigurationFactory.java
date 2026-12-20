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
}
