package net.minecraftforge.fml.loading;

import java.util.Optional;

/**
 * 上游 fmlloader 47.4.28 的 {@code JarVersionLookupHandler}：从 Jar 的 Package 元数据里读版本/标题。
 */
public class JarVersionLookupHandler {

    public static Optional<String> getImplementationVersion(String pkgName) {
        String pkgVersion = Package.getPackage(pkgName).getImplementationVersion();
        return Optional.ofNullable(pkgVersion);
    }

    public static Optional<String> getSpecificationVersion(String pkgName) {
        String pkgVersion = Package.getPackage(pkgName).getSpecificationVersion();
        return Optional.ofNullable(pkgVersion);
    }

    public static Optional<String> getImplementationVersion(Class<?> clazz) {
        String pkgVersion = clazz.getPackage().getImplementationVersion();
        return Optional.ofNullable(pkgVersion);
    }

    public static Optional<String> getImplementationTitle(Class<?> clazz) {
        String pkgVersion = clazz.getPackage().getImplementationTitle();
        return Optional.ofNullable(pkgVersion);
    }

    public static Optional<String> getSpecificationVersion(Class<?> clazz) {
        String pkgVersion = clazz.getPackage().getSpecificationVersion();
        return Optional.ofNullable(pkgVersion);
    }
}
