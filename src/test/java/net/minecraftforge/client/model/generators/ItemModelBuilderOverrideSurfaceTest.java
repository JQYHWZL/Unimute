package net.minecraftforge.client.model.generators;

import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.class_2960;
import org.junit.jupiter.api.Test;

/**
 * {@code ItemModelBuilder$OverrideBuilder} 的链条判据。
 *
 * <p>上游三条成员全是「存值 + 返回自己/父构建器」，判据落在<b>返回的是不是同一个实例</b>上：
 * 返回错了实例，模组那条 {@code override().predicate(...).model(...).end().texture(...)} 链会在
 * 第二个点号处炸 {@code NullPointerException}，而调用点看不出是我们换过对象。
 */
class ItemModelBuilderOverrideSurfaceTest {

    private static ItemModelBuilder newParent() {
        return new ItemModelBuilder(new ModelFile.UncheckedModelFile(new class_2960("unimute", "probe_item")));
    }

    @Test
    void predicateReturnsTheSameOverrideBuilder() {
        ItemModelBuilder.OverrideBuilder builder = newParent().override();
        assertSame(builder, builder.predicate(new class_2960("minecraft", "damage"), 0.5F),
                "上游 predicate(ResourceLocation,float) 返回自己（链式）");
    }

    @Test
    void modelReturnsTheSameOverrideBuilder() {
        ItemModelBuilder.OverrideBuilder builder = newParent().override();
        assertSame(builder, builder.model(new ModelFile.UncheckedModelFile(new class_2960("unimute", "broken"))),
                "上游 model(ModelFile) 返回自己（链式）");
    }

    @Test
    void endReturnsTheParentBuilder() {
        ItemModelBuilder parent = newParent();
        assertSame(parent, parent.override().end(), "上游 end() 回到发起 override() 的那个构建器");
    }
}
