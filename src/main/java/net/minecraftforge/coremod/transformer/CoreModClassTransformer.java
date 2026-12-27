package net.minecraftforge.coremod.transformer;

import net.minecraftforge.coremod.CoreMod;
import cpw.mods.modlauncher.api.ITransformer;
import java.util.Set;
import java.util.function.Function;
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

