package org.apache.logging.log4j.core.config.plugins.validation.validators;

import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.config.plugins.validation.ConstraintValidator;
import org.apache.logging.log4j.core.config.plugins.validation.constraints.ValidPort;
import org.apache.logging.log4j.status.StatusLogger;

/**
 * {@code @ValidPort} 的校验器（对标 log4j-core 2.19.0 的
 * {@code org.apache.logging.log4j.core.config.plugins.validation.validators.ValidPortValidator}）。
 *
 * <p>语义与上游一致：字符串先尝试转整数（解析失败记错），非整数类型记错；值须在 {@code 0..65535} 内。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class ValidPortValidator implements ConstraintValidator {

    private static final Logger LOGGER = StatusLogger.getLogger();

    private ValidPort annotation;

    @Override
    public void initialize(final java.lang.annotation.Annotation anAnnotation) {
        this.annotation = (ValidPort) anAnnotation;
    }

    @Override
    public boolean isValid(final String name, final Object value) {
        if (value instanceof CharSequence) {
            int parsed;
            try {
                parsed = Integer.parseInt(value.toString().trim());
            } catch (NumberFormatException error) {
                LOGGER.error(annotation.message());
                return false;
            }
            return isValid(name, Integer.valueOf(parsed));
        }
        if (!(value instanceof Integer)) {
            LOGGER.error(annotation.message());
            return false;
        }
        final int port = (Integer) value;
        if (port < 0 || port > 65535) {
            LOGGER.error(annotation.message());
            return false;
        }
        return true;
    }
}
