package net.fabricmc.fabric.impl.recipe.ingredient;

public abstract class CustomIngredientImpl {
    protected CustomIngredientImpl() {
        super();
    }
    public net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient getCustomIngredient() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#getCustomIngredient()Lnet/fabricmc/fabric/api/recipe/v1/ingredient/CustomIngredient;");
    }

    public static net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer getSerializer(net.minecraft.class_2960 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#getSerializer(Lnet/minecraft/class_2960;)Lnet/fabricmc/fabric/api/recipe/v1/ingredient/CustomIngredientSerializer;");
    }

    public void method_8088(net.minecraft.class_2540 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#method_8088(Lnet/minecraft/class_2540;)V");
    }

    public net.minecraft.class_1799[] method_8105() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#method_8105()[Lnet/minecraft/class_1799;");
    }

    public static void registerSerializer(net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#registerSerializer(Lnet/fabricmc/fabric/api/recipe/v1/ingredient/CustomIngredientSerializer;)V");
    }
    public static final int PACKET_MARKER = -1;
    public static final java.lang.String TYPE_KEY = "fabric:type";
    public CustomIngredientImpl(net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#<init>(Lnet/fabricmc/fabric/api/recipe/v1/ingredient/CustomIngredient;)V");
    }
    public com.google.gson.JsonElement method_8089() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#method_8089()Lcom/google/gson/JsonElement;");
    }
    public boolean method_8093(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#method_8093(Lnet/minecraft/class_1799;)Z");
    }
    public boolean method_8103() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#method_8103()Z");
    }
    public boolean requiresTesting() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#requiresTesting()Z");
    }
        public static final com.mojang.serialization.Codec CODEC = dev.unimute.host.ShimSurface.unsupported("net/fabricmc/fabric/impl/recipe/ingredient/CustomIngredientImpl#CODEC");
}
