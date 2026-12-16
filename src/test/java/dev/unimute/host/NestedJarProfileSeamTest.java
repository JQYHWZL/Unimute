package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import dev.unimute.convert.NestedModules;
import dev.unimute.convert.TargetProjection;
import dev.unimute.ir.UmIr;
import dev.unimute.preflight.host.HostMemberProjection;
import dev.unimute.preflight.host.HostNameMappings;
import dev.unimute.preflight.host.MappingProfile;
import dev.unimute.testsupport.ModJarBuilder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 内嵌 jar 取的是**外层那一个档**：档案与投影表由装配点递下去，内嵌层不许自己再取一份。
 *
 * <p>来由：{@code LoaderPipeline} 此前用无参入口 {@code NestedModules.collect(Path)} 展开内嵌层，
 * 那个入口按 {@code MappingProfile.minecraft1201()} 从头取一份档案、投影表按属性来源现取（通常为空）。
 * 于是同一次运行里外层按装配点的档、内嵌按另一个档——日志上看不出来，只有内嵌件的注入目标落在一套
 * 宿主索引里不存在的名字上，症状是「这个类在宿主里没有」，而真相是我们把两类制品按两版换了名字。
 *
 * <p>两条用例各说一件事：①产品路径（{@code LoaderPipeline#convert}）下外层与内嵌取到同一个档；
 * ②外层换档时内嵌跟着换——这一条走的是同一条接缝（{@code NestedModules.collect(Path, MappingProfile)}），
 * 装配点把 {@code --version} 递进来之后，换的正是这一个参数。
 */
class NestedJarProfileSeamTest {

    /** 一个不在随仓映射表里的官方名：否则 {@code ClassNamespaceProjection} 会替我们换掉，两条来源分不开。 */
    private static final String MOJMAP_TARGET = "net.minecraft.test.ProbeScreen";

    /** 同一目标的运行期写法（由本用例自带的映射表给出，不依赖随仓那张表里有没有这一行）。 */
    private static final String INTERMEDIARY_TARGET = "net.minecraft.class_9001";

    @Test
    void innerModuleConvertsWithTheSameProfileTheOuterUsed(@TempDir Path directory) throws Exception {
        Path inner = fabricArtifact(
                directory.resolve("inner"),
                "inner-mod",
                "com/example/inner/Inner",
                "com.example.inner.mixin",
                "InnerMixin",
                null);
        Path outer = outerWithNested(directory, inner);

        LoaderPipeline pipeline = new LoaderPipeline()
                .useTargetProjection(TargetProjection.of(projectionTable(directory), MappingProfile.minecraft1201()));
        LoaderPipeline.Stage stage = pipeline.convert(List.of(outer));
        LoaderPipeline.Stage.Converted converted =
                assertInstanceOf(LoaderPipeline.Stage.Converted.class, stage, () -> "该制品必须转换成功：" + stage);

        List<String> outerTargets = targetsOf(converted, "outer-mod");
        List<String> innerTargets = targetsOf(converted, "inner-mod");
        String readout = "nested-profile-seam outer-targets=" + outerTargets + " inner-targets=" + innerTargets;
        System.out.println(readout);

        // 断言的是**读数行本身**与期望原文逐字相等：CI 绿即这两行原文成立，不是「测试过了」的转述。
        assertEquals(
                "nested-profile-seam outer-targets=[net.minecraft.class_9001]"
                        + " inner-targets=[net.minecraft.class_9001]",
                readout,
                "外层与内嵌两行档标识必须逐字一致（左为期望原文，右为本次读数）："
                        + "两个不同的档在一次运行里并存，正是「一半按这版、一半按 1.20.1」");
    }

    @Test
    void innerModuleFollowsWhicheverProfileTheOuterDeclares(@TempDir Path directory) throws Exception {
        Path inner = fabricArtifact(
                directory.resolve("inner"),
                "inner-mod",
                "com/example/inner/Inner",
                "com.example.inner.mixin",
                "InnerMixin",
                refmap());
        Path outer = outerWithNested(directory, inner);

        List<String> onTarget = nestedTargets(NestedModules.collect(outer, MappingProfile.minecraft1201()));
        List<String> onDeobfuscatedLine = nestedTargets(
                NestedModules.collect(outer, MappingProfile.deobfuscatedPlaceholder("26.4-snapshot", "26.4")));

        String onIntermediary = "nested-profile-seam profile=1.20.1 inner-targets=" + onTarget;
        String onDeobfuscated = "nested-profile-seam profile=26.4-snapshot inner-targets=" + onDeobfuscatedLine;
        System.out.println(onIntermediary);
        System.out.println(onDeobfuscated);

        assertEquals(
                "nested-profile-seam profile=1.20.1 inner-targets=[net.minecraft.class_9001]",
                onIntermediary,
                "运行期命名空间是 intermediary 的档案取 refmap 的 named:intermediary 那张表（左期望、右读数）");
        assertEquals(
                "nested-profile-seam profile=26.4-snapshot inner-targets=[net.minecraft.test.ProbeScreen]",
                onDeobfuscated,
                "同一件制品换到去混淆档案（运行期是官方名）必须取 named:mojmap 那张表——不跟着换就说明内嵌层用的是自己那一份档");
    }

    // ---------------------------------------------------------------- 断言取数

    private static List<String> targetsOf(LoaderPipeline.Stage.Converted converted, String modId) {
        return converted.mods().stream()
                .filter(mod -> mod.mod().id().equals(modId))
                .findFirst()
                .map(NestedJarProfileSeamTest::targetsOf)
                .orElseThrow(() -> new AssertionError("转换结果里没有模组 " + modId + "，实际 "
                        + converted.mods().stream().map(mod -> mod.mod().id()).toList()));
    }

    private static List<String> targetsOf(UmIr.Mod mod) {
        return mod.mixins().stream()
                .flatMap(config -> config.mixins().stream())
                .flatMap(mixin -> mixin.injectionTargets().stream())
                .map(UmIr.InjectionTarget::targetClass)
                .distinct()
                .toList();
    }

    private static List<String> nestedTargets(NestedModules.Result result) {
        NestedModules.Result.Collected collected =
                assertInstanceOf(NestedModules.Result.Collected.class, result, () -> "制品应当展开成功：" + result);
        return collected.entries().stream()
                .filter(NestedModules.Entry::nested)
                .flatMap(entry -> targetsOf(entry.ir()).stream())
                .distinct()
                .toList();
    }

    // ---------------------------------------------------------------- 制品构造

    /** 外层：自己的 mixin 打同一个目标，外加一层内嵌制品。 */
    private static Path outerWithNested(Path directory, Path inner) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", descriptor("outer-mod", "com/example/outer/Outer", "outer.mixins.json"));
        entries.put("outer.mixins.json", mixinConfig("com.example.outer.mixin", "OuterMixin", null));
        entries.put("com/example/outer/Outer.class", entrypointClass("com/example/outer/Outer"));
        entries.put(
                "com/example/outer/mixin/OuterMixin.class",
                mixinClass("com/example/outer/mixin/OuterMixin", MOJMAP_TARGET));
        entries.put("META-INF/jars/inner.jar", Files.readAllBytes(inner));
        return ModJarBuilder.write(Files.createDirectories(directory.resolve("outer")), "outer.jar", entries);
    }

    /** 一件最小的 Fabric 制品：描述符 + 入口点类 + 一条打 {@link #MOJMAP_TARGET} 的 mixin。 */
    private static Path fabricArtifact(
            Path directory,
            String modId,
            String entrypointClass,
            String mixinPackage,
            String mixinSimpleName,
            byte[] refmap) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", descriptor(modId, entrypointClass, modId.replace('-', '_') + ".mixins.json"));
        entries.put(
                modId.replace('-', '_') + ".mixins.json",
                mixinConfig(mixinPackage, mixinSimpleName, refmap == null ? null : modId.replace('-', '_') + ".refmap.json"));
        entries.put(entrypointClass + ".class", entrypointClass(entrypointClass));
        entries.put(
                mixinPackage.replace('.', '/') + "/" + mixinSimpleName + ".class",
                mixinClass(mixinPackage.replace('.', '/') + "/" + mixinSimpleName, MOJMAP_TARGET));
        if (refmap != null) {
            entries.put(modId.replace('-', '_') + ".refmap.json", refmap);
        }
        return ModJarBuilder.write(Files.createDirectories(directory), "inner.jar", entries);
    }

    private static byte[] descriptor(String modId, String entrypointClass, String mixinsConfig) {
        return """
                {
                  "schemaVersion": 1,
                  "id": "%s",
                  "version": "1.0.0",
                  "entrypoints": { "main": ["%s"] },
                  "mixins": ["%s"]
                }
                """
                .formatted(modId, entrypointClass.replace('/', '.'), mixinsConfig)
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] mixinConfig(String packageName, String mixinSimpleName, String refmap) {
        String declaration = refmap == null ? "" : "\"refmap\": \"" + refmap + "\",\n";
        return """
                {
                  %s  "required": true,
                  "package": "%s",
                  "compatibilityLevel": "JAVA_17",
                  "mixins": ["%s"]
                }
                """
                .formatted(declaration, packageName, mixinSimpleName)
                .getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 两张表都写：运行期是 intermediary 的档案取 {@code named:intermediary}，去混淆档案取 {@code named:mojmap}。
     *
     * <p>键是官方名、值是运行期名——refmap 的类级条目就是这一个方向。
     */
    private static byte[] refmap() {
        String mixinClass = "com.example.inner.mixin.InnerMixin";
        return """
                {
                  "mappings": {
                    "%s": {
                      "%s": "net/minecraft/class_9001"
                    }
                  },
                  "data": {
                    "named:intermediary": {
                      "%s": { "%s": "net/minecraft/class_9001" }
                    },
                    "named:mojmap": {
                      "%s": { "%s": "%s" }
                    }
                  }
                }
                """
                .formatted(
                        mixinClass.replace('.', '/'),
                        MOJMAP_TARGET,
                        mixinClass.replace('.', '/'),
                        MOJMAP_TARGET,
                        mixinClass.replace('.', '/'),
                        MOJMAP_TARGET,
                        MOJMAP_TARGET)
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] entrypointClass(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(
                Opcodes.V17,
                Opcodes.ACC_PUBLIC,
                internalName,
                null,
                "java/lang/Object",
                new String[] {"net/fabricmc/api/ModInitializer"});
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 一条 {@code @Mixin(targets=…)} + {@code @Inject(method=…)} 的混合类；目标原文原样写进注解。 */
    private static byte[] mixinClass(String internalName, String target) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", true);
        AnnotationVisitor targets = mixin.visitArray("targets");
        targets.visit(null, target);
        targets.visitEnd();
        mixin.visitEnd();
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "onProbe", "()V", null, null);
        AnnotationVisitor inject = method.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Inject;", true);
        AnnotationVisitor at = inject.visitArray("method");
        at.visit(null, "probe*");
        at.visitEnd();
        inject.visitEnd();
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 装配层给的那张投影表：官方名 → 运行期名，夹具只有这一行。 */
    private static HostMemberProjection projectionTable(Path directory) throws Exception {
        Path proguard = directory.resolve("client-mappings.txt");
        Files.writeString(proguard, MOJMAP_TARGET + " -> acs:\n", StandardCharsets.UTF_8);
        Path tiny = directory.resolve("table.tiny");
        Files.writeString(
                tiny,
                "tiny\t2\t0\tofficial\tintermediary\nc\tacs\t" + INTERMEDIARY_TARGET.replace('.', '/') + "\n",
                StandardCharsets.UTF_8);
        return HostMemberProjection.join(
                HostNameMappings.fromProguardText(HostMemberProjection.MOJMAP, proguard),
                HostNameMappings.fromTinyV2(HostMemberProjection.INTERMEDIARY, tiny));
    }
}
