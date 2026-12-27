package net.minecraftforge.coremod;

import java.util.Objects;
import java.util.function.Function;
import javax.script.Bindings;
import javax.script.ScriptEngine;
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
        return a -> (R) ((ScriptObjectMirror) obj).call(obj, a);
    }
}

