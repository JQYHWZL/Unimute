package net.minecraftforge.coremod;


/**
 * upstream: net.minecraftforge:coremods:5.2.4（见 tools/shim-surface/upstream-src.manifest）——由上游字节反编译源移植。
 */
import java.util.Objects;
import java.util.function.Function;
import javax.script.Bindings;
import javax.script.ScriptEngine;
import net.minecraftforge.coremod.CoreModEngine;
import org.openjdk.nashorn.api.scripting.NashornScriptEngineFactory;
import org.openjdk.nashorn.api.scripting.ScriptObjectMirror;

class NashornFactory {
    private static final String[] NASHORN_ARGS = new String[]{"--language=es6"};

    NashornFactory() {
    }

    static ScriptEngine createEngine() {
        return new NashornScriptEngineFactory().getScriptEngine(NASHORN_ARGS, NashornFactory.getAppClassLoader(), CoreModEngine::checkClass);
    }

    private static ClassLoader getAppClassLoader() {
        return Objects.requireNonNullElseGet(Thread.currentThread().getContextClassLoader(), NashornScriptEngineFactory.class::getClassLoader);
    }

    @SuppressWarnings("unchecked")
    static <A, R> Function<A, R> getFunction(Bindings obj) {
        return a -> (R) ((ScriptObjectMirror)obj).call((Object)obj, new Object[]{a});
    }
}

