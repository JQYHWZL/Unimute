package net.fabricmc.fabric.impl.recipe.ingredient;

public abstract class CustomIngredientImpl {
    protected CustomIngredientImpl() {
        super();
    }
    public net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient getCustomIngredient() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#getCustomIngredient()Lnet/fabricmc/fabric/api/recipe/v1/ingredient/CustomIngredient;");
    }

    public net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer getSerializer(net.minecraft.class_2960 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#getSerializer(Lnet/minecraft/class_2960;)Lnet/fabricmc/fabric/api/recipe/v1/ingredient/CustomIngredientSerializer;");
    }

    public void method_8088(net.minecraft.class_2540 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#method_8088(Lnet/minecraft/class_2540;)V");
    }

    public net.minecraft.class_1799[] method_8105() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#method_8105()[Lnet/minecraft/class_1799;");
    }

    public void registerSerializer(net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#registerSerializer(Lnet/fabricmc/fabric/api/recipe/v1/ingredient/CustomIngredientSerializer;)V");
    }
}
