package net.minecraftforge.coremod.transformer;


/**
 * upstream: net.minecraftforge:coremods:5.2.4（见 tools/shim-surface/upstream-src.manifest）——由上游字节反编译源移植。
 */
import cpw.mods.modlauncher.api.ITransformer;
import java.util.Set;
import java.util.function.Function;
import net.minecraftforge.coremod.CoreMod;
import net.minecraftforge.coremod.transformer.CoreModBaseTransformer;
import org.objectweb.asm.tree.FieldNode;

public class CoreModFieldTransformer
extends CoreModBaseTransformer<FieldNode>
implements ITransformer<FieldNode> {
    public CoreModFieldTransformer(CoreMod coreMod, String coreName, Set<ITransformer.Target> targets, Function<FieldNode, FieldNode> function) {
        super(coreMod, coreName, targets, function);
    }

    @Override
    FieldNode runCoremod(FieldNode input) {
        LOGGER.debug(COREMOD, "Transforming {} with desc {}", (Object)input.name, (Object)input.desc);
        return (FieldNode)this.function.apply(input);
    }
}

