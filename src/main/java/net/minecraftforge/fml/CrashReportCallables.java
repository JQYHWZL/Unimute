/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.fml;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * 崩溃报告附加栏目的登记表（对标 {@code net.minecraftforge:fmlcore:1.20.1-47.4.28} 里同名类，
 * 按反编译源对齐）。
 *
 * <p>三条登记都真的进表，顺序即登记顺序。两参数与三参数的登记各有一个匿名
 * {@link ISystemReportExtender}（与上游字节码里的 {@code CrashReportCallables$1}/{@code $2} 同形）：
 * 三参数那一枚的 {@code isActive} 抛异常时记警告并返回 {@code false}（上游同样如此）。
 */
public class CrashReportCallables {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<ISystemReportExtender> crashCallables = Collections.synchronizedList(new ArrayList<>());

    public CrashReportCallables() {
    }

    public static void registerCrashCallable(ISystemReportExtender callable) {
        crashCallables.add(callable);
    }

    public static void registerCrashCallable(final String headerName, final Supplier<String> reportGenerator) {
        CrashReportCallables.registerCrashCallable(new ISystemReportExtender() {
            @Override
            public String getLabel() {
                return headerName;
            }

            @Override
            public String get() {
                return reportGenerator.get();
            }
        });
    }

    public static void registerCrashCallable(final String headerName, final Supplier<String> reportGenerator,
            final BooleanSupplier active) {
        CrashReportCallables.registerCrashCallable(new ISystemReportExtender() {
            @Override
            public String getLabel() {
                return headerName;
            }

            @Override
            public String get() {
                return reportGenerator.get();
            }

            @Override
            public boolean isActive() {
                try {
                    return active.getAsBoolean();
                } catch (Throwable t) {
                    LOGGER.warn("CrashCallable '{}' threw an exception while checking the active flag, disabling",
                            headerName, t);
                    return false;
                }
            }
        });
    }

    public static List<ISystemReportExtender> allCrashCallables() {
        return List.copyOf(crashCallables);
    }
}
