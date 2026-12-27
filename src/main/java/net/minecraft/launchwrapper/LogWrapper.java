package net.minecraft.launchwrapper;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * launchwrapper 的日志门面。
 *
 * <p>上游：{@code net.minecraft:launchwrapper:1.12}（jar sha256=57f402b626d16cc2705bf2a37add7adbb074f0ca3b3102fa6e23aa303dae682f）。
 * 语义按上游字节对照：{@code log} 是静态单例，{@code myLog} 默认 {@code LogManager.getLogger("LaunchWrapper")}，
 * 所有方法把格式串按 {@code String.format} 展开后交给 log4j 的 {@link Logger#log(Level, String)}。
 * 上游 1.12 把 log4j 1.2 的 API 换成了 log4j 2 的 {@link Level} / {@link Logger}，本实现同名同形。
 */
public class LogWrapper {

    public static LogWrapper log = new LogWrapper();

    private Logger myLog;

    private static boolean configured;

    public LogWrapper() {
    }

    private static void configureLogging() {
        log.myLog = LogManager.getLogger("LaunchWrapper");
        configured = true;
    }

    public static void retarget(Logger logger) {
        log.myLog = logger;
    }

    public static void log(String logChannel, Level level, String format, Object... data) {
        makeLog(logChannel);
        LogManager.getLogger(logChannel).log(level, String.format(format, data));
    }

    public static void log(Level level, String format, Object... data) {
        if (!configured) {
            configureLogging();
        }
        log.myLog.log(level, String.format(format, data));
    }

    public static void log(String logChannel, Level level, Throwable ex, String format, Object... data) {
        makeLog(logChannel);
        LogManager.getLogger(logChannel).log(level, String.format(format, data), ex);
    }

    public static void log(Level level, Throwable ex, String format, Object... data) {
        if (!configured) {
            configureLogging();
        }
        log.myLog.log(level, String.format(format, data), ex);
    }

    public static void severe(String format, Object... data) {
        log(Level.ERROR, format, data);
    }

    public static void warning(String format, Object... data) {
        log(Level.WARN, format, data);
    }

    public static void info(String format, Object... data) {
        log(Level.INFO, format, data);
    }

    public static void fine(String format, Object... data) {
        log(Level.DEBUG, format, data);
    }

    public static void finer(String format, Object... data) {
        log(Level.TRACE, format, data);
    }

    public static void finest(String format, Object... data) {
        log(Level.TRACE, format, data);
    }

    public static void makeLog(String logChannel) {
        LogManager.getLogger(logChannel);
    }
}
