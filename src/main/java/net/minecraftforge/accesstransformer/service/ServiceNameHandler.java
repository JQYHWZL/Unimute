package net.minecraftforge.accesstransformer.service;

import cpw.mods.modlauncher.Launcher;
import cpw.mods.modlauncher.api.INameMappingService;
import net.minecraftforge.accesstransformer.INameHandler;

/**
 * 上游 Forge 47.4.28 的 {@code ServiceNameHandler}：经 modlauncher 的命名映射把名字从
 * {@code origin} 方案译到 {@code target} 方案。
 */
public class ServiceNameHandler implements INameHandler {

    private final String origin;
    private final String target;

    public ServiceNameHandler(String origin, String target) {
        this.origin = origin;
        this.target = target;
    }

    String translate(INameMappingService.Domain domain, String origin) {
        return Launcher.INSTANCE.environment().findNameMapping(this.target)
                .map(f -> (String) f.apply(domain, origin))
                .orElse(origin);
    }

    @Override
    public String translateClassName(String className) {
        return translate(INameMappingService.Domain.CLASS, className);
    }

    @Override
    public String translateFieldName(String fieldName) {
        return translate(INameMappingService.Domain.FIELD, fieldName);
    }

    @Override
    public String translateMethodName(String methodName) {
        return translate(INameMappingService.Domain.METHOD, methodName);
    }

    @Override
    public String toString() {
        return "Service NameHandler from " + this.origin + " to " + this.target;
    }
}
