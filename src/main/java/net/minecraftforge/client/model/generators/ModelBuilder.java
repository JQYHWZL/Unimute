package net.minecraftforge.client.model.generators;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import net.minecraft.class_2960;
import net.minecraftforge.common.data.ExistingFileHelper;

/**
 * 模型构建器（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.client.model.generators.ModelBuilder<T extends ModelBuilder<T>>}）。
 *
 * <p>上游是链式的：{@code texture(...).parent(...).element()...}，泛型自返回类型擦除后就是
 * {@link ModelBuilder}——模组字节码里的描述符是 {@code (...)Lnet/minecraftforge/client/model/generators/ModelBuilder;}，
 * 所以这里把返回值写成 {@code T}，擦除后与上游一致。
 *
 * <p><b>类层级按上游</b>：它是 {@link ModelFile} 的子类（上游 javap 原文：{@code ModelBuilder<T …>
 * extends ModelFile}）。写成并列会让模组字节里的 {@code checkcast ModelFile} 在验证期失败。
 *
 * <p><b>实现范围</b>：{@link #texture(String, class_2960)} 与 {@link #parent(String)} /
 * {@link #parent(ModelFile)}——它们只是把声明收进这张构建器（模型的父子关系与纹理键值），**不写任何文件**：
 * 我们没有数据生成器的输出端。没实现的成员（{@code loader()}、{@code renderType()} 等）
 * 不在此声明，调用会得到 {@code NoSuchMethodError}，而不是一个静默丢弃的调用。
 *
 * <p><b>本轮补齐的嵌套类型</b>（批次 5b-2）：{@link FaceRotation}、{@link ElementBuilder}、
 * {@link FaceBuilder} 与 {@link RotationBuilder}。它们是**真链式构建器**：每个 setter 记进字段并返回自身，
 * {@code end()} 回到上一层；**不做 JSON 采样**（产物由使用方读）。上游 {@code ElementBuilder} 的 16 个成员
 * 与 {@code FaceBuilder} 的 10 个成员按基线 MEMBER 行逐条声明。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
@SuppressWarnings("unchecked")
public class ModelBuilder<T extends ModelBuilder<T>> extends ModelFile {

    private final ModelFile modelFile;

    /**
     * 纹理槽位 → 纹理位置。**类型与上游一致是 {@code Map<String, String>}**（javap:
     * {@code protected final java.util.Map<java.lang.String, java.lang.String> textures}）：
     * 字段描述符擦除后一样，但模组 {@code getfield} 之后按 {@code String} 用——
     * 我们存 {@code ResourceLocation} 就会在模组那一侧 {@code ClassCastException}。
     */
    protected final Map<String, String> textures = new LinkedHashMap<>();

    /**
     * 父模型。上游就是这个字段（javap: {@code protected ModelFile parent}），**必须声明**：
     * 模组直接 {@code getfield} 它时，缺字段是 {@code NoSuchFieldError}，与缺方法是同一族。
     */
    protected ModelFile parent;

    /** 上游同名字段（{@code protected final List<ElementBuilder> elements}）：链式声明的立方体元素。 */
    protected final List<ElementBuilder> elements = new ArrayList<>();

    /** 上游同名字段（{@code protected boolean ambientOcclusion}）：环境光遮蔽开关，上游默认为真。 */
    protected boolean ambientOcclusion = true;

    /** 上游同名字段（{@code protected GuiLight guiLight}）：GUI 打光形态，未指定时为空。 */
    protected net.minecraft.class_793.class_4751 guiLight;

    /** 上游同名字段（{@code protected String renderType}）：普通图形下的渲染层名。 */
    protected String renderType;

    /** 上游同名字段（{@code protected String renderTypeFast}）：快速图形下的渲染层名。 */
    protected String renderTypeFast;

    /** 上游同名字段（{@code protected CustomLoaderBuilder<T> customLoader}）：自定义加载器构建器。 */
    protected CustomLoaderBuilder<T> customLoader;

    /** 上游同名字段（{@code protected final ExistingFileHelper existingFileHelper}）：检查文件是否存在的助手。 */
    protected final ExistingFileHelper existingFileHelper;

    /** 上游同名字段（{@code protected final TransformsBuilder transforms}）：物品变换构建器。 */
    protected final TransformsBuilder transforms = new TransformsBuilder();

    /** 上游同名字段（{@code private final RootTransformsBuilder rootTransforms}）：根变换构建器。 */
    private final RootTransformsBuilder rootTransforms = new RootTransformsBuilder();

    protected ModelBuilder(ModelFile modelFile) {
        super(Objects.requireNonNull(modelFile, "modelFile").getLocation());
        this.modelFile = Objects.requireNonNull(modelFile, "modelFile");
        this.existingFileHelper = null;
    }

    /**
     * 上游 {@code ModelBuilder(ResourceLocation, ExistingFileHelper)}：按位置与文件助手构造。
     *
     * <p>文件助手原样存下来，交给 {@link #customLoader(BiFunction)} 转给自定义加载器工厂。
     */
    protected ModelBuilder(class_2960 location, ExistingFileHelper existingFileHelper) {
        super(Objects.requireNonNull(location, "location"));
        this.modelFile = new ModelFile.UncheckedModelFile(location);
        this.existingFileHelper = existingFileHelper;
    }

    /** 这个构建器在往哪个模型文件里写。 */
    public ModelFile getModel() {
        return modelFile;
    }

    /** 给一个纹理槽位指定纹理位置（{@code "all"}、{@code "particle"} 这类键由模组自己决定）。 */
    public T texture(String key, String texture) {
        textures.put(Objects.requireNonNull(key, "key"), Objects.requireNonNull(texture, "texture"));
        return (T) this;
    }

    /** 同一个槽位，位置按 {@link class_2960} 给（上游两个重载都在，不合并）。 */
    public T texture(String key, class_2960 texture) {
        return texture(key, Objects.requireNonNull(texture, "texture").toString());
    }

    /** 指定父模型（按位置）。 */
    public T parent(class_2960 parent) {
        this.parent = new ModelFile.UncheckedModelFile(Objects.requireNonNull(parent, "parent"));
        return (T) this;
    }

    /** 指定父模型（按 {@link ModelFile}）。 */
    public T parent(ModelFile parent) {
        this.parent = Objects.requireNonNull(parent, "parent");
        return (T) this;
    }

    /** 已经声明的纹理槽位（不可变视图；宿主/工具要读时用这一份）。 */
    public Map<String, String> declaredTextures() {
        return java.util.Collections.unmodifiableMap(textures);
    }

    /** 父模型位置；没指定时为空串（与「指定了但内容为空」不同，后者由 {@link #parent(class_2960)} 拒掉）。 */
    public String declaredParent() {
        return parent == null ? "" : parent.getLocation().toString();
    }

    /** 上游 {@code exists()}：上游字节码恒 {@code iconst_1; ireturn}，这里照抄，不假称做过存在性检查。 */
    protected boolean exists() {
        return true;
    }

    /** 上游 {@code ao(boolean)}：写入环境光遮蔽开关并返回自身。 */
    public T ao(boolean ao) {
        this.ambientOcclusion = ao;
        return (T) this;
    }

    /** 上游 {@code guiLight(GuiLight)}：写入 GUI 打光形态并返回自身。 */
    public T guiLight(net.minecraft.class_793.class_4751 guiLight) {
        this.guiLight = guiLight;
        return (T) this;
    }

    /** 上游 {@code renderType(String)}：按字符串造位置后转调 {@link #renderType(class_2960)}。 */
    public T renderType(String renderType) {
        return renderType(new class_2960(renderType));
    }

    /** 上游 {@code renderType(String, String)}：两条字符串各转成位置后转调两参版。 */
    public T renderType(String renderType, String renderTypeFast) {
        return renderType(new class_2960(renderType), new class_2960(renderTypeFast));
    }

    /** 上游 {@code renderType(ResourceLocation)}：写入普通渲染层，并清掉快速图形渲染层。 */
    public T renderType(class_2960 renderType) {
        this.renderType = renderType.toString();
        this.renderTypeFast = null;
        return (T) this;
    }

    /** 上游 {@code renderType(ResourceLocation, ResourceLocation)}：普通与快速图形两条渲染层都写入。 */
    public T renderType(class_2960 renderType, class_2960 renderTypeFast) {
        this.renderType = renderType.toString();
        this.renderTypeFast = renderTypeFast.toString();
        return (T) this;
    }

    /** 上游 {@code transforms()}：返回本构建器的物品变换构建器（真实字段，不是空壳）。 */
    public TransformsBuilder transforms() {
        return transforms;
    }

    /** 上游 {@code rootTransforms()}：返回本构建器的根变换构建器。 */
    public RootTransformsBuilder rootTransforms() {
        return rootTransforms;
    }

    /** 上游 {@code element()}：新建一个元素构建器、登记进 {@link #elements} 并返回它。 */
    public ElementBuilder element() {
        ElementBuilder element = new ElementBuilder();
        elements.add(element);
        return element;
    }

    /** 上游 {@code element(int)}：按索引取回先前登记的元素构建器。 */
    public ElementBuilder element(int index) {
        return elements.get(index);
    }

    /** 上游 {@code getElementCount()}：已登记的元素个数。 */
    public int getElementCount() {
        return elements.size();
    }

    /** 上游 {@code customLoader(BiFunction)}：把本构建器与文件助手交给工厂，并记住返回的加载器构建器。 */
    public <L extends CustomLoaderBuilder<T>> L customLoader(BiFunction<T, ExistingFileHelper, L> factory) {
        L loader = factory.apply((T) this, existingFileHelper);
        this.customLoader = loader;
        return loader;
    }

    /**
     * 上游 {@code toJson()}：整份模型 JSON 的序列化。
     *
     * <p>它需要写齐父模型、元素、物品变换与自定义加载器，本垫片没有数据生成产物树与
     * Forge 给原版类打的补丁成员，返回空对象会让模组静默产出没有内容的模型，因此带码抛。
     */
    public JsonObject toJson() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 垫片未实现 ModelBuilder#toJson：整份模型 JSON 要写齐父模型、元素与变换，"
                + "本垫片没有数据生成产物树，返回空对象会让模组静默产出没有内容的模型");
    }

    /**
     * 上游 Forge 47.4.28 的 {@code ModelBuilder.FaceRotation}：面 UV 旋转四档。
     *
     * <p>顺序照抄上游（{@code ZERO} → {@code CLOCKWISE_90} → {@code COUNTERCLOCKWISE_90} → {@code UPSIDE_DOWN}）。
     */
    public enum FaceRotation {
        ZERO,
        CLOCKWISE_90,
        COUNTERCLOCKWISE_90,
        UPSIDE_DOWN
    }

    /**
     * 上游 Forge 47.4.28 的 {@code ModelBuilder.ElementBuilder}：立方体元素的链式构建器。
     *
     * <p>每个 setter 记进本元素并返回自身；{@link #end()} 回到本 {@code ModelBuilder}；
     * {@link #face(net.minecraft.class_2350)} 给出面构建器。**不做 JSON 采样**。
     */
    public class ElementBuilder {

        private final Map<net.minecraft.class_2350, FaceBuilder> faces = new LinkedHashMap<>();

        private float[] from = {0f, 0f, 0f};

        private float[] to = {16f, 16f, 16f};

        private boolean shade = true;

        private int color = 0xFFFFFFFF;

        private boolean ao = true;

        private boolean calculateNormals;

        private int emissivityBlock;

        private int emissivitySky;

        public ElementBuilder from(float x, float y, float z) {
            this.from = new float[] {x, y, z};
            return this;
        }

        public ElementBuilder to(float x, float y, float z) {
            this.to = new float[] {x, y, z};
            return this;
        }

        public ElementBuilder ao(boolean ao) {
            this.ao = ao;
            return this;
        }

        public ElementBuilder shade(boolean shade) {
            this.shade = shade;
            return this;
        }

        public ElementBuilder color(int color) {
            this.color = color;
            return this;
        }

        public ElementBuilder calculateNormals(boolean calculateNormals) {
            this.calculateNormals = calculateNormals;
            return this;
        }

        public ElementBuilder textureAll(String texture) {
            for (net.minecraft.class_2350 direction : net.minecraft.class_2350.values()) {
                face(direction).texture(texture);
            }
            return this;
        }

        public ElementBuilder texture(String texture) {
            return textureAll(texture);
        }

        public ElementBuilder cube(String texture) {
            return textureAll(texture);
        }

        public ElementBuilder faces(java.util.function.BiConsumer<net.minecraft.class_2350, FaceBuilder> action) {
            for (Map.Entry<net.minecraft.class_2350, FaceBuilder> entry : faces.entrySet()) {
                action.accept(entry.getKey(), entry.getValue());
            }
            return this;
        }

        public ElementBuilder allFaces(java.util.function.BiConsumer<net.minecraft.class_2350, FaceBuilder> action) {
            for (net.minecraft.class_2350 direction : net.minecraft.class_2350.values()) {
                action.accept(direction, face(direction));
            }
            return this;
        }

        public ElementBuilder emissivity(int block, int sky) {
            this.emissivityBlock = block;
            this.emissivitySky = sky;
            return this;
        }

        public FaceBuilder face(net.minecraft.class_2350 direction) {
            if (direction == null) {
                throw new IllegalArgumentException("面方向不得为空：没有方向就没有要构建的面");
            }
            return faces.computeIfAbsent(direction, key -> new FaceBuilder());
        }

        public RotationBuilder rotation() {
            return new RotationBuilder();
        }

        public ModelBuilder<T> end() {
            return ModelBuilder.this;
        }

        /** 上游 Forge 47.4.28 的 {@code ModelBuilder.ElementBuilder.RotationBuilder}：元素级旋转。 */
        public class RotationBuilder {

            private float angle;

            private String axis = "y";

            private float[] origin = {8f, 8f, 8f};

            private boolean rescale;

            public RotationBuilder angle(float angle) {
                this.angle = angle;
                return this;
            }

            public RotationBuilder axis(net.minecraft.class_2350.class_2352 axis) {
                if (axis == null) {
                    throw new IllegalArgumentException("旋转轴不得为空：没有轴就没有旋转可言");
                }
                this.axis = String.valueOf(axis);
                return this;
            }

            public RotationBuilder origin(float x, float y, float z) {
                this.origin = new float[] {x, y, z};
                return this;
            }

            public RotationBuilder rescale(boolean rescale) {
                this.rescale = rescale;
                return this;
            }

            public ElementBuilder end() {
                return ElementBuilder.this;
            }
        }

        /**
         * 上游 Forge 47.4.28 的 {@code ModelBuilder.ElementBuilder.FaceBuilder}：单面构建器。
         *
         * <p>构造器按上游是**包内可见**（{@code FaceBuilder(ElementBuilder)} 的 access 是 0）：面由
         * {@code ElementBuilder#face(direction)} 建，模组不该自己 new 一个游离的面。
         */
        public class FaceBuilder {

            FaceBuilder() {
            }

            private String texture = "";

            private int tintindex = -1;

            private net.minecraft.class_2350 cullface;

            private int rotation;

            private float[] uvs = {0f, 0f, 16f, 16f};

            private int color = 0xFFFFFFFF;

            private boolean ao = true;

            private boolean calculateNormals;

            private int emissivityBlock;

            private int emissivitySky;

            public FaceBuilder texture(String texture) {
                this.texture = texture == null ? "" : texture;
                return this;
            }

            public FaceBuilder tintindex(int tintindex) {
                this.tintindex = tintindex;
                return this;
            }

            public FaceBuilder cullface(net.minecraft.class_2350 cullface) {
                this.cullface = cullface;
                return this;
            }

            public FaceBuilder rotation(FaceRotation rotation) {
                this.rotation = rotation == null ? 0 : switch (rotation) {
                    case ZERO -> 0;
                    case CLOCKWISE_90 -> 90;
                    case COUNTERCLOCKWISE_90 -> 270;
                    case UPSIDE_DOWN -> 180;
                };
                return this;
            }

            public FaceBuilder uvs(float u1, float v1, float u2, float v2) {
                this.uvs = new float[] {u1, v1, u2, v2};
                return this;
            }

            public FaceBuilder color(int color) {
                this.color = color;
                return this;
            }

            public FaceBuilder ao(boolean ao) {
                this.ao = ao;
                return this;
            }

            public FaceBuilder calculateNormals(boolean calculateNormals) {
                this.calculateNormals = calculateNormals;
                return this;
            }

            public FaceBuilder emissivity(int block, int sky) {
                this.emissivityBlock = block;
                this.emissivitySky = sky;
                return this;
            }

            public ElementBuilder end() {
                return ElementBuilder.this;
            }
        }
    }

    /**
     * 上游 {@code ModelBuilder.TransformsBuilder}：按显示上下文登记物品变换。
     *
     * <p>本垫片声明类型与构造形态，让描述符 {@code ModelBuilder$TransformsBuilder} 可链接；
     * 各变换条目的序列化由后续批次补齐，这里只给真实字段与回链。
     */
    public class TransformsBuilder {

        public TransformsBuilder() {
        }

        /** 回到父构建器。 */
        public ModelBuilder<T> end() {
            return ModelBuilder.this;
        }

        /**
         * 上游 {@code transform(ItemDisplayContext)}：按显示上下文开一条物品变换片段。
         *
         * <p>物品变换要写进模型 JSON 的 display 节点，本垫片没有序列化输出端；造一个空片段会让模组
         * 以为变换已登记而静默产出没有 display 的模型，因此带码抛。
         */
        public TransformVecBuilder transform(net.minecraft.class_811 context) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.TransformsBuilder#transform：本垫片没有物品变换的序列化输出端，"
                    + "造一个空片段会让模组以为变换已登记而静默产出没有 display 的模型");
        }

        /**
         * 上游 {@code ModelBuilder.TransformsBuilder.TransformVecBuilder}：单个显示上下文的变换片段。
         *
         * <p>本垫片声明类型与链式形制，让描述符 {@code ModelBuilder$TransformsBuilder$TransformVecBuilder} 可链接；
         * 各 setter 没有序列化输出端，一律带码抛，不给会让模组误以为变换已落盘的假值。
         */
        public class TransformVecBuilder {

            TransformVecBuilder() {
            }

            /** 回到 {@link TransformsBuilder}。 */
            public TransformsBuilder end() {
                return TransformsBuilder.this;
            }

            /**
             * 上游 {@code leftRotation(float, float, float)}：设置左旋转分量。
             *
             * <p>本垫片没有物品变换的序列化输出端，返回自身会让模组以为左旋转已登记而静默丢失。
             */
            public TransformVecBuilder leftRotation(float x, float y, float z) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                        "unimute 垫片未实现 ModelBuilder.TransformsBuilder.TransformVecBuilder#leftRotation："
                        + "本垫片没有物品变换的序列化输出端，返回自身会让模组以为左旋转已登记而静默丢失");
            }

            /**
             * 上游 {@code rightRotation(float, float, float)}：设置右旋转分量。
             *
             * <p>本垫片没有物品变换的序列化输出端，返回自身会让模组以为右旋转已登记而静默丢失。
             */
            public TransformVecBuilder rightRotation(float x, float y, float z) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                        "unimute 垫片未实现 ModelBuilder.TransformsBuilder.TransformVecBuilder#rightRotation："
                        + "本垫片没有物品变换的序列化输出端，返回自身会让模组以为右旋转已登记而静默丢失");
            }

            /**
             * 上游 {@code rotation(float, float, float)}：设置通用旋转分量。
             *
             * <p>本垫片没有物品变换的序列化输出端，返回自身会让模组以为旋转已登记而静默丢失。
             */
            public TransformVecBuilder rotation(float x, float y, float z) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                        "unimute 垫片未实现 ModelBuilder.TransformsBuilder.TransformVecBuilder#rotation："
                        + "本垫片没有物品变换的序列化输出端，返回自身会让模组以为旋转已登记而静默丢失");
            }

            /**
             * 上游 {@code scale(float)}：按单一标量设置缩放。
             *
             * <p>本垫片没有物品变换的序列化输出端，返回自身会让模组以为缩放已登记而静默丢失。
             */
            public TransformVecBuilder scale(float scale) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                        "unimute 垫片未实现 ModelBuilder.TransformsBuilder.TransformVecBuilder#scale："
                        + "本垫片没有物品变换的序列化输出端，返回自身会让模组以为缩放已登记而静默丢失");
            }

            /**
             * 上游 {@code scale(float, float, float)}：按三轴分量设置缩放。
             *
             * <p>本垫片没有物品变换的序列化输出端，返回自身会让模组以为缩放已登记而静默丢失。
             */
            public TransformVecBuilder scale(float x, float y, float z) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                        "unimute 垫片未实现 ModelBuilder.TransformsBuilder.TransformVecBuilder#scale(FFF)："
                        + "本垫片没有物品变换的序列化输出端，返回自身会让模组以为缩放已登记而静默丢失");
            }

            /**
             * 上游 {@code translation(float, float, float)}：设置平移分量。
             *
             * <p>本垫片没有物品变换的序列化输出端，返回自身会让模组以为平移已登记而静默丢失。
             */
            public TransformVecBuilder translation(float x, float y, float z) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                        "unimute 垫片未实现 ModelBuilder.TransformsBuilder.TransformVecBuilder#translation："
                        + "本垫片没有物品变换的序列化输出端，返回自身会让模组以为平移已登记而静默丢失");
            }
        }
    }

    /**
     * 上游 {@code ModelBuilder.RootTransformsBuilder}：根变换（平移／旋转／缩放／原点）。
     *
     * <p>本垫片声明类型，让描述符 {@code ModelBuilder$RootTransformsBuilder} 可链接；
     * 各 setter 的序列化由后续批次补齐，这里只给真实字段与回链。
     */
    public class RootTransformsBuilder {

        RootTransformsBuilder() {
        }

        /** 回到父构建器。 */
        public ModelBuilder<T> end() {
            return ModelBuilder.this;
        }

        /**
         * 上游 {@code leftRotation(float, float, float, boolean)}：按三轴与角度制设置左旋转。
         *
         * <p>根变换要写进模型 JSON 的 transform 节点，本垫片没有序列化输出端；返回自身会让模组
         * 以为根左旋转已登记而静默产出没有该变换的模型，因此带码抛。
         */
        public RootTransformsBuilder leftRotation(float x, float y, float z, boolean degrees) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#leftRotation(FFFZ)：本垫片没有根变换的序列化输出端，"
                    + "返回自身会让模组以为根左旋转已登记而静默产出没有该变换的模型");
        }

        /**
         * 上游 {@code leftRotation(Quaternionf)}：按四元数设置左旋转。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为根左旋转已登记而静默丢失。
         */
        public RootTransformsBuilder leftRotation(org.joml.Quaternionf rotation) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#leftRotation(Quaternionf)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为根左旋转已登记而静默丢失");
        }

        /**
         * 上游 {@code origin(TransformOrigin)}：按命名原点设置变换中心。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为原点已登记而静默丢失。
         */
        public RootTransformsBuilder origin(net.minecraftforge.common.util.TransformationHelper.TransformOrigin origin) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#origin(TransformOrigin)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为原点已登记而静默丢失");
        }

        /**
         * 上游 {@code origin(Vector3f)}：按向量设置变换中心。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为原点已登记而静默丢失。
         */
        public RootTransformsBuilder origin(org.joml.Vector3f origin) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#origin(Vector3f)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为原点已登记而静默丢失");
        }

        /**
         * 上游 {@code postRotation(float, float, float, boolean)}：按三轴与角度制设置后旋转。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为根后旋转已登记而静默丢失。
         */
        public RootTransformsBuilder postRotation(float x, float y, float z, boolean degrees) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#postRotation(FFFZ)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为根后旋转已登记而静默丢失");
        }

        /**
         * 上游 {@code postRotation(Quaternionf)}：按四元数设置后旋转。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为根后旋转已登记而静默丢失。
         */
        public RootTransformsBuilder postRotation(org.joml.Quaternionf rotation) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#postRotation(Quaternionf)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为根后旋转已登记而静默丢失");
        }

        /**
         * 上游 {@code rightRotation(float, float, float, boolean)}：按三轴与角度制设置右旋转。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为根右旋转已登记而静默丢失。
         */
        public RootTransformsBuilder rightRotation(float x, float y, float z, boolean degrees) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#rightRotation(FFFZ)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为根右旋转已登记而静默丢失");
        }

        /**
         * 上游 {@code rightRotation(Quaternionf)}：按四元数设置右旋转。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为根右旋转已登记而静默丢失。
         */
        public RootTransformsBuilder rightRotation(org.joml.Quaternionf rotation) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#rightRotation(Quaternionf)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为根右旋转已登记而静默丢失");
        }

        /**
         * 上游 {@code rotation(float, float, float, boolean)}：按三轴与角度制设置通用旋转。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为根旋转已登记而静默丢失。
         */
        public RootTransformsBuilder rotation(float x, float y, float z, boolean degrees) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#rotation(FFFZ)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为根旋转已登记而静默丢失");
        }

        /**
         * 上游 {@code rotation(Quaternionf)}：按四元数设置通用旋转。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为根旋转已登记而静默丢失。
         */
        public RootTransformsBuilder rotation(org.joml.Quaternionf rotation) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#rotation(Quaternionf)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为根旋转已登记而静默丢失");
        }

        /**
         * 上游 {@code scale(float)}：按单一标量设置缩放。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为缩放已登记而静默丢失。
         */
        public RootTransformsBuilder scale(float scale) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#scale(F)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为缩放已登记而静默丢失");
        }

        /**
         * 上游 {@code scale(float, float, float)}：按三轴分量设置缩放。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为缩放已登记而静默丢失。
         */
        public RootTransformsBuilder scale(float x, float y, float z) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#scale(FFF)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为缩放已登记而静默丢失");
        }

        /**
         * 上游 {@code scale(Vector3f)}：按向量设置缩放。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为缩放已登记而静默丢失。
         */
        public RootTransformsBuilder scale(org.joml.Vector3f scale) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#scale(Vector3f)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为缩放已登记而静默丢失");
        }

        /**
         * 上游 {@code toJson()}：把根变换序列化成 JSON 节点。
         *
         * <p>根变换要写进模型 JSON 的 transform 节点，本垫片没有序列化输出端；返回空对象会让模组
         * 静默产出没有根变换的模型，因此带码抛。
         */
        public com.google.gson.JsonObject toJson() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#toJson：本垫片没有根变换的序列化输出端，"
                    + "返回空对象会让模组静默产出没有根变换的模型");
        }

        /**
         * 上游 {@code transform(Transformation)}：按完整变换对象设置根变换。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为根变换已登记而静默丢失。
         */
        public RootTransformsBuilder transform(net.minecraft.class_4590 transformation) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#transform："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为根变换已登记而静默丢失");
        }

        /**
         * 上游 {@code translation(float, float, float)}：按三轴分量设置平移。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为平移已登记而静默丢失。
         */
        public RootTransformsBuilder translation(float x, float y, float z) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#translation(FFF)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为平移已登记而静默丢失");
        }

        /**
         * 上游 {@code translation(Vector3f)}：按向量设置平移。
         *
         * <p>本垫片没有根变换的序列化输出端，返回自身会让模组以为平移已登记而静默丢失。
         */
        public RootTransformsBuilder translation(org.joml.Vector3f translation) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "unimute 垫片未实现 ModelBuilder.RootTransformsBuilder#translation(Vector3f)："
                    + "本垫片没有根变换的序列化输出端，返回自身会让模组以为平移已登记而静默丢失");
        }
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    protected java.util.List elements;
    protected java.util.Map textures;
    // endregion generated by tools/shim-gen
}
