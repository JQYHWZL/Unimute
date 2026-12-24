package org.apache.logging.log4j.core.config.plugins.validation.validators;

import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.config.plugins.validation.ConstraintValidator;
import org.apache.logging.log4j.core.config.plugins.validation.constraints.NotBlank;
import org.apache.logging.log4j.status.StatusLogger;
import org.apache.logging.log4j.util.Strings;

/**
 * {@code @NotBlank} 的校验器（对标 log4j-core 2.19.0 的
 * {@code org.apache.logging.log4j.core.config.plugins.validation.validators.NotBlankValidator}）。
 *
 * <p>语义与上游一致：名字非空白即通过，否则打一条带注解消息的错误日志并返回 {@code false}。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class NotBlankValidator implements ConstraintValidator {

    private static final Logger LOGGER = StatusLogger.getLogger();

    private NotBlank annotation;

    @Override
    public void initialize(final java.lang.annotation.Annotation anAnnotation) {
        this.annotation = (NotBlank) anAnnotation;
    }

    @Override
    public boolean isValid(final String name, final Object value) {
        return Strings.isNotBlank(name) || err(name);
    }

    private boolean err(final String name) {
        LOGGER.error(annotation.message(), name);
        return false;
    }
}
