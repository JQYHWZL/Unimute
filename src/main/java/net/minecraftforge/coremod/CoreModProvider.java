package net.minecraftforge.coremod;


/**
 * upstream: net.minecraftforge:coremods:5.2.4（见 tools/shim-surface/upstream-src.manifest）——由上游字节反编译源移植。
 */
import cpw.mods.modlauncher.api.ITransformer;
import java.util.List;
import net.minecraftforge.coremod.CoreModEngine;
import net.minecraftforge.forgespi.coremod.ICoreModFile;
import net.minecraftforge.forgespi.coremod.ICoreModProvider;

public class CoreModProvider
implements ICoreModProvider {
    private final CoreModEngine engine = new CoreModEngine();

    public void addCoreMod(ICoreModFile file) {
        this.engine.loadCoreMod(file);
    }

    public List<ITransformer<?>> getCoreModTransformers() {
        return this.engine.initializeCoreMods();
    }
}

