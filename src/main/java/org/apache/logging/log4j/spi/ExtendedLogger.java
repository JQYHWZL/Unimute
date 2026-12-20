package org.apache.logging.log4j.spi;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.message.Message;
import org.apache.logging.log4j.util.MessageSupplier;
import org.apache.logging.log4j.util.Supplier;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.spi.ExtendedLogger}
 * （{@code interface}，{@code extends Logger}）。
 *
 * <h2>它与 {@link Logger} 的分工</h2>
 *
 * <p>上游把「多一个 {@code fqcn}（调用方类名，给调用点定位用）参数」的那一族放在这里：宿主自己的日志封装层
 * （log4j-core 的 {@code AbstractLogger} 子类）实现它，好让 {@code fqcn} 一路传到记录上。模组一般只碰
 * {@link Logger}，但<b>描述符里可能出现这个类型</b>（某个工具库的形参就写过 {@code ExtendedLogger}），
 * 所以它必须在运行期面上。
 *
 * <h2>实现口径</h2>
 *
 * <p>全部成员都有默认实现，且都落在 {@link Logger} 的<b>唯一写出点</b>
 * {@link Logger#logMessage(Level, Marker, String, StackTraceElement, Message, Throwable)} 上：
 * {@code isEnabled(...)} 一族只按级别与 Marker 回答（形参里的 message/throwable 不参与判定，与上游相同——
 * 那几个重载只是让调用方少写一次拼串），{@code logIfEnabled(...)} 一族先判门槛再写（延迟求值的
 * {@code Supplier}/{@code MessageSupplier} 两族必须如此，否则求值开销已经付掉了）。
 *
 * <p><b>{@code fqcn} 不改变输出</b>：我们的后端没有上游那种「调用点定位」字段，伪造一个只会让排查的人
 * 以为它在起作用。这一条与 {@link Logger} 类注释里 Marker 那条同属「声明齐、语义不假装」。
 */
public interface ExtendedLogger extends Logger {

    /** upstream {@code ExtendedLogger#isEnabled}：4 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, CharSequence message, Throwable throwable) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：4 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, Object message, Throwable throwable) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：3 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：4 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message, Object p0) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：5 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：6 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：7 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：8 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：9 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：10 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：11 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：12 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：13 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：4 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message, Throwable throwable) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：4 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, String message, Object... params) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#isEnabled}：4 个形参，同描述符。 */
    default boolean isEnabled(Level level, Marker marker, Message message, Throwable throwable) {
        return isEnabled(level, marker);
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：5 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, CharSequence message, Throwable throwable) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(String.valueOf(message)), throwable);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：5 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, Object message, Throwable throwable) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message), throwable);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：4 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：5 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Object p0) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message, new Object[] {p0}), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：6 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Object p0, Object p1) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message, new Object[] {p0, p1}), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：7 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Object p0, Object p1, Object p2) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2}), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：8 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3}), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：9 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4}), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：10 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5}), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：11 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6}), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：12 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7}), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：13 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8}), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：14 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8, p9}), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：5 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Throwable throwable) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message), throwable);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：5 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Object... params) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message, params), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：5 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, String message, Supplier<?>... params) {
        if (isEnabled(level, marker)) {
            Object[] resolved = new Object[params.length];
            for (int index = 0; index < params.length; index++) {
                resolved[index] = params[index].get();
            }
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(message, resolved), null);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：5 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, Message message, Throwable throwable) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, message, throwable);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：5 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, MessageSupplier messageSupplier, Throwable throwable) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, messageSupplier.get(), throwable);
        }
    }

    /** upstream {@code ExtendedLogger#logIfEnabled}：5 个形参，同描述符。 */
    default void logIfEnabled(String fqcn, Level level, Marker marker, Supplier<?> messageSupplier, Throwable throwable) {
        if (isEnabled(level, marker)) {
            logMessage(level, marker, fqcn, null, getMessageFactory().newMessage(messageSupplier.get()), throwable);
        }
    }

    /** upstream {@code ExtendedLogger#logMessage}：5 个形参，同描述符。 */
    default void logMessage(String fqcn, Level level, Marker marker, Message message, Throwable throwable) {
        logMessage(level, marker, fqcn, null, message, throwable);
    }
}
