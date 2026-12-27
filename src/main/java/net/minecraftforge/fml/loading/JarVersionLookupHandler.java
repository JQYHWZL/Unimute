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
    // region forge1211gen net/minecraftforge/fml/loading/JarVersionLookupHandler
    public  static net.minecraftforge.fml.loading.JarVersionLookupHandler.Info getInfo(java.lang.Class a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler#getInfo(Ljava/lang/Class;)Lnet/minecraftforge/fml/loading/JarVersionLookupHandler$Info;");
    }
    public  static net.minecraftforge.fml.loading.JarVersionLookupHandler.Info getInfo(java.lang.Package a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler#getInfo(Ljava/lang/Package;)Lnet/minecraftforge/fml/loading/JarVersionLookupHandler$Info;");
    }
    public  static net.minecraftforge.fml.loading.JarVersionLookupHandler.Info getInfo(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler#getInfo(Ljava/lang/String;)Lnet/minecraftforge/fml/loading/JarVersionLookupHandler$Info;");
    }
    // endregion forge1211gen
public static class Info {
public Info(net.minecraftforge.fml.loading.JarVersionLookupHandler.Version a0, net.minecraftforge.fml.loading.JarVersionLookupHandler.Version a1) {
    throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Info#<init>(Lnet/minecraftforge/fml/loading/JarVersionLookupHandler$Version;Lnet/minecraftforge/fml/loading/JarVersionLookupHandler$Version;)V");
}
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Info#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Info#hashCode()I");
    }
    public net.minecraftforge.fml.loading.JarVersionLookupHandler.Version impl() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Info#impl()Lnet/minecraftforge/fml/loading/JarVersionLookupHandler$Version;");
    }
    public net.minecraftforge.fml.loading.JarVersionLookupHandler.Version spec() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Info#spec()Lnet/minecraftforge/fml/loading/JarVersionLookupHandler$Version;");
    }
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Info#toString()Ljava/lang/String;");
    }
}
public static class Version {
public Version(java.util.Optional a0, java.util.Optional a1, java.util.Optional a2) {
    throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Version#<init>(Ljava/util/Optional;Ljava/util/Optional;Ljava/util/Optional;)V");
}
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Version#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Version#hashCode()I");
    }
    public java.util.Optional title() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Version#title()Ljava/util/Optional;");
    }
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Version#toString()Ljava/lang/String;");
    }
    public java.util.Optional vendor() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Version#vendor()Ljava/util/Optional;");
    }
    public java.util.Optional version() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.JarVersionLookupHandler.Version#version()Ljava/util/Optional;");
    }
}
}
