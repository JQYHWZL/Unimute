package org.apache.logging.log4j.core.config.plugins.validation.validators;

import java.net.InetAddress;
import java.net.UnknownHostException;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.config.plugins.validation.ConstraintValidator;
import org.apache.logging.log4j.core.config.plugins.validation.constraints.ValidHost;
import org.apache.logging.log4j.status.StatusLogger;

/**
 * {@code @ValidHost} 的校验器（对标 log4j-core 2.19.0 的
 * {@code org.apache.logging.log4j.core.config.plugins.validation.validators.ValidHostValidator}）。
 *
 * <p>语义与上游一致：{@code null} 判错；{@code InetAddress} 直接通过；其余按 {@code InetAddress.getByName} 解析，
 * 解析失败记错误日志并返回 {@code false}。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class ValidHostValidator implements ConstraintValidator {

    private static final Logger LOGGER = StatusLogger.getLogger();

    private ValidHost annotation;

    @Override
    public void initialize(final java.lang.annotation.Annotation anAnnotation) {
        this.annotation = (ValidHost) anAnnotation;
    }

    @Override
    public boolean isValid(final String name, final Object value) {
        if (value == null) {
            LOGGER.error(annotation.message());
            return false;
        }
        if (value instanceof InetAddress) {
            return true;
        }
        try {
            InetAddress.getByName(value.toString());
            return true;
        } catch (final UnknownHostException e) {
            LOGGER.error(annotation.message(), e);
            return false;
        }
    }
}
