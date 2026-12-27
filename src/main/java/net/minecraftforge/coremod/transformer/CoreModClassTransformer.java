package net.minecraftforge.coremod.transformer;


/**
 * upstream: net.minecraftforge:coremods:5.2.4（见 tools/shim-surface/upstream-src.manifest）——由上游字节反编译源移植。
 */
import cpw.mods.modlauncher.api.ITransformer;
import java.util.Set;
import java.util.function.Function;
import net.minecraftforge.coremod.CoreMod;
import net.minecraftforge.coremod.transformer.CoreModBaseTransformer;
import org.objectweb.asm.tree.ClassNode;

public class CoreModClassTransformer
extends CoreModBaseTransformer<ClassNode>
implements ITransformer<ClassNode> {
    public CoreModClassTransformer(CoreMod coreMod, String coreName, Set<ITransformer.Target> targets, Function<ClassNode, ClassNode> function) {
        super(coreMod, coreName, targets, function);
    }

    @Override
    ClassNode runCoremod(ClassNode input) {
        LOGGER.debug(COREMOD, "Transforming {}", (Object)input.name);
        return (ClassNode)this.function.apply(input);
    }
}

