package net.minecraftforge.client.model.generators;


/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28（client/model/generators；上游字节 mojmap+SRG→intermediary 投影后反编译移植）
 */
import com.google.common.base.Preconditions;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import net.minecraft.class_1047;
import net.minecraft.class_2350;
import net.minecraft.class_2960;
import net.minecraft.class_3532;
import net.minecraft.class_4590;
import net.minecraft.class_783;
import net.minecraft.class_785;
import net.minecraft.class_787;
import net.minecraft.class_789;
import net.minecraft.class_793;
import net.minecraft.class_804;
import net.minecraft.class_811;
import net.minecraftforge.client.model.ForgeFaceData;
import net.minecraftforge.client.model.generators.CustomLoaderBuilder;
import net.minecraftforge.client.model.generators.ModelBuilder;
import net.minecraftforge.client.model.generators.ModelFile;
import net.minecraftforge.client.model.generators.ModelProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.common.util.TransformationHelper;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.VisibleForTesting;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public class ModelBuilder<T extends ModelBuilder<T>>
extends ModelFile {
    @Nullable
    protected ModelFile parent;
    protected final Map<String, String> textures = new LinkedHashMap<String, String>();
    protected final TransformsBuilder transforms = new TransformsBuilder();
    protected final ExistingFileHelper existingFileHelper;
    protected String renderType = null;
    protected String renderTypeFast = null;
    protected boolean ambientOcclusion = true;
    protected class_793.class_4751 guiLight = null;
    protected final List<ElementBuilder> elements = new ArrayList<ElementBuilder>();
    protected CustomLoaderBuilder<T> customLoader = null;
    private final RootTransformsBuilder rootTransforms = new RootTransformsBuilder();

    protected ModelBuilder(class_2960 outputLocation, ExistingFileHelper existingFileHelper) {
        super(outputLocation);
        this.existingFileHelper = existingFileHelper;
    }

    private T self() {
        return (T)this;
    }

    @Override
    protected boolean exists() {
        return true;
    }

    public T parent(ModelFile parent) {
        Preconditions.checkNotNull((Object)parent, (Object)"Parent must not be null");
        parent.assertExistence();
        this.parent = parent;
        return this.self();
    }

    public T texture(String key, String texture) {
        Preconditions.checkNotNull((Object)key, (Object)"Key must not be null");
        Preconditions.checkNotNull((Object)texture, (Object)"Texture must not be null");
        if (texture.charAt(0) == '#') {
            this.textures.put(key, texture);
            return this.self();
        }
        class_2960 asLoc = texture.contains(":") ? class_2960.method_60654(texture) : class_2960.method_60655(this.getLocation().method_12836(), texture);
        return this.texture(key, asLoc);
    }

    public T texture(String key, class_2960 texture) {
        Preconditions.checkNotNull((Object)key, (Object)"Key must not be null");
        Preconditions.checkNotNull((Object)texture, (Object)"Texture must not be null");
        Preconditions.checkArgument((boolean)this.existingFileHelper.exists(texture, (ExistingFileHelper.IResourceType)ModelProvider.TEXTURE), (String)"Texture %s does not exist in any known resource pack", (Object)texture);
        this.textures.put(key, texture.toString());
        return this.self();
    }

    public T renderType(String renderType) {
        Preconditions.checkNotNull((Object)renderType, (Object)"Render type must not be null");
        return this.renderType(class_2960.method_60654(renderType));
    }

    public T renderType(String renderType, String renderTypeFast) {
        Preconditions.checkNotNull((Object)renderType, (Object)"Render type must not be null");
        Preconditions.checkNotNull((Object)renderTypeFast, (Object)"Render type for fast graphics must not be null");
        return this.renderType(class_2960.method_60654(renderType), class_2960.method_60654(renderTypeFast));
    }

    public T renderType(class_2960 renderType) {
        Preconditions.checkNotNull((Object)renderType, (Object)"Render type must not be null");
        this.renderType = renderType.toString();
        this.renderTypeFast = null;
        return this.self();
    }

    public T renderType(class_2960 renderType, class_2960 renderTypeFast) {
        Preconditions.checkNotNull((Object)renderType, (Object)"Render type must not be null");
        Preconditions.checkNotNull((Object)renderTypeFast, (Object)"Render type for fast graphics must not be null");
        this.renderType = renderType.toString();
        this.renderTypeFast = renderTypeFast.toString();
        return this.self();
    }

    public TransformsBuilder transforms() {
        return this.transforms;
    }

    public T ao(boolean ao) {
        this.ambientOcclusion = ao;
        return this.self();
    }

    public T guiLight(class_793.class_4751 light) {
        this.guiLight = light;
        return this.self();
    }

    public ElementBuilder element() {
        Preconditions.checkState((this.customLoader == null ? 1 : 0) != 0, (Object)"Cannot use elements and custom loaders at the same time");
        ElementBuilder ret = new ElementBuilder();
        this.elements.add(ret);
        return ret;
    }

    public ElementBuilder element(int index) {
        Preconditions.checkState((this.customLoader == null ? 1 : 0) != 0, (Object)"Cannot use elements and custom loaders at the same time");
        Preconditions.checkElementIndex((int)index, (int)this.elements.size(), (String)"Element index");
        return this.elements.get(index);
    }

    public int getElementCount() {
        return this.elements.size();
    }

    public <L extends CustomLoaderBuilder<T>> L customLoader(BiFunction<T, ExistingFileHelper, L> customLoaderFactory) {
        CustomLoaderBuilder customLoader;
        Preconditions.checkState((this.elements.size() == 0 ? 1 : 0) != 0, (Object)"Cannot use elements and custom loaders at the same time");
        Preconditions.checkNotNull(customLoaderFactory, (Object)"customLoaderFactory must not be null");
        this.customLoader = customLoader = (CustomLoaderBuilder)customLoaderFactory.apply(this.self(), this.existingFileHelper);
        return (L)customLoader;
    }

    public RootTransformsBuilder rootTransforms() {
        return this.rootTransforms;
    }

    @VisibleForTesting
    public JsonObject toJson() {
        JsonObject transform;
        Map<class_811, class_804> transforms;
        JsonObject root = new JsonObject();
        if (this.parent != null) {
            root.addProperty("parent", this.parent.getLocation().toString());
        }
        if (!this.ambientOcclusion) {
            root.addProperty("ambientocclusion", Boolean.valueOf(this.ambientOcclusion));
        }
        if (this.guiLight != null) {
            root.addProperty("gui_light", this.guiLight == class_793.class_4751.field_21858 ? "front" : "side");
        }
        if (this.renderType != null) {
            root.addProperty("render_type", this.renderType);
        }
        if (this.renderTypeFast != null) {
            root.addProperty("render_type_fast", this.renderTypeFast);
        }
        if (!(transforms = this.transforms.build()).isEmpty()) {
            JsonObject display = new JsonObject();
            for (Map.Entry<class_811, class_804> entry : transforms.entrySet()) {
                JsonObject transform2 = new JsonObject();
                class_804 vec = entry.getValue();
                if (vec.equals((Object)class_804.field_4284)) continue;
                if (!vec.field_4286.equals(new Vector3f())) {
                    transform2.add("translation", (JsonElement)this.serializeVector3f(entry.getValue().field_4286));
                }
                if (!vec.field_4287.equals(new Vector3f())) {
                    transform2.add("rotation", (JsonElement)this.serializeVector3f(vec.field_4287));
                }
                if (!vec.field_4285.equals(new Vector3f(1.0f, 1.0f, 1.0f))) {
                    transform2.add("scale", (JsonElement)this.serializeVector3f(entry.getValue().field_4285));
                }
                display.add(entry.getKey().method_15434(), (JsonElement)transform2);
            }
            root.add("display", (JsonElement)display);
        }
        if (!this.textures.isEmpty()) {
            JsonObject textures = new JsonObject();
            for (Map.Entry<String, String> entry : this.textures.entrySet()) {
                textures.addProperty(entry.getKey(), this.serializeLocOrKey(entry.getValue()));
            }
            root.add("textures", (JsonElement)textures);
        }
        if (!this.elements.isEmpty()) {
            JsonArray elements = new JsonArray();
            this.elements.stream().map(ElementBuilder::build).forEach(part -> {
                JsonObject partObj = new JsonObject();
                partObj.add("from", (JsonElement)this.serializeVector3f(part.field_4228));
                partObj.add("to", (JsonElement)this.serializeVector3f(part.field_4231));
                if (part.field_4232 != null) {
                    JsonObject rotation = new JsonObject();
                    rotation.add("origin", (JsonElement)this.serializeVector3f(part.field_4232.comp_1118()));
                    rotation.addProperty("axis", part.field_4232.comp_1119().method_15434());
                    rotation.addProperty("angle", (Number)Float.valueOf(part.field_4232.comp_1120()));
                    if (part.field_4232.comp_1121()) {
                        rotation.addProperty("rescale", Boolean.valueOf(part.field_4232.comp_1121()));
                    }
                    partObj.add("rotation", (JsonElement)rotation);
                }
                if (!part.field_4229) {
                    partObj.addProperty("shade", Boolean.valueOf(part.field_4229));
                }
                if (!getFaceData(part).equals((Object)ForgeFaceData.DEFAULT)) {
                    partObj.add("forge_data", (JsonElement)ForgeFaceData.CODEC.encodeStart((DynamicOps)JsonOps.INSTANCE, getFaceData(part)).result().get());
                }
                JsonObject faces = new JsonObject();
                for (class_2350 dir : class_2350.values()) {
                    class_783 face = (class_783)part.field_4230.get(dir);
                    if (face == null) continue;
                    JsonObject faceObj = new JsonObject();
                    faceObj.addProperty("texture", this.serializeLocOrKey(face.comp_2869()));
                    faceObj.add("uv", new Gson().toJsonTree((Object)face.comp_2870().field_4235));
                    if (face.comp_2867() != null) {
                        faceObj.addProperty("cullface", face.comp_2867().method_15434());
                    }
                    if (face.comp_2870().field_4234 != 0) {
                        faceObj.addProperty("rotation", (Number)face.comp_2870().field_4234);
                    }
                    if (face.comp_2868() != -1) {
                        faceObj.addProperty("tintindex", (Number)face.comp_2868());
                    }
                    if (!getFaceData(face).equals((Object)ForgeFaceData.DEFAULT)) {
                        faceObj.add("forge_data", (JsonElement)ForgeFaceData.CODEC.encodeStart((DynamicOps)JsonOps.INSTANCE, getFaceData(face)).result().get());
                    }
                    faces.add(dir.method_15434(), (JsonElement)faceObj);
                }
                if (!part.field_4230.isEmpty()) {
                    partObj.add("faces", (JsonElement)faces);
                }
                elements.add((JsonElement)partObj);
            });
            root.add("elements", (JsonElement)elements);
        }
        if ((transform = this.rootTransforms.toJson()).size() > 0) {
            root.add("transform", (JsonElement)transform);
        }
        if (this.customLoader != null) {
            return this.customLoader.toJson(root);
        }
        return root;
    }

    private String serializeLocOrKey(String tex) {
        if (tex.charAt(0) == '#') {
            return tex;
        }
        return class_2960.method_60654(tex).toString();
    }

    private JsonArray serializeVector3f(Vector3f vec) {
        JsonArray ret = new JsonArray();
        ret.add(this.serializeFloat(vec.x()));
        ret.add(this.serializeFloat(vec.y()));
        ret.add(this.serializeFloat(vec.z()));
        return ret;
    }

    private Number serializeFloat(float f) {
        if ((float)((int)f) == f) {
            return (int)f;
        }
        return Float.valueOf(f);
    }

    public class TransformsBuilder {
        private final Map<class_811, ModelBuilder.TransformsBuilder.TransformVecBuilder> transforms = new LinkedHashMap<class_811, ModelBuilder.TransformsBuilder.TransformVecBuilder>();

        public ModelBuilder.TransformsBuilder.TransformVecBuilder transform(class_811 type) {
            Preconditions.checkNotNull((Object)type, (Object)"Perspective cannot be null");
            return this.transforms.computeIfAbsent(type, x$0 -> new TransformVecBuilder((class_811)x$0));
        }

        Map<class_811, class_804> build() {
            return this.transforms.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> ((TransformVecBuilder)e.getValue()).build(), (k1, k2) -> {
                throw new IllegalArgumentException();
            }, LinkedHashMap::new));
        }

        public T end() {
            return ModelBuilder.this.self();
        }

        public class TransformVecBuilder {
            private Vector3f rotation = new Vector3f();
            private Vector3f translation = new Vector3f();
            private Vector3f scale = new Vector3f(1.0f, 1.0f, 1.0f);
            
            TransformVecBuilder(class_811 type) {
            }

            public ModelBuilder.TransformsBuilder.TransformVecBuilder rotation(float x, float y, float z) {
                this.rotation = new Vector3f(x, y, z);
                return this;
            }

            public ModelBuilder.TransformsBuilder.TransformVecBuilder leftRotation(float x, float y, float z) {
                return this.rotation(x, y, z);
            }

            public ModelBuilder.TransformsBuilder.TransformVecBuilder translation(float x, float y, float z) {
                this.translation = new Vector3f(x, y, z);
                return this;
            }

            public ModelBuilder.TransformsBuilder.TransformVecBuilder scale(float sc) {
                return this.scale(sc, sc, sc);
            }

            public ModelBuilder.TransformsBuilder.TransformVecBuilder scale(float x, float y, float z) {
                this.scale = new Vector3f(x, y, z);
                return this;
            }

            public ModelBuilder.TransformsBuilder.TransformVecBuilder rightRotation(float x, float y, float z) {
                return this;
            }

            class_804 build() {
                return new class_804(this.rotation, this.translation, this.scale);
            }

            public TransformsBuilder end() {
                return TransformsBuilder.this;
            }
        }
    }

    public class RootTransformsBuilder {
        private static final Vector3f ONE = new Vector3f(1.0f, 1.0f, 1.0f);
        private Vector3f translation = new Vector3f();
        private Quaternionf leftRotation = new Quaternionf();
        private Quaternionf rightRotation = new Quaternionf();
        private Vector3f scale = ONE;
        @Nullable
        private TransformationHelper.TransformOrigin origin;
        @Nullable
        private Vector3f originVec;

        RootTransformsBuilder() {
        }

        public RootTransformsBuilder translation(Vector3f translation) {
            this.translation = (Vector3f)Preconditions.checkNotNull((Object)translation, (Object)"Translation must not be null");
            return this;
        }

        public RootTransformsBuilder translation(float x, float y, float z) {
            return this.translation(new Vector3f(x, y, z));
        }

        public RootTransformsBuilder rotation(Quaternionf rotation) {
            this.leftRotation = (Quaternionf)Preconditions.checkNotNull((Object)rotation, (Object)"Rotation must not be null");
            return this;
        }

        public RootTransformsBuilder rotation(float x, float y, float z, boolean isDegrees) {
            return this.rotation(TransformationHelper.quatFromXYZ((float)x, (float)y, (float)z, (boolean)isDegrees));
        }

        public RootTransformsBuilder leftRotation(Quaternionf leftRotation) {
            return this.rotation(leftRotation);
        }

        public RootTransformsBuilder leftRotation(float x, float y, float z, boolean isDegrees) {
            return this.leftRotation(TransformationHelper.quatFromXYZ((float)x, (float)y, (float)z, (boolean)isDegrees));
        }

        public RootTransformsBuilder rightRotation(Quaternionf rightRotation) {
            this.rightRotation = (Quaternionf)Preconditions.checkNotNull((Object)rightRotation, (Object)"Rotation must not be null");
            return this;
        }

        public RootTransformsBuilder rightRotation(float x, float y, float z, boolean isDegrees) {
            return this.rightRotation(TransformationHelper.quatFromXYZ((float)x, (float)y, (float)z, (boolean)isDegrees));
        }

        public RootTransformsBuilder postRotation(Quaternionf postRotation) {
            return this.rightRotation(postRotation);
        }

        public RootTransformsBuilder postRotation(float x, float y, float z, boolean isDegrees) {
            return this.postRotation(TransformationHelper.quatFromXYZ((float)x, (float)y, (float)z, (boolean)isDegrees));
        }

        public RootTransformsBuilder scale(float scale) {
            return this.scale(new Vector3f(scale, scale, scale));
        }

        public RootTransformsBuilder scale(float xScale, float yScale, float zScale) {
            return this.scale(new Vector3f(xScale, yScale, zScale));
        }

        public RootTransformsBuilder scale(Vector3f scale) {
            this.scale = (Vector3f)Preconditions.checkNotNull((Object)scale, (Object)"Scale must not be null");
            return this;
        }

        public RootTransformsBuilder transform(class_4590 transformation) {
            Preconditions.checkNotNull((Object)transformation, (Object)"Transformation must not be null");
            this.translation = transformation.method_35865();
            this.leftRotation = transformation.method_22937();
            this.rightRotation = transformation.method_35867();
            this.scale = transformation.method_35866();
            return this;
        }

        public RootTransformsBuilder origin(Vector3f origin) {
            this.originVec = (Vector3f)Preconditions.checkNotNull((Object)origin, (Object)"Origin must not be null");
            this.origin = null;
            return this;
        }

        public RootTransformsBuilder origin(TransformationHelper.TransformOrigin origin) {
            this.origin = (TransformationHelper.TransformOrigin)Preconditions.checkNotNull((Object)origin, (Object)"Origin must not be null");
            this.originVec = null;
            return this;
        }

        public ModelBuilder<T> end() {
            return ModelBuilder.this;
        }

        public JsonObject toJson() {
            JsonObject transform = new JsonObject();
            if (!this.translation.equals(0.0f, 0.0f, 0.0f)) {
                transform.add("translation", (JsonElement)RootTransformsBuilder.writeVec3(this.translation));
            }
            if (!this.scale.equals((Object)ONE)) {
                transform.add("scale", (JsonElement)RootTransformsBuilder.writeVec3(this.scale));
            }
            if (!this.leftRotation.equals(0.0f, 0.0f, 0.0f, 1.0f)) {
                transform.add("rotation", (JsonElement)RootTransformsBuilder.writeQuaternion(this.leftRotation));
            }
            if (!this.rightRotation.equals(0.0f, 0.0f, 0.0f, 1.0f)) {
                transform.add("post_rotation", (JsonElement)RootTransformsBuilder.writeQuaternion(this.rightRotation));
            }
            if (this.origin != null) {
                transform.addProperty("origin", this.origin.method_15434());
            } else if (this.originVec != null && !this.originVec.equals(0.0f, 0.0f, 0.0f)) {
                transform.add("origin", (JsonElement)RootTransformsBuilder.writeVec3(this.originVec));
            }
            return transform;
        }

        private static JsonArray writeVec3(Vector3f vector) {
            JsonArray array = new JsonArray();
            array.add((Number)Float.valueOf(vector.x()));
            array.add((Number)Float.valueOf(vector.y()));
            array.add((Number)Float.valueOf(vector.z()));
            return array;
        }

        private static JsonArray writeQuaternion(Quaternionf quaternion) {
            JsonArray array = new JsonArray();
            array.add((Number)Float.valueOf(quaternion.x()));
            array.add((Number)Float.valueOf(quaternion.y()));
            array.add((Number)Float.valueOf(quaternion.z()));
            array.add((Number)Float.valueOf(quaternion.w()));
            return array;
        }
    }

    public class ElementBuilder {
        private Vector3f from = new Vector3f();
        private Vector3f to = new Vector3f(16.0f, 16.0f, 16.0f);
        private final Map<class_2350, ModelBuilder.ElementBuilder.FaceBuilder> faces = new LinkedHashMap<class_2350, ModelBuilder.ElementBuilder.FaceBuilder>();
        private ModelBuilder.ElementBuilder.RotationBuilder rotation;
        private boolean shade = true;
        private int color = -1;
        private int blockLight = 0;
        private int skyLight = 0;
        private boolean hasAmbientOcclusion = true;
        private boolean calculateNormals = false;

        private void validateCoordinate(float coord, char name) {
            Preconditions.checkArgument((!(coord < -16.0f) && !(coord > 32.0f) ? 1 : 0) != 0, (String)("Position " + name + " out of range, must be within [-16, 32]. Found: %d"), (Object)Float.valueOf(coord));
        }

        private void validatePosition(Vector3f pos) {
            this.validateCoordinate(pos.x(), 'x');
            this.validateCoordinate(pos.y(), 'y');
            this.validateCoordinate(pos.z(), 'z');
        }

        public ElementBuilder from(float x, float y, float z) {
            this.from = new Vector3f(x, y, z);
            this.validatePosition(this.from);
            return this;
        }

        public ElementBuilder to(float x, float y, float z) {
            this.to = new Vector3f(x, y, z);
            this.validatePosition(this.to);
            return this;
        }

        public ModelBuilder.ElementBuilder.FaceBuilder face(class_2350 dir) {
            Preconditions.checkNotNull((Object)dir, (Object)"Direction must not be null");
            return this.faces.computeIfAbsent(dir, x$0 -> new FaceBuilder((class_2350)x$0));
        }

        public ModelBuilder.ElementBuilder.RotationBuilder rotation() {
            if (this.rotation == null) {
                this.rotation = new RotationBuilder();
            }
            return this.rotation;
        }

        public ElementBuilder shade(boolean shade) {
            this.shade = shade;
            return this;
        }

        public ElementBuilder allFaces(BiConsumer<class_2350, ModelBuilder.ElementBuilder.FaceBuilder> action) {
            Arrays.stream(class_2350.values()).forEach(d -> action.accept((class_2350)d, (ModelBuilder.ElementBuilder.FaceBuilder)this.face((class_2350)d)));
            return this;
        }

        public ElementBuilder faces(BiConsumer<class_2350, ModelBuilder.ElementBuilder.FaceBuilder> action) {
            this.faces.entrySet().stream().forEach(e -> action.accept((class_2350)e.getKey(), (ModelBuilder.ElementBuilder.FaceBuilder)((FaceBuilder)e.getValue())));
            return this;
        }

        public ElementBuilder textureAll(String texture) {
            return this.allFaces(this.addTexture(texture));
        }

        public ElementBuilder texture(String texture) {
            return this.faces(this.addTexture(texture));
        }

        public ElementBuilder cube(String texture) {
            return this.allFaces(this.addTexture(texture).andThen((dir, f) -> f.cullface(dir)));
        }

        public ElementBuilder emissivity(int blockLight, int skyLight) {
            this.blockLight = blockLight;
            this.skyLight = skyLight;
            return this;
        }

        public ElementBuilder color(int color) {
            this.color = color;
            return this;
        }

        public ElementBuilder ao(boolean ao) {
            this.hasAmbientOcclusion = ao;
            return this;
        }

        public ElementBuilder calculateNormals(boolean calc) {
            this.calculateNormals = calc;
            return this;
        }

        private BiConsumer<class_2350, ModelBuilder.ElementBuilder.FaceBuilder> addTexture(String texture) {
            return ($, f) -> f.texture(texture);
        }

        class_785 build() {
            Map faces = this.faces.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> ((FaceBuilder)e.getValue()).build(), (k1, k2) -> {
                throw new IllegalArgumentException();
            }, LinkedHashMap::new));
            class_785 built = new class_785(this.from, this.to, faces, this.rotation == null ? null : this.rotation.build(), this.shade);
            setFaceData(built, new ForgeFaceData(this.color, this.blockLight, this.skyLight, this.hasAmbientOcclusion, this.calculateNormals));
            return built;
        }

        public T end() {
            return ModelBuilder.this.self();
        }

        public class FaceBuilder {
            private class_2350 cullface;
            private int tintindex = -1;
            private String texture = class_1047.method_4539().toString();
            private float[] uvs;
            private FaceRotation rotation = FaceRotation.ZERO;
            private int color = -1;
            private int blockLight = 0;
            private int skyLight = 0;
            private boolean hasAmbientOcclusion = true;
            private boolean calculateNormals = false;

            FaceBuilder(class_2350 dir) {
            }

            public ModelBuilder.ElementBuilder.FaceBuilder cullface(@Nullable class_2350 dir) {
                this.cullface = dir;
                return this;
            }

            public ModelBuilder.ElementBuilder.FaceBuilder tintindex(int index) {
                this.tintindex = index;
                return this;
            }

            public ModelBuilder.ElementBuilder.FaceBuilder texture(String texture) {
                Preconditions.checkNotNull((Object)texture, (Object)"Texture must not be null");
                this.texture = texture;
                return this;
            }

            public ModelBuilder.ElementBuilder.FaceBuilder uvs(float u1, float v1, float u2, float v2) {
                this.uvs = new float[]{u1, v1, u2, v2};
                return this;
            }

            public ModelBuilder.ElementBuilder.FaceBuilder rotation(FaceRotation rot) {
                Preconditions.checkNotNull((Object)((Object)rot), (Object)"Rotation must not be null");
                this.rotation = rot;
                return this;
            }

            public ModelBuilder.ElementBuilder.FaceBuilder emissivity(int blockLight, int skyLight) {
                this.blockLight = blockLight;
                this.skyLight = skyLight;
                return this;
            }

            public ModelBuilder.ElementBuilder.FaceBuilder color(int color) {
                this.color = color;
                return this;
            }

            public ModelBuilder.ElementBuilder.FaceBuilder ao(boolean ao) {
                this.hasAmbientOcclusion = ao;
                return this;
            }

            public ModelBuilder.ElementBuilder.FaceBuilder calculateNormals(boolean calc) {
                this.calculateNormals = calc;
                return this;
            }

            class_783 build() {
                if (this.texture == null) {
                    throw new IllegalStateException("A model face must have a texture");
                }
                class_783 built = new class_783(this.cullface, this.tintindex, this.texture, new class_787(this.uvs, this.rotation.rotation));
                setFaceData(built, new ForgeFaceData(this.color, this.blockLight, this.skyLight, this.hasAmbientOcclusion, this.calculateNormals));
                return built;
            }

            public ElementBuilder end() {
                return ElementBuilder.this;
            }
                    // region forge1211gen2 net/minecraftforge/client/model/generators/ModelBuilder$ElementBuilder$FaceBuilder
            public net.minecraftforge.client.model.generators.ModelBuilder.ElementBuilder.FaceBuilder data(net.minecraftforge.client.model.ForgeFaceData a0) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.generators.ModelBuilder.ElementBuilder.FaceBuilder#data(Lnet/minecraftforge/client/model/ForgeFaceData;)Lnet/minecraftforge/client/model/generators/ModelBuilder$ElementBuilder$FaceBuilder;");
            }
            // endregion forge1211gen2
        }

        public class RotationBuilder {
            private Vector3f origin;
            private class_2350.class_2351 axis;
            private float angle;
            private boolean rescale;

            public ModelBuilder.ElementBuilder.RotationBuilder origin(float x, float y, float z) {
                this.origin = new Vector3f(x, y, z);
                return this;
            }

            public ModelBuilder.ElementBuilder.RotationBuilder axis(class_2350.class_2351 axis) {
                Preconditions.checkNotNull((Object)axis, (Object)"Axis must not be null");
                this.axis = axis;
                return this;
            }

            public ModelBuilder.ElementBuilder.RotationBuilder angle(float angle) {
                Preconditions.checkArgument((angle == 0.0f || class_3532.method_15379((float)angle) == 22.5f || class_3532.method_15379((float)angle) == 45.0f ? 1 : 0) != 0, (String)"Invalid rotation %f found, only -45/-22.5/0/22.5/45 allowed", (Object)Float.valueOf(angle));
                this.angle = angle;
                return this;
            }

            public ModelBuilder.ElementBuilder.RotationBuilder rescale(boolean rescale) {
                this.rescale = rescale;
                return this;
            }

            class_789 build() {
                return new class_789(this.origin, this.axis, this.angle, this.rescale);
            }

            public ElementBuilder end() {
                return ElementBuilder.this;
            }
        }
            // region forge1211gen2 net/minecraftforge/client/model/generators/ModelBuilder$ElementBuilder
        public net.minecraftforge.client.model.generators.ModelBuilder.ElementBuilder data(net.minecraftforge.client.model.ForgeFaceData a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.generators.ModelBuilder.ElementBuilder#data(Lnet/minecraftforge/client/model/ForgeFaceData;)Lnet/minecraftforge/client/model/generators/ModelBuilder$ElementBuilder;");
        }
        // endregion forge1211gen2
    }

    public static enum FaceRotation {
        ZERO(0),
        CLOCKWISE_90(90),
        UPSIDE_DOWN(180),
        COUNTERCLOCKWISE_90(270);

        final int rotation;

        private FaceRotation(int rotation) {
            this.rotation = rotation;
        }
    }

    private static ForgeFaceData getFaceData(Object element) {
        try {
            return (ForgeFaceData) element.getClass().getMethod("getFaceData").invoke(element);
        } catch (ReflectiveOperationException e) {
            return ForgeFaceData.DEFAULT;
        }
    }

    private static void setFaceData(Object element, ForgeFaceData data) {
        try {
            element.getClass().getMethod("setFaceData", ForgeFaceData.class).invoke(element, data);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("BlockElement 缺少 Forge 的 setFaceData 方法", e);
        }
    }
}

