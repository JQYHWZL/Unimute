package net.minecraftforge.coremod.transformer;


/**
 * upstream: net.minecraftforge:coremods:5.2.4（见 tools/shim-surface/upstream-src.manifest）——由上游字节反编译源移植。
 */
import cpw.mods.modlauncher.api.ITransformer;
import java.util.Set;
import java.util.function.Function;
import net.minecraftforge.coremod.CoreMod;
import net.minecraftforge.coremod.transformer.CoreModBaseTransformer;
import org.objectweb.asm.tree.MethodNode;

public class CoreModMethodTransformer
extends CoreModBaseTransformer<MethodNode>
implements ITransformer<MethodNode> {
    public CoreModMethodTransformer(CoreMod coreMod, String coreName, Set<ITransformer.Target> targets, Function<MethodNode, MethodNode> function) {
        super(coreMod, coreName, targets, function);
    }

    @Override
    MethodNode runCoremod(MethodNode input) {
        LOGGER.debug(COREMOD, "Transforming {} with desc {}", (Object)input.name, (Object)input.desc);
        return (MethodNode)this.function.apply(input);
    }
}

