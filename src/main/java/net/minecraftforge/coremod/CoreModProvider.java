package net.minecraftforge.coremod;

import cpw.mods.modlauncher.api.ITransformer;
import java.util.List;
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

