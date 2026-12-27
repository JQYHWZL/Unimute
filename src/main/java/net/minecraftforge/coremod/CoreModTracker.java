package net.minecraftforge.coremod;

import java.io.IOException;
import javax.script.ScriptException;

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

