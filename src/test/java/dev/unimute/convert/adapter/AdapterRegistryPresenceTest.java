package dev.unimute.convert.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.LoaderClaims;
import dev.unimute.convert.SourceJar;
import dev.unimute.convert.TargetProjection;
import dev.unimute.failure.Refusals;
import dev.unimute.preflight.host.MappingProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 注册点的三件事：**登记的就一定有一条结果**、**缺席是一条带码的拒绝**、**坏掉的登记一律抛**。
 *
 * <p>这一组用例活在「单元都在」的树上，但其中 {@link #removedUnitIsAbsentInThisBuild()} 在「单元被摘掉」
 * 的树上断言的是另一侧：那时它要求登记表**真的**报缺席。所以 CI 的 {@code adapters-removable} 作业
 * 跑的是同一条用例、同一个产品路径，只是登记表变了——不是另写一条「模拟摘除」的镜像用例。
 *
 * <p>为什么「缺席」必须自己有一条码：摘掉一个适配器单元之后，那一格式的制品不能变成
 * 「不是模组」「元数据缺失」「静默跳过」中的任何一种。三种都会让玩家去修一个没坏的 jar，
 * 也会让报表把构建配置记成模组的错。
 */
class AdapterRegistryPresenceTest {

    private static final MappingProfile PROFILE = MappingProfile.minecraft1201();

    @Test
    void declaredFormatsAreEitherActiveOrDeclaredAbsent() {
        AdapterRegistry registry = AdapterRegistry.defaults(PROFILE, TargetProjection.shared(PROFILE));
        int active = 0;
        for (AdapterRegistry.Declaration declaration : AdapterRegistry.DECLARED) {
            AdapterRegistry.Presence presence = registry.presence(declaration.format());
            System.out.println("ADAPTER_PRESENCE format=" + declaration.format().label()
                    + " class=" + declaration.className()
                    + " state=" + (presence instanceof AdapterRegistry.Presence.Active ? "active" : "absent"));
            switch (presence) {
                case AdapterRegistry.Presence.Active live -> {
                    active++;
                    assertEquals(declaration.format(), live.adapter().format(), "适配器自报的格式必须与登记一致");
                    assertFalse(live.adapter().descriptorEntry().isBlank(), "适配器必须点名自己的元数据入口");
                    assertFalse(live.adapter().declaredCodes().isEmpty(),
                            "适配器必须声明「只有本单元产出」的拒绝码，否则摘除的损失无法对账");
                    for (String code : live.adapter().declaredCodes()) {
                        assertTrue(Refusals.declaredCodes().contains(code),
                                "适配器声明了码表里没有的码：" + code);
                    }
                }
                case AdapterRegistry.Presence.Absent absent -> assertEquals(
                        Refusals.FORMAT_ADAPTER_ABSENT,
                        absent.refusal().code(),
                        "缺席必须是它自己的那条码：" + declaration.className());
            }
        }
        // 不变式：登记表说「在」的个数，必须等于**类真的在类路径上**的个数。
        // 它在两种树上都成立——完整树上全在，摘掉一腿之后那一腿缺席——所以这条断言不需要为摘除作业写第二份。
        int onClasspath = 0;
        for (AdapterRegistry.Declaration declaration : AdapterRegistry.DECLARED) {
            if (classPresent(declaration.className())) {
                onClasspath++;
            }
        }
        assertEquals(onClasspath, active,
                "登记表的状态必须与「类在不在类路径上」一致：在类路径=" + onClasspath + " 判在场=" + active);
    }

    @Test
    void absentAdapterRefusesWithItsOwnCodeInsteadOfAnEmptyList(@TempDir Path directory) throws Exception {
        AdapterRegistry registry = AdapterRegistry.of(
                List.of(new AdapterRegistry.Declaration(
                        LoaderClaims.Format.FORGE, "dev.unimute.convert.forge.NoSuchAdapter")),
                PROFILE,
                TargetProjection.shared(PROFILE));
        assertTrue(registry.presence(LoaderClaims.Format.FORGE) instanceof AdapterRegistry.Presence.Absent);
        assertEquals(List.of(), registry.descriptorEntries(), "缺席的格式不该再被算作「核过的描述符」");

        SourceJar jar = SourceJar.open(forgeJar(directory));
        List<AdapterOutcome> outcomes = registry.convert(LoaderClaims.Format.FORGE, jar);
        assertEquals(1, outcomes.size(), "缺席必须产出一条拒绝，不许返回空表（空表在下游读作「不是模组」）");
        AdapterOutcome.Refused refused = assertInstanceOf(AdapterOutcome.Refused.class, outcomes.get(0));
        assertEquals(Refusals.FORMAT_ADAPTER_ABSENT, refused.refusal().code());
        assertEquals(jar.fileName(), refused.refusal().subject(), "拒绝的主体必须是这件制品，不是那个类名");
        assertTrue(refused.refusal().detail().contains("dev.unimute.convert.forge.NoSuchAdapter"),
                "理由里必须点名缺的是哪个适配器：" + refused.refusal().detail());
        assertFalse(registry.available(LoaderClaims.Format.FORGE));
    }

    @Test
    void absenceIsWrittenIntoTheRegistryNotes() {
        AdapterRegistry registry = AdapterRegistry.of(
                List.of(new AdapterRegistry.Declaration(
                        LoaderClaims.Format.NEOFORGE, "dev.unimute.convert.neoforge.NoSuchAdapter")),
                PROFILE,
                TargetProjection.shared(PROFILE));
        List<String> notes = registry.absenceNotes();
        assertEquals(1, notes.size(), "每一种缺席都要有一行，且只这一种：" + notes);
        assertTrue(notes.get(0).startsWith(Refusals.FORMAT_ADAPTER_ABSENT), "缺席行必须带码：" + notes.get(0));
        assertTrue(notes.get(0).contains("neoforge"), "缺席行必须点明格式：" + notes.get(0));
    }

    @Test
    void brokenRegistrationIsADefectAndNeverFoldsIntoAbsence() {
        IllegalStateException notAnAdapter = assertThrows(
                IllegalStateException.class,
                () -> AdapterRegistry.of(
                        List.of(new AdapterRegistry.Declaration(LoaderClaims.Format.FABRIC, "java.lang.String")),
                        PROFILE,
                        TargetProjection.shared(PROFILE)));
        assertTrue(notAnAdapter.getMessage().contains("java.lang.String"), notAnAdapter.getMessage());

        IllegalStateException missingConstructor = assertThrows(
                IllegalStateException.class,
                () -> AdapterRegistry.of(
                        List.of(new AdapterRegistry.Declaration(
                                LoaderClaims.Format.FABRIC,
                                "dev.unimute.convert.adapter.AdapterRegistryPresenceTest$NoConstructor")),
                        PROFILE,
                        TargetProjection.shared(PROFILE)));
        assertTrue(missingConstructor.getMessage().contains("构造器"), missingConstructor.getMessage());
    }

    @Test
    void duplicateRegistrationIsRejected() {
        IllegalStateException duplicate = assertThrows(
                IllegalStateException.class,
                () -> AdapterRegistry.of(
                        List.of(
                                new AdapterRegistry.Declaration(
                                        LoaderClaims.Format.FABRIC, "dev.unimute.convert.fabric.FabricAdapter"),
                                new AdapterRegistry.Declaration(
                                        LoaderClaims.Format.FABRIC, "dev.unimute.convert.fabric.FabricAdapter")),
                        PROFILE,
                        TargetProjection.shared(PROFILE)));
        assertTrue(duplicate.getMessage().contains("登记了两次"), duplicate.getMessage());
    }

    /**
     * 单元被摘掉时这条断言真的会走到「缺席」那一侧；单元在时它要求「在场」。
     *
     * <p>它是 CI 摘除作业的**产品路径证据**：作业不另跑一个专用程序，跑的就是这个作业会跑的那一组用例。
     */
    @Test
    void removedUnitIsAbsentInThisBuild() {
        boolean forgeOnClasspath = classPresent("dev.unimute.convert.forge.ForgeAdapter");
        AdapterRegistry registry = AdapterRegistry.defaults(PROFILE, TargetProjection.shared(PROFILE));
        AdapterRegistry.Presence presence = registry.presence(LoaderClaims.Format.FORGE);
        System.out.println("ADAPTER_REMOVAL_GATE format=forge class-present=" + forgeOnClasspath
                + " state=" + (presence instanceof AdapterRegistry.Presence.Active ? "active" : "absent"));
        if (forgeOnClasspath) {
            assertInstanceOf(AdapterRegistry.Presence.Active.class, presence,
                    "适配器类在类路径上，登记表却不认为它可用");
        } else {
            AdapterRegistry.Presence.Absent absent =
                    assertInstanceOf(AdapterRegistry.Presence.Absent.class, presence,
                            "适配器类不在类路径上时，登记表必须报缺席（不是静默跳过）");
            assertEquals(Refusals.FORMAT_ADAPTER_ABSENT, absent.refusal().code());
            assertFalse(registry.absenceNotes().isEmpty(), "缺席必须在启动摘要里留一行");
        }
    }

    private static boolean classPresent(String name) {
        try {
            Class.forName(name, false, AdapterRegistryPresenceTest.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }

    /** 一件只带 {@code META-INF/mods.toml} 的最小制品：格式判定到这里就够了。 */
    private static Path forgeJar(Path directory) throws IOException {
        Path jar = directory.resolve("forge-sample.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            zip.write("""
                    modLoader="javafml"
                    loaderVersion="[47,)"
                    [[mods]]
                    modId="samplemod"
                    version="1.0.0"
                    """.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }

    /** 故意不提供 {@code (MappingProfile, TargetProjection)} 构造器：登记项坏了必须抛。 */
    static final class NoConstructor implements ModFormatAdapter {

        @Override
        public LoaderClaims.Format format() {
            return LoaderClaims.Format.FABRIC;
        }

        @Override
        public String descriptorEntry() {
            return "fabric.mod.json";
        }

        @Override
        public List<AdapterOutcome> convert(SourceJar jar) {
            return List.of();
        }

        @Override
        public dev.unimute.host.EntrypointArgumentProvider entrypointArguments() {
            throw new UnsupportedOperationException("用例不走到这里");
        }

        @Override
        public java.util.Set<String> declaredCodes() {
            return java.util.Set.of();
        }
    }
}
