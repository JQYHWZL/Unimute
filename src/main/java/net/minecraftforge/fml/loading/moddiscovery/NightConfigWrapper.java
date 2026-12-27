package net.minecraftforge.fml.loading.moddiscovery;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraftforge.forgespi.language.IConfigurable;
import net.minecraftforge.forgespi.language.IModFileInfo;

/**
 * 上游 fmlloader 47.4.28 的 {@code NightConfigWrapper}：把 night-config 的 {@code UnmodifiableConfig}
 * 包成 forgespi 的 {@link IConfigurable}（值/列表读取 + 路径形态校验）。
 */
public class NightConfigWrapper implements IConfigurable {

    private final UnmodifiableConfig config;
    private IModFileInfo file;

    public NightConfigWrapper(UnmodifiableConfig config) {
        this.config = config;
    }

    NightConfigWrapper setFile(IModFileInfo file) {
        this.file = file;
        return this;
    }

    public Optional<Object> getConfigElement(String... key) {
        List<String> path = Arrays.asList(key);
        return config.getOptional(path).map(value -> {
            if (value instanceof UnmodifiableConfig sub) {
                return sub.valueMap();
            }
            if (value instanceof ArrayList<?> al && !al.isEmpty() && al.get(0) instanceof UnmodifiableConfig) {
                throw new InvalidModFileException("The configuration path " + path
                        + " is invalid. I wasn't expecting a multi-object list - remove one of the [[ ]]", file);
            }
            return (Object) value;
        });
    }

    public List<Object> getConfigList(String... key) {
        List<String> path = Arrays.asList(key);
        if (config.contains(path) && !(config.get(path) instanceof Collection)) {
            throw new InvalidModFileException("The configuration path " + path
                    + " is invalid. Expecting a collection!", file);
        }
        Collection<?> nestedConfigs = (Collection<?>) config.getOrElse(path, ArrayList::new);
        return nestedConfigs.stream()
                .map(o -> new NightConfigWrapper((UnmodifiableConfig) o))
                .map(cw -> cw.setFile(file))
                .map(cw -> (Object) cw)
                .collect(Collectors.toList());
    }
    // region forge1211gen2 net/minecraftforge/fml/loading/moddiscovery/NightConfigWrapper
    public java.util.Optional getConfigElement(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.NightConfigWrapper#getConfigElement(Ljava/lang/String;)Ljava/util/Optional;");
    }
    // endregion forge1211gen2
}
