package net.minecraftforge.coremod;

import cpw.mods.modlauncher.api.ITransformer;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.script.Bindings;
import javax.script.Invocable;
import javax.script.ScriptEngine;
import javax.script.ScriptException;
import net.minecraftforge.coremod.api.ASMAPI;
import net.minecraftforge.coremod.transformer.CoreModClassTransformer;
import net.minecraftforge.coremod.transformer.CoreModFieldTransformer;
import net.minecraftforge.coremod.transformer.CoreModMethodTransformer;
import net.minecraftforge.forgespi.coremod.ICoreModFile;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.MarkerManager;

public class CoreMod {
    public static final Marker COREMODLOG = MarkerManager.getMarker((String)"COREMODLOG").addParents(new Marker[]{MarkerManager.getMarker((String)"COREMOD")});
    private final ICoreModFile file;
    private final ScriptEngine scriptEngine;
    private Map<String, ? extends Bindings> javaScript;
    private boolean loaded = false;
    private Exception error;
    private Logger logger;

    CoreMod(ICoreModFile file, ScriptEngine scriptEngine) {
        this.file = file;
        this.scriptEngine = scriptEngine;
    }

    public Path getPath() {
        return this.file.getPath();
    }

    void initialize() {
        this.logger = LogManager.getLogger((String)("net.minecraftforge.coremod.CoreMod." + this.file.getOwnerId()));
        try {
            this.scriptEngine.eval(this.file.readCoreMod());
            CoreModTracker.setCoreMod(this);
            this.javaScript = (Map)((Invocable)((Object)this.scriptEngine)).invokeFunction("initializeCoreMod", new Object[0]);
            CoreModTracker.clearCoreMod();
            this.loaded = true;
        }
        catch (NoSuchMethodException | ScriptException | RuntimeException e) {
            this.loaded = false;
            this.error = e;
        }
    }

    List<ITransformer<?>> buildTransformers() {
        if (!this.loaded) {
            return Collections.emptyList();
        }
        return this.javaScript.entrySet().stream().map(this::buildCore).collect(Collectors.toList());
    }

    private ITransformer<?> buildCore(Map.Entry<String, ? extends Bindings> entry) {
        String coreName = entry.getKey();
        Bindings data = entry.getValue();
        Map targetData = (Map)data.get("target");
        ITransformer.TargetType targetType = ITransformer.TargetType.valueOf((String)((String)targetData.get("type")));
        Bindings function = (Bindings)data.get("transformer");
        switch (targetType) {
            case CLASS: {
                Set<ITransformer.Target> targets = new java.util.HashSet<>();
                if (targetData.containsKey("names")) {
                    java.util.function.Function<Object, Object> names =
                            NashornFactory.getFunction((Bindings) targetData.get("names"));
                    Object applied = names.apply(targetData);
                    if (applied instanceof Map<?, ?> map) {
                        for (Object value : map.values()) {
                            targets.add(ITransformer.Target.targetClass((String) value));
                        }
                    }
                } else {
                    targets.add(ITransformer.Target.targetClass((String) targetData.get("name")));
                }
                return new CoreModClassTransformer(this, coreName, targets,
                        NashornFactory.getFunction(function));
            }
            case METHOD: {
                Set<ITransformer.Target> targets = Collections.singleton(ITransformer.Target.targetMethod(
                        (String) targetData.get("class"),
                        (String) ASMAPI.mapMethod((String) targetData.get("methodName")),
                        (String) targetData.get("methodDesc")));
                return new CoreModMethodTransformer(this, coreName, targets,
                        NashornFactory.getFunction(function));
            }
            case FIELD: {
                Set<ITransformer.Target> targets = Collections.singleton(ITransformer.Target.targetField(
                        (String) targetData.get("class"),
                        (String) ASMAPI.mapField((String) targetData.get("fieldName"))));
                return new CoreModFieldTransformer(this, coreName, targets,
                        NashornFactory.getFunction(function));
            }
        }
        throw new RuntimeException("Unimplemented target type " + targetData);
    }

    public boolean hasError() {
        return !this.loaded;
    }

    public Exception getError() {
        return this.error;
    }

    public ICoreModFile getFile() {
        return this.file;
    }

    public boolean loadAdditionalFile(String fileName) throws ScriptException, IOException {
        if (this.loaded) {
            return false;
        }
        Reader additional = this.file.getAdditionalFile(fileName);
        this.scriptEngine.eval(additional);
        return true;
    }

        public Object loadAdditionalData(String fileName) throws ScriptException, IOException {
        int numChars;
        if (this.loaded) {
            return null;
        }
        Reader additional = this.file.getAdditionalFile(fileName);
        char[] buf = new char[4096];
        StringBuilder builder = new StringBuilder();
        while ((numChars = additional.read(buf)) >= 0) {
            builder.append(buf, 0, numChars);
        }
        String str = builder.toString();
        return this.scriptEngine.eval("tmp_json_loading_variable = " + str + ";");
    }

    public void logMessage(String level, String message, Object[] args) {
        this.logger.log(Level.getLevel((String)level), COREMODLOG, message, args);
    }
}

