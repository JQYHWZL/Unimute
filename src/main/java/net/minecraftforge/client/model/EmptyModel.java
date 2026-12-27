package net.minecraftforge.client.model;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.class_2350;
import net.minecraft.class_777;
import net.minecraft.class_806;
import net.minecraft.class_809;
import net.minecraft.class_1047;
import net.minecraft.class_1059;
import net.minecraft.class_1058;
import net.minecraft.class_1087;
import net.minecraft.class_4730;
import net.minecraft.class_7775;
import net.minecraft.class_3665;
import net.minecraft.class_1093;
import net.minecraft.class_2960;
import net.minecraftforge.client.RenderTypeGroup;
import net.minecraftforge.client.model.IModelBuilder;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.IGeometryLoader;
import net.minecraftforge.client.model.geometry.SimpleUnbakedGeometry;
import net.minecraftforge.client.textures.UnitTextureAtlasSprite;

public class EmptyModel
extends SimpleUnbakedGeometry<EmptyModel> {
    public static final class_1087 BAKED = new Baked();
    public static final EmptyModel INSTANCE = new EmptyModel();
    public static final IGeometryLoader<EmptyModel> LOADER = (json, ctx) -> INSTANCE;

    private EmptyModel() {
    }

    @Override
    protected void addQuads(IGeometryBakingContext owner, IModelBuilder modelBuilder, class_7775 baker, Function spriteGetter, class_3665 modelTransform, class_2960 modelLocation) {
    }

    @Override
    public class_1087 bake(IGeometryBakingContext context, class_7775 baker, Function spriteGetter, class_3665 modelState, class_806 overrides, class_2960 modelLocation) {
        return BAKED;
    }

    private static class Baked
    extends class_1093 {
        private static final class_4730 MISSING_TEXTURE = new class_4730(class_1059.field_5275, class_1047.method_4539());

        public Baked() {
            super(List.<class_777>of(), Map.<class_2350, List<class_777>>of(), false, false, false, (class_1058)UnitTextureAtlasSprite.INSTANCE, class_809.field_4301, class_806.field_4292);
        }

        public class_1058 method_4711() {
            return MISSING_TEXTURE.method_24148();
        }
    }
}
