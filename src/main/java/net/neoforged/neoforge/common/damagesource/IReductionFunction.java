// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/common/damagesource/IReductionFunction.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.common.damagesource;

@FunctionalInterface
public interface IReductionFunction {
    
    float modify(DamageContainer container, float reductionIn);
}
