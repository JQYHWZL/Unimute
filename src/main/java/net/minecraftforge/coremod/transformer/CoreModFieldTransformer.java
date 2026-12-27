package net.minecraftforge.coremod.transformer;

import net.minecraftforge.coremod.CoreMod;
import cpw.mods.modlauncher.api.ITransformer;
import java.util.Set;
import java.util.function.Function;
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

