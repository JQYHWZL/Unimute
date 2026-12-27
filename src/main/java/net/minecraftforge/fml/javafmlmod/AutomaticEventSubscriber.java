/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.fml.javafmlmod;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.Logging;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.moddiscovery.ModAnnotation;
import net.minecraftforge.forgespi.language.ModFileScanData;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.Type;

/**
 * {@code @Mod.EventBusSubscriber} 的自动订阅（对标 {@code net.minecraftforge:javafmllanguage:1.20.1-47.4.28}
 * 里同名类，按反编译源对齐）：扫扫描结果里的 {@code @EventBusSubscriber} 类，按侧别、modid、总线投到
 * 对应的总线上；主类的 modid 由同批扫描里的 {@code @Mod} 给出。
 */
public class AutomaticEventSubscriber {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final Type AUTO_SUBSCRIBER = Type.getType(Mod.EventBusSubscriber.class);
    private static final Type MOD_TYPE = Type.getType(Mod.class);

    public static void inject(ModContainer mod, ModFileScanData scanData, ClassLoader loader) {
        if (scanData == null) {
            return;
        }
        LOGGER.debug(Logging.LOADING, "Attempting to inject @EventBusSubscriber classes into the eventbus for {}",
                mod.getModId());
        List<ModFileScanData.AnnotationData> ebsTargets = scanData.getAnnotations().stream()
                .filter(annotationData -> AUTO_SUBSCRIBER.equals(annotationData.annotationType()))
                .collect(Collectors.toList());
        Map<String, String> modids = scanData.getAnnotations().stream()
                .filter(annotationData -> MOD_TYPE.equals(annotationData.annotationType()))
                .collect(Collectors.toMap(a -> a.clazz().getClassName(),
                        a -> (String) a.annotationData().get("value")));
        ebsTargets.forEach(ad -> {
            @SuppressWarnings("unchecked")
            List<ModAnnotation.EnumHolder> sidesValue = (List<ModAnnotation.EnumHolder>) ad.annotationData()
                    .getOrDefault("value",
                            Arrays.asList(new ModAnnotation.EnumHolder(null, "CLIENT"),
                                    new ModAnnotation.EnumHolder(null, "DEDICATED_SERVER")));
            EnumSet<Dist> sides = sidesValue.stream()
                    .map(eh -> Dist.valueOf(eh.getValue()))
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(Dist.class)));
            String modId = (String) ad.annotationData().getOrDefault("modid",
                    modids.getOrDefault(ad.clazz().getClassName(), mod.getModId()));
            ModAnnotation.EnumHolder busTargetHolder = (ModAnnotation.EnumHolder) ad.annotationData()
                    .getOrDefault("bus", new ModAnnotation.EnumHolder(null, "FORGE"));
            Mod.EventBusSubscriber.Bus busTarget = Mod.EventBusSubscriber.Bus.valueOf(busTargetHolder.getValue());
            if (Objects.equals(mod.getModId(), modId) && sides.contains(FMLEnvironment.dist)) {
                try {
                    LOGGER.debug(Logging.LOADING, "Auto-subscribing {} to {}",
                            ad.clazz().getClassName(), busTarget);
                    busTarget.bus().get().register(Class.forName(ad.clazz().getClassName(), true, loader));
                } catch (ClassNotFoundException e) {
                    LOGGER.fatal(Logging.LOADING,
                            "Failed to load mod class {} for @EventBusSubscriber annotation", ad.clazz(), e);
                    throw new RuntimeException(e);
                }
            }
        });
    }
}
