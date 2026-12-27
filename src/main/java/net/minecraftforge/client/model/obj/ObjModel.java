package net.minecraftforge.client.model.obj;

import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.common.collect.Sets;
import net.minecraft.class_4590;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import joptsimple.internal.Strings;
import net.minecraft.class_765;
import net.minecraft.class_777;
import net.minecraft.class_1058;
import net.minecraft.class_4730;
import net.minecraft.class_7775;
import net.minecraft.class_3665;
import net.minecraft.class_1100;
import net.minecraft.class_2350;
import net.minecraft.class_2960;
import net.minecraft.class_3532;
import net.minecraft.class_241;
import net.minecraftforge.client.model.IModelBuilder;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.SimpleUnbakedGeometry;
import net.minecraftforge.client.model.geometry.UnbakedGeometryHelper;
import net.minecraftforge.client.model.obj.ObjLoader;
import net.minecraftforge.client.model.obj.ObjMaterialLibrary;
import net.minecraftforge.client.model.obj.ObjTokenizer;
import net.minecraftforge.client.model.pipeline.QuadBakingVertexConsumer;
import net.minecraftforge.client.model.renderable.CompositeRenderable;
import net.minecraftforge.client.textures.UnitTextureAtlasSprite;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

public class ObjModel
extends SimpleUnbakedGeometry {
    private static final Vector4f COLOR_WHITE = new Vector4f(1.0f, 1.0f, 1.0f, 1.0f);
    private static final class_241[] DEFAULT_COORDS = new class_241[]{new class_241(0.0f, 0.0f), new class_241(0.0f, 1.0f), new class_241(1.0f, 1.0f), new class_241(1.0f, 0.0f)};
    private final Map<String, ModelGroup> parts = Maps.newLinkedHashMap();
    private final Set<String> rootComponentNames = Collections.unmodifiableSet(this.parts.keySet());
    private Set<String> allComponentNames;
    private final List<Vector3f> positions = Lists.newArrayList();
    private final List<class_241> texCoords = Lists.newArrayList();
    private final List<Vector3f> normals = Lists.newArrayList();
    private final List<Vector4f> colors = Lists.newArrayList();
    public final boolean automaticCulling;
    public final boolean shadeQuads;
    public final boolean flipV;
    public final boolean emissiveAmbient;
    @Nullable
    public final String mtlOverride;
    public final class_2960 modelLocation;

    private ObjModel(ModelSettings settings) {
        this.modelLocation = settings.modelLocation;
        this.automaticCulling = settings.automaticCulling;
        this.shadeQuads = settings.shadeQuads;
        this.flipV = settings.flipV;
        this.emissiveAmbient = settings.emissiveAmbient;
        this.mtlOverride = settings.mtlOverride;
    }

    public static ObjModel parse(ObjTokenizer tokenizer, ModelSettings settings) throws IOException {
        String[] line;
        class_2960 modelLocation = settings.modelLocation;
        String materialLibraryOverrideLocation = settings.mtlOverride;
        ObjModel model = new ObjModel(settings);
        String modelDomain = modelLocation.method_12836();
        String modelPath = modelLocation.method_12832();
        int lastSlash = modelPath.lastIndexOf(47);
        modelPath = lastSlash >= 0 ? modelPath.substring(0, lastSlash + 1) : "";
        ObjMaterialLibrary mtllib = ObjMaterialLibrary.EMPTY;
        ObjMaterialLibrary.Material currentMat = null;
        String currentSmoothingGroup = null;
        ModelObject currentGroup = null;
        ModelObject currentObject = null;
        ModelMesh currentMesh = null;
        boolean objAboveGroup = false;
        if (materialLibraryOverrideLocation != null) {
            String lib = materialLibraryOverrideLocation;
            mtllib = lib.contains(":") ? ObjLoader.INSTANCE.loadMaterialLibrary(new class_2960(lib)) : ObjLoader.INSTANCE.loadMaterialLibrary(new class_2960(modelDomain, modelPath + lib));
        }
        while ((line = tokenizer.readAndSplitLine(true)) != null) {
            switch (line[0]) {
                case "mtllib": {
                    if (materialLibraryOverrideLocation != null) break;
                    String lib = line[1];
                    if (lib.contains(":")) {
                        mtllib = ObjLoader.INSTANCE.loadMaterialLibrary(new class_2960(lib));
                        break;
                    }
                    mtllib = ObjLoader.INSTANCE.loadMaterialLibrary(new class_2960(modelDomain, modelPath + lib));
                    break;
                }
                case "usemtl": {
                    String mat = Strings.join((String[])Arrays.copyOfRange(line, 1, line.length), (String)" ");
                    ObjMaterialLibrary.Material newMat = mtllib.getMaterial(mat);
                    if (Objects.equals(newMat, currentMat)) break;
                    currentMat = newMat;
                    if (currentMesh != null && currentMesh.mat == null && currentMesh.faces.size() == 0) {
                        currentMesh.mat = currentMat;
                        break;
                    }
                    currentMesh = null;
                    break;
                }
                case "v": {
                    model.positions.add(ObjModel.parseVector4To3(line));
                    break;
                }
                case "vt": {
                    model.texCoords.add(ObjModel.parseVector2(line));
                    break;
                }
                case "vn": {
                    model.normals.add(ObjModel.parseVector3(line));
                    break;
                }
                case "vc": {
                    model.colors.add(ObjModel.parseVector4(line));
                    break;
                }
                case "f": {
                    if (currentMesh == null) {
                        ObjModel objModel = model;
                        Objects.requireNonNull(objModel);
                        currentMesh = objModel.new ModelMesh(currentMat, currentSmoothingGroup);
                        if (currentObject != null) {
                            currentObject.meshes.add(currentMesh);
                        } else {
                            if (currentGroup == null) {
                                ObjModel objModel2 = model;
                                Objects.requireNonNull(objModel2);
                                currentGroup = objModel2.new ModelGroup("");
                                model.parts.put("", (ModelGroup)currentGroup);
                            }
                            ((ModelGroup)currentGroup).meshes.add(currentMesh);
                        }
                    }
                    int[][] vertices = new int[line.length - 1][];
                    for (int i = 0; i < vertices.length; ++i) {
                        String vertexData = line[i + 1];
                        String[] vertexParts = vertexData.split("/");
                        int[] vertex = Arrays.stream(vertexParts).mapToInt(num -> Strings.isNullOrEmpty((String)num) ? 0 : Integer.parseInt(num)).toArray();
                        vertex[0] = vertex[0] < 0 ? model.positions.size() + vertex[0] : vertex[0] - 1;
                        if (vertex.length > 1) {
                            vertex[1] = vertex[1] < 0 ? model.texCoords.size() + vertex[1] : vertex[1] - 1;
                            if (vertex.length > 2) {
                                vertex[2] = vertex[2] < 0 ? model.normals.size() + vertex[2] : vertex[2] - 1;
                                if (vertex.length > 3) {
                                    vertex[3] = vertex[3] < 0 ? model.colors.size() + vertex[3] : vertex[3] - 1;
                                }
                            }
                        }
                        vertices[i] = vertex;
                    }
                    currentMesh.faces.add(vertices);
                    break;
                }
                case "s": {
                    String smoothingGroup;
                    String string = smoothingGroup = "off".equals(line[1]) ? null : line[1];
                    if (Objects.equals(currentSmoothingGroup, smoothingGroup)) break;
                    currentSmoothingGroup = smoothingGroup;
                    if (currentMesh != null && currentMesh.smoothingGroup == null && currentMesh.faces.size() == 0) {
                        currentMesh.smoothingGroup = currentSmoothingGroup;
                        break;
                    }
                    currentMesh = null;
                    break;
                }
                case "g": {
                    String name = line[1];
                    if (objAboveGroup) {
                        ObjModel objModel = model;
                        Objects.requireNonNull(objModel);
                        currentObject = objModel.new ModelObject(currentGroup.name() + "/" + name);
                        ((ModelGroup)currentGroup).parts.put(name, currentObject);
                    } else {
                        ObjModel objModel = model;
                        Objects.requireNonNull(objModel);
                        currentGroup = objModel.new ModelGroup(name);
                        model.parts.put(name, (ModelGroup)currentGroup);
                        currentObject = null;
                    }
                    currentMesh = null;
                    break;
                }
                case "o": {
                    String name = line[1];
                    if (objAboveGroup || currentGroup == null) {
                        objAboveGroup = true;
                        ObjModel objModel = model;
                        Objects.requireNonNull(objModel);
                        currentGroup = objModel.new ModelGroup(name);
                        model.parts.put(name, (ModelGroup)currentGroup);
                        currentObject = null;
                    } else {
                        ObjModel objModel = model;
                        Objects.requireNonNull(objModel);
                        currentObject = objModel.new ModelObject(currentGroup.name() + "/" + name);
                        ((ModelGroup)currentGroup).parts.put(name, currentObject);
                    }
                    currentMesh = null;
                    break;
                }
            }
        }
        return model;
    }

    private static Vector3f parseVector4To3(String[] line) {
        Vector4f vec4 = ObjModel.parseVector4(line);
        return new Vector3f(vec4.x() / vec4.w(), vec4.y() / vec4.w(), vec4.z() / vec4.w());
    }

    private static class_241 parseVector2(String[] line) {
        return switch (line.length) {
            case 1 -> new class_241(0.0f, 0.0f);
            case 2 -> new class_241(Float.parseFloat(line[1]), 0.0f);
            default -> new class_241(Float.parseFloat(line[1]), Float.parseFloat(line[2]));
        };
    }

    private static Vector3f parseVector3(String[] line) {
        return switch (line.length) {
            case 1 -> new Vector3f();
            case 2 -> new Vector3f(Float.parseFloat(line[1]), 0.0f, 0.0f);
            case 3 -> new Vector3f(Float.parseFloat(line[1]), Float.parseFloat(line[2]), 0.0f);
            default -> new Vector3f(Float.parseFloat(line[1]), Float.parseFloat(line[2]), Float.parseFloat(line[3]));
        };
    }

    static Vector4f parseVector4(String[] line) {
        return switch (line.length) {
            case 1 -> new Vector4f();
            case 2 -> new Vector4f(Float.parseFloat(line[1]), 0.0f, 0.0f, 1.0f);
            case 3 -> new Vector4f(Float.parseFloat(line[1]), Float.parseFloat(line[2]), 0.0f, 1.0f);
            case 4 -> new Vector4f(Float.parseFloat(line[1]), Float.parseFloat(line[2]), Float.parseFloat(line[3]), 1.0f);
            default -> new Vector4f(Float.parseFloat(line[1]), Float.parseFloat(line[2]), Float.parseFloat(line[3]), Float.parseFloat(line[4]));
        };
    }

    @Override
    protected void addQuads(IGeometryBakingContext owner, IModelBuilder<?> modelBuilder, class_7775 baker, Function<class_4730, class_1058> spriteGetter, class_3665 modelTransform, class_2960 modelLocation) {
        this.parts.values().stream().filter(part -> owner.isComponentVisible(part.name(), true)).forEach(part -> part.addQuads(owner, modelBuilder, baker, spriteGetter, modelTransform, modelLocation));
    }

    public Set<String> getRootComponentNames() {
        return this.rootComponentNames;
    }

    @Override
    public Set<String> getConfigurableComponentNames() {
        if (this.allComponentNames != null) {
            return this.allComponentNames;
        }
        HashSet<String> names = new HashSet<String>();
        for (ModelGroup group : this.parts.values()) {
            group.addNamesRecursively(names);
        }
        this.allComponentNames = Collections.unmodifiableSet(names);
        return this.allComponentNames;
    }

    private Pair<class_777, class_2350> makeQuad(int[][] indices, int tintIndex, Vector4f colorTint, Vector4f ambientColor, class_1058 texture, class_4590 transform) {
        boolean needsNormalRecalculation = false;
        for (int[] ints : indices) {
            needsNormalRecalculation |= ints.length < 3;
        }
        Vector3f faceNormal = new Vector3f();
        if (needsNormalRecalculation) {
            Vector3f a = this.positions.get(indices[0][0]);
            Vector3f ab = this.positions.get(indices[1][0]);
            Vector3f ac = this.positions.get(indices[2][0]);
            Vector3f abs = new Vector3f((Vector3fc)ab);
            abs.sub((Vector3fc)a);
            Vector3f acs = new Vector3f((Vector3fc)ac);
            acs.sub((Vector3fc)a);
            abs.cross((Vector3fc)acs);
            abs.normalize();
            faceNormal = abs;
        }
        QuadBakingVertexConsumer.Buffered quadBaker = new QuadBakingVertexConsumer.Buffered();
        quadBaker.setSprite(texture);
        quadBaker.setTintIndex(tintIndex);
        int uv2 = 0;
        if (this.emissiveAmbient) {
            int fakeLight = (int)((ambientColor.x() + ambientColor.y() + ambientColor.z()) * 15.0f / 3.0f);
            uv2 = class_765.method_23687((int)fakeLight, (int)fakeLight);
            quadBaker.setShade(fakeLight == 0 && this.shadeQuads);
        } else {
            quadBaker.setShade(this.shadeQuads);
        }
        boolean hasTransform = !((net.minecraftforge.common.extensions.IForgeTransformation) (Object) transform).isIdentity();
        class_4590 transformation = hasTransform ? ((net.minecraftforge.common.extensions.IForgeTransformation) (Object) transform).blockCenterToCorner() : transform;
        Vector4f[] pos = new Vector4f[4];
        Vector3f[] norm = new Vector3f[4];
        for (int i = 0; i < 4; ++i) {
            Vector4f color;
            Vector3f norm0;
            int[] index = indices[Math.min(i, indices.length - 1)];
            Vector4f position = new Vector4f((Vector3fc)this.positions.get(index[0]), 1.0f);
            class_241 texCoord = index.length >= 2 && this.texCoords.size() > 0 ? this.texCoords.get(index[1]) : DEFAULT_COORDS[i];
            Vector3f normal = norm0 = !needsNormalRecalculation && index.length >= 3 && this.normals.size() > 0 ? this.normals.get(index[2]) : faceNormal;
            Vector4f vector4f = color = index.length >= 4 && this.colors.size() > 0 ? this.colors.get(index[3]) : COLOR_WHITE;
            if (hasTransform) {
                normal = new Vector3f((Vector3fc)norm0);
                ((net.minecraftforge.common.extensions.IForgeTransformation) (Object) transformation).transformPosition(position);
                ((net.minecraftforge.common.extensions.IForgeTransformation) (Object) transformation).transformNormal(normal);
            }
            Vector4f tintedColor = new Vector4f(color.x() * colorTint.x(), color.y() * colorTint.y(), color.z() * colorTint.z(), color.w() * colorTint.w());
            quadBaker.method_22912(position.x(), position.y(), position.z());
            quadBaker.method_22915(tintedColor.x(), tintedColor.y(), tintedColor.z(), tintedColor.w());
            quadBaker.method_22913(texture.method_4580((double)(texCoord.field_1343 * 16.0f)), texture.method_4570((double)((this.flipV ? 1.0f - texCoord.field_1342 : texCoord.field_1342) * 16.0f)));
            quadBaker.method_22916(uv2);
            quadBaker.method_22914(normal.x(), normal.y(), normal.z());
            if (i == 0) {
                quadBaker.setDirection(class_2350.method_10147((float)normal.x(), (float)normal.y(), (float)normal.z()));
            }
            quadBaker.method_1344();
            pos[i] = position;
            norm[i] = normal;
        }
        class_2350 cull = null;
        if (this.automaticCulling) {
            if (class_3532.method_15347((float)pos[0].x(), (float)0.0f) && class_3532.method_15347((float)pos[1].x(), (float)0.0f) && class_3532.method_15347((float)pos[2].x(), (float)0.0f) && class_3532.method_15347((float)pos[3].x(), (float)0.0f) && norm[0].x() < 0.0f) {
                cull = class_2350.field_11039;
            } else if (class_3532.method_15347((float)pos[0].x(), (float)1.0f) && class_3532.method_15347((float)pos[1].x(), (float)1.0f) && class_3532.method_15347((float)pos[2].x(), (float)1.0f) && class_3532.method_15347((float)pos[3].x(), (float)1.0f) && norm[0].x() > 0.0f) {
                cull = class_2350.field_11034;
            } else if (class_3532.method_15347((float)pos[0].z(), (float)0.0f) && class_3532.method_15347((float)pos[1].z(), (float)0.0f) && class_3532.method_15347((float)pos[2].z(), (float)0.0f) && class_3532.method_15347((float)pos[3].z(), (float)0.0f) && norm[0].z() < 0.0f) {
                cull = class_2350.field_11043;
            } else if (class_3532.method_15347((float)pos[0].z(), (float)1.0f) && class_3532.method_15347((float)pos[1].z(), (float)1.0f) && class_3532.method_15347((float)pos[2].z(), (float)1.0f) && class_3532.method_15347((float)pos[3].z(), (float)1.0f) && norm[0].z() > 0.0f) {
                cull = class_2350.field_11035;
            } else if (class_3532.method_15347((float)pos[0].y(), (float)0.0f) && class_3532.method_15347((float)pos[1].y(), (float)0.0f) && class_3532.method_15347((float)pos[2].y(), (float)0.0f) && class_3532.method_15347((float)pos[3].y(), (float)0.0f) && norm[0].y() < 0.0f) {
                cull = class_2350.field_11033;
            } else if (class_3532.method_15347((float)pos[0].y(), (float)1.0f) && class_3532.method_15347((float)pos[1].y(), (float)1.0f) && class_3532.method_15347((float)pos[2].y(), (float)1.0f) && class_3532.method_15347((float)pos[3].y(), (float)1.0f) && norm[0].y() > 0.0f) {
                cull = class_2350.field_11036;
            }
        }
        return Pair.of((Object)quadBaker.getQuad(), cull);
    }

    public CompositeRenderable bakeRenderable(IGeometryBakingContext configuration) {
        CompositeRenderable.Builder builder = CompositeRenderable.builder();
        for (Map.Entry<String, ModelGroup> entry : this.parts.entrySet()) {
            String name = entry.getKey();
            ModelGroup part = entry.getValue();
            part.bake(builder.child(name), configuration);
        }
        return builder.get();
    }

    public record ModelSettings(@NotNull class_2960 modelLocation, boolean automaticCulling, boolean shadeQuads, boolean flipV, boolean emissiveAmbient, @Nullable String mtlOverride) {
    }

    private class ModelMesh {
        @Nullable
        public ObjMaterialLibrary.Material mat;
        @Nullable
        public String smoothingGroup;
        public final List<int[][]> faces = Lists.newArrayList();

        public ModelMesh(@Nullable ObjMaterialLibrary.Material currentMat, String currentSmoothingGroup) {
            this.mat = currentMat;
            this.smoothingGroup = currentSmoothingGroup;
        }

        public void addQuads(IGeometryBakingContext owner, IModelBuilder<?> modelBuilder, Function<class_4730, class_1058> spriteGetter, class_3665 modelTransform) {
            if (this.mat == null) {
                return;
            }
            class_1058 texture = spriteGetter.apply(UnbakedGeometryHelper.resolveDirtyMaterial(this.mat.diffuseColorMap, owner));
            int tintIndex = this.mat.diffuseTintIndex;
            Vector4f colorTint = this.mat.diffuseColor;
            class_4590 rootTransform = owner.getRootTransform();
            class_4590 transform = ((net.minecraftforge.common.extensions.IForgeTransformation) (Object) rootTransform).isIdentity() ? modelTransform.method_3509() : modelTransform.method_3509().method_22933(rootTransform);
            for (int[][] face : this.faces) {
                Pair<class_777, class_2350> quad = ObjModel.this.makeQuad(face, tintIndex, colorTint, this.mat.ambientColor, texture, transform);
                if (quad.getRight() == null) {
                    modelBuilder.addUnculledFace((class_777)quad.getLeft());
                    continue;
                }
                modelBuilder.addCulledFace((class_2350)quad.getRight(), (class_777)quad.getLeft());
            }
        }

        public void bake(CompositeRenderable.PartBuilder<?> builder, IGeometryBakingContext configuration) {
            ObjMaterialLibrary.Material mat = this.mat;
            if (mat == null) {
                return;
            }
            int tintIndex = mat.diffuseTintIndex;
            Vector4f colorTint = mat.diffuseColor;
            ArrayList<class_777> quads = new ArrayList<class_777>();
            for (int[][] face : this.faces) {
                Pair<class_777, class_2350> pair = ObjModel.this.makeQuad(face, tintIndex, colorTint, mat.ambientColor, UnitTextureAtlasSprite.INSTANCE, class_4590.method_22931());
                quads.add((class_777)pair.getLeft());
            }
            class_2960 textureLocation = UnbakedGeometryHelper.resolveDirtyMaterial(mat.diffuseColorMap, configuration).method_24147();
            class_2960 texturePath = new class_2960(textureLocation.method_12836(), "textures/" + textureLocation.method_12832() + ".png");
            builder.addMesh(texturePath, quads);
        }
    }

    public class ModelObject {
        public final String name;
        List<ModelMesh> meshes = Lists.newArrayList();

        ModelObject(String name) {
            this.name = name;
        }

        public String name() {
            return this.name;
        }

        public void addQuads(IGeometryBakingContext owner, IModelBuilder<?> modelBuilder, class_7775 baker, Function<class_4730, class_1058> spriteGetter, class_3665 modelTransform, class_2960 modelLocation) {
            for (ModelMesh mesh : this.meshes) {
                mesh.addQuads(owner, modelBuilder, spriteGetter, modelTransform);
            }
        }

        public void bake(CompositeRenderable.PartBuilder<?> builder, IGeometryBakingContext configuration) {
            for (ModelMesh mesh : this.meshes) {
                mesh.bake(builder, configuration);
            }
        }

        public Collection<class_4730> getTextures(IGeometryBakingContext owner, Function<class_2960, class_1100> modelGetter, Set<com.mojang.datafixers.util.Pair<String, String>> missingTextureErrors) {
            return this.meshes.stream().flatMap(mesh -> mesh.mat != null ? Stream.of(UnbakedGeometryHelper.resolveDirtyMaterial(mesh.mat.diffuseColorMap, owner)) : Stream.of(new class_4730[0])).collect(Collectors.toSet());
        }

        protected void addNamesRecursively(Set<String> names) {
            names.add(this.name());
        }
    }

    public class ModelGroup
    extends ModelObject {
        final Map<String, ModelObject> parts;

        ModelGroup(String name) {
            super(name);
            this.parts = Maps.newLinkedHashMap();
        }

        @Override
        public void addQuads(IGeometryBakingContext owner, IModelBuilder<?> modelBuilder, class_7775 baker, Function<class_4730, class_1058> spriteGetter, class_3665 modelTransform, class_2960 modelLocation) {
            super.addQuads(owner, modelBuilder, baker, spriteGetter, modelTransform, modelLocation);
            this.parts.values().stream().filter(part -> owner.isComponentVisible(part.name(), true)).forEach(part -> part.addQuads(owner, modelBuilder, baker, spriteGetter, modelTransform, modelLocation));
        }

        @Override
        public void bake(CompositeRenderable.PartBuilder<?> builder, IGeometryBakingContext configuration) {
            super.bake(builder, configuration);
            for (Map.Entry<String, ModelObject> entry : this.parts.entrySet()) {
                String name = entry.getKey();
                ModelObject part = entry.getValue();
                part.bake(builder.child(name), configuration);
            }
        }

        @Override
        public Collection<class_4730> getTextures(IGeometryBakingContext owner, Function<class_2960, class_1100> modelGetter, Set<com.mojang.datafixers.util.Pair<String, String>> missingTextureErrors) {
            HashSet combined = Sets.newHashSet();
            combined.addAll(super.getTextures(owner, modelGetter, missingTextureErrors));
            for (ModelObject part : this.parts.values()) {
                combined.addAll(part.getTextures(owner, modelGetter, missingTextureErrors));
            }
            return combined;
        }

        @Override
        protected void addNamesRecursively(Set<String> names) {
            super.addNamesRecursively(names);
            for (ModelObject object : this.parts.values()) {
                object.addNamesRecursively(names);
            }
        }
    }
}
