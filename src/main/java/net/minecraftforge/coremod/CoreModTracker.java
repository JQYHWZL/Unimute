package net.minecraftforge.coremod;


/**
 * upstream: net.minecraftforge:coremods:5.2.4（见 tools/shim-surface/upstream-src.manifest）——由上游字节反编译源移植。
 */
import java.io.IOException;
import javax.script.ScriptException;
import net.minecraftforge.coremod.CoreMod;
import org.jetbrains.annotations.Nullable;

public class CoreModTracker {
    private static final ThreadLocal<CoreModTracker> LOCAL = ThreadLocal.withInitial(CoreModTracker::new);
    private CoreMod tracked;

    public static void setCoreMod(CoreMod coreMod) {
        CoreModTracker.LOCAL.get().tracked = coreMod;
    }

    public static void clearCoreMod() {
        CoreModTracker.LOCAL.get().tracked = null;
    }

    public static boolean loadFileByName(String file) throws ScriptException, IOException {
        CoreMod tracked = CoreModTracker.LOCAL.get().tracked;
        if (tracked != null) {
            return tracked.loadAdditionalFile(file);
        }
        return false;
    }

    @Nullable
    public static Object loadDataByName(String file) throws ScriptException, IOException {
        CoreMod tracked = CoreModTracker.LOCAL.get().tracked;
        if (tracked != null) {
            return tracked.loadAdditionalData(file);
        }
        return null;
    }

    public static void log(String level, String message, Object[] args) {
        CoreMod tracked = CoreModTracker.LOCAL.get().tracked;
        if (tracked != null) {
            tracked.logMessage(level, message, args);
        }
    }
}

