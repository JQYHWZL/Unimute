package net.minecraftforge.client.model.generators;

import java.util.concurrent.CompletableFuture;
import java.util.Objects;
import net.minecraft.class_2248;
import net.minecraft.class_2405;
import net.minecraft.class_7403;
import net.minecraft.class_2960;
import net.minecraft.class_7784;
import net.minecraftforge.common.data.ExistingFileHelper;

/**
 * 方块状态提供器（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.client.model.generators.BlockStateProvider}）。
 *
 * <p>上游 javap 原文：{@code public abstract class BlockStateProvider implements
 * net.minecraft.data.DataProvider}，构造器 {@code (PackOutput, String modid, ExistingFileHelper)}，
 * 抽象成员只有 {@code protected abstract void registerStatesAndModels()}。
 *
 * <p><b>实现范围</b>：类身份、构造器、那条抽象钩子，以及 {@code run} 的明确拒绝。
 * 上游这一层的构建器方法（{@code simpleBlock}/{@code horizontalBlock}/{@code getVariantBuilder}
 * 那一簇）没有声明——我们没有数据生成的输出端，声明了也只是把声明收进内存再丢掉，
 * 那比缺席更糟：模组会以为自己登记成功了。用到它们的模组得到 {@code NoSuchMethodError}（明确）。
 */
public abstract class BlockStateProvider implements class_2405 {

    /** 「这一族我们没实现」的码：与 {@link ModelProvider#DATAGEN_UNSUPPORTED} 同一个事实。 */
    public static final String DATAGEN_UNSUPPORTED = ModelProvider.DATAGEN_UNSUPPORTED;

    private final class_7784 output;

    private final String modid;

    public final ExistingFileHelper existingFileHelper;

    /**
     * 内建的方块模型提供器（上游字段 {@code blockModels}，由 {@link #models()} 交出）。
     *
     * <p>上游在构造器里 new 一个匿名子类；我们同样，但它的 {@code registerModels()} 直接带码抛——
     * 数据生成整合这一步本仓没有（{@link #DATAGEN_UNSUPPORTED}）。这样 {@code models()} 交出去的
     * 构建器是真的（{@code getBuilder}/{@code withExistingParent} 都能用），而不是一个什么都不做的壳。
     */
    private final BlockModelProvider blockModels;

    public BlockStateProvider(class_7784 output, String modid, ExistingFileHelper existingFileHelper) {
        this.output = Objects.requireNonNull(output, "output");
        this.modid = Objects.requireNonNull(modid, "modid");
        this.existingFileHelper = Objects.requireNonNull(existingFileHelper, "existingFileHelper");
        this.blockModels = new BlockModelProvider(output, modid, existingFileHelper) {
            @Override
            protected void registerModels() {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + DATAGEN_UNSUPPORTED
                        + ": BlockStateProvider 内建的 blockModels 不登记模型——本加载器没有数据生成的输出端");
            }
        };
    }

    /** 方块模型构建器（上游 {@code models()}，返回构造器里建好的那一个）。 */
    public BlockModelProvider models() {
        return blockModels;
    }

    /**
     * 方块贴图在资源里的位置（上游 {@code blockTexture(Block)}）。
     *
     * <p>字节码：{@code key(block)} 取注册 id，再用
     * {@code new ResourceLocation(id.getNamespace(), BLOCK_FOLDER + "/" + id.getPath())} 造一个。
     * 所以 {@code minecraft:stone} 的贴图位置是 {@code minecraft:block/stone}。
     */
    public class_2960 blockTexture(class_2248 block) {
        class_2960 id = key(Objects.requireNonNull(block, "block"));
        return new class_2960(id.method_12836(), ModelProvider.BLOCK_FOLDER + "/" + id.method_12832());
    }

    /** 上游私有助手 {@code key(Block)}：{@code ForgeRegistries.BLOCKS.getKey(block)}（字节码 getstatic + invokeinterface）。 */
    private static class_2960 key(class_2248 block) {
        return net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(block);
    }

    /** 子类在这里声明方块状态；本类不调用它（数据生成不是我们的链路）。 */
    protected abstract void registerStatesAndModels();

    /**
     * 数据生成的入口：上游在这里把整批 json 写出去。
     *
     * @throws UnsupportedOperationException 我们没有数据生成的输出端（{@link #DATAGEN_UNSUPPORTED}）
     */
    @Override
    public CompletableFuture<?> method_10319(class_7403 cache) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + DATAGEN_UNSUPPORTED + ": " + method_10321()
                + " 不写文件——本加载器没有数据生成的输出端；这条调用不该被走到（数据生成不在启动链路上）");
    }

    /** 数据生成器报表里用的名字：模组 + 状态提供器，与上游同一套来源。 */
    @Override
    public String method_10321() {
        return modid + " block states";
    }

    /**
     * 上游 Forge 47.4.28 的 {@code BlockStateProvider.ConfiguredModelList}：一组 ConfiguredModel 的容器，
     * 负责把它们拼成 blockstate JSON 里的 variants 数组。
     *
     * <p>语料里本类是**类型引用**；四个成员按基线 MEMBER 行声明。实现是**真容器**：
     * 两个构造器与 append 都往同一张列表里加，{@link #toJSON()} 按 gson 生成
     * {"model": <位置>, "x"/"y" 旋转} 的数组——这是数据生成器唯一需要它做的事。
     */
    public static class ConfiguredModelList {

        private final java.util.List<ConfiguredModel> models = new java.util.ArrayList<>();

        public ConfiguredModelList(ConfiguredModel model) {
            if (model == null) {
                throw new IllegalArgumentException("模型不得为空：空模型会让 variants 里多一个空条目");
            }
            models.add(model);
        }

        public ConfiguredModelList(ConfiguredModel... models) {
            if (models == null) {
                throw new IllegalArgumentException("模型数组不得为空：调用方要构建变体就得给出模型");
            }
            for (ConfiguredModel model : models) {
                if (model == null) {
                    throw new IllegalArgumentException("模型元素不得为空：空条目无法生成合法 JSON");
                }
                this.models.add(model);
            }
        }

        public ConfiguredModelList append(ConfiguredModel... models) {
            for (ConfiguredModel model : models) {
                if (model == null) {
                    throw new IllegalArgumentException("追加的模型不得为空");
                }
                this.models.add(model);
            }
            return this;
        }

        public com.google.gson.JsonElement toJSON() {
            com.google.gson.JsonArray array = new com.google.gson.JsonArray();
            for (ConfiguredModel configured : models) {
                com.google.gson.JsonObject entry = new com.google.gson.JsonObject();
                entry.addProperty("model", configured.model.getLocation().toString());
                if (configured.rotationX != 0) {
                    entry.addProperty("x", configured.rotationX);
                }
                if (configured.rotationY != 0) {
                    entry.addProperty("y", configured.rotationY);
                }
                if (configured.uvLock) {
                    entry.addProperty("uvlock", true);
                }
                array.add(entry);
            }
            return array;
        }
    }
}
