package net.minecraftforge.coremod.transformer;

import net.minecraftforge.coremod.CoreMod;
import cpw.mods.modlauncher.api.ITransformer;
import java.util.Set;
import java.util.function.Function;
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

