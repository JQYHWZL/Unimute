package org.apache.logging.log4j.core.config.plugins.validation.validators;

import java.util.Collection;
import java.util.Map;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.config.plugins.validation.ConstraintValidator;
import org.apache.logging.log4j.core.config.plugins.validation.constraints.Required;
import org.apache.logging.log4j.status.StatusLogger;

/**
 * {@code @Required} 的校验器（对标 log4j-core 2.19.0 的
 * {@code org.apache.logging.log4j.core.config.plugins.validation.validators.RequiredValidator}）。
 *
 * <p>语义与上游一致：值非空（非 null，且非空集合 / 空表 / 空串）即通过，否则打错误日志并返回 {@code false}。
 * 上游用的 {@code Assert.isNonEmpty} 在本仓壳上未落地，这里按同一判据写成私有 {@code isNonEmpty}。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class RequiredValidator implements ConstraintValidator {

    private static final Logger LOGGER = StatusLogger.getLogger();

    private Required annotation;

    @Override
    public void initialize(final java.lang.annotation.Annotation anAnnotation) {
        this.annotation = (Required) anAnnotation;
    }

    @Override
    public boolean isValid(final String name, final Object value) {
        return isNonEmpty(value) || err(name);
    }

    private static boolean isNonEmpty(final Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Collection) {
            return !((Collection<?>) value).isEmpty();
        }
        if (value instanceof Map) {
            return !((Map<?, ?>) value).isEmpty();
        }
        if (value instanceof CharSequence) {
            return ((CharSequence) value).length() > 0;
        }
        return true;
    }

    private boolean err(final String name) {
        LOGGER.error(annotation.message(), name);
        return false;
    }
}
