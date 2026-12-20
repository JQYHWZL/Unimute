package net.minecraftforge.client.model.generators;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.class_2960;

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

    protected ModelBuilder(ModelFile modelFile) {
        super(Objects.requireNonNull(modelFile, "modelFile").getLocation());
        this.modelFile = Objects.requireNonNull(modelFile, "modelFile");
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
}
