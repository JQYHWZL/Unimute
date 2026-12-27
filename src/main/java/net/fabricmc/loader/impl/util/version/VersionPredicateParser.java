package net.fabricmc.loader.impl.util.version;

public abstract class VersionPredicateParser extends java.lang.Object {
    public abstract class AnyVersionPredicate extends java.lang.Object implements net.fabricmc.loader.api.metadata.version.VersionPredicate {
        public net.fabricmc.loader.api.metadata.version.VersionInterval getInterval() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$AnyVersionPredicate#getInterval()Lnet/fabricmc/loader/api/metadata/version/VersionInterval;");
        }
        public java.util.List getTerms() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$AnyVersionPredicate#getTerms()Ljava/util/List;");
        }
        public boolean test(net.fabricmc.loader.api.Version a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$AnyVersionPredicate#test(Lnet/fabricmc/loader/api/Version;)Z");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$AnyVersionPredicate#toString()Ljava/lang/String;");
        }
    }
    public abstract class MultiVersionPredicate extends java.lang.Object implements net.fabricmc.loader.api.metadata.version.VersionPredicate {
        public boolean equals(java.lang.Object a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$MultiVersionPredicate#equals(Ljava/lang/Object;)Z");
        }
        public net.fabricmc.loader.api.metadata.version.VersionInterval getInterval() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$MultiVersionPredicate#getInterval()Lnet/fabricmc/loader/api/metadata/version/VersionInterval;");
        }
        public java.util.List getTerms() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$MultiVersionPredicate#getTerms()Ljava/util/List;");
        }
        public int hashCode() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$MultiVersionPredicate#hashCode()I");
        }
        public boolean test(net.fabricmc.loader.api.Version a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$MultiVersionPredicate#test(Lnet/fabricmc/loader/api/Version;)Z");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$MultiVersionPredicate#toString()Ljava/lang/String;");
        }
    }
    public abstract class SingleVersionPredicate extends java.lang.Object implements net.fabricmc.loader.api.metadata.version.VersionPredicate, net.fabricmc.loader.api.metadata.version.VersionPredicate.PredicateTerm {
        public boolean equals(java.lang.Object a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$SingleVersionPredicate#equals(Ljava/lang/Object;)Z");
        }
        public net.fabricmc.loader.api.metadata.version.VersionInterval getInterval() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$SingleVersionPredicate#getInterval()Lnet/fabricmc/loader/api/metadata/version/VersionInterval;");
        }
        public net.fabricmc.loader.api.metadata.version.VersionComparisonOperator getOperator() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$SingleVersionPredicate#getOperator()Lnet/fabricmc/loader/api/metadata/version/VersionComparisonOperator;");
        }
        public net.fabricmc.loader.api.Version getReferenceVersion() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$SingleVersionPredicate#getReferenceVersion()Lnet/fabricmc/loader/api/Version;");
        }
        public java.util.List getTerms() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$SingleVersionPredicate#getTerms()Ljava/util/List;");
        }
        public int hashCode() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$SingleVersionPredicate#hashCode()I");
        }
        public boolean test(net.fabricmc.loader.api.Version a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$SingleVersionPredicate#test(Lnet/fabricmc/loader/api/Version;)Z");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/util/version/VersionPredicateParser$SingleVersionPredicate#toString()Ljava/lang/String;");
        }
    }
    // region generated by tools/shim-gen from net.fabricmc:fabric-loader:0.15.11 sha256=f58fca271b5b48dd4f8faad792b09002439e8444d50af670b8493de3b2d85f08；不要手改，改请改生成器
    public static net.fabricmc.loader.api.metadata.version.VersionPredicate getAny() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.util.version.VersionPredicateParser#getAny()Lnet/fabricmc/loader/api/metadata/version/VersionPredicate;");
    }
    public static net.fabricmc.loader.api.metadata.version.VersionPredicate parse(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.util.version.VersionPredicateParser#parse(Ljava/lang/String;)Lnet/fabricmc/loader/api/metadata/version/VersionPredicate;");
    }
    public static java.util.Set parse(java.util.Collection a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.util.version.VersionPredicateParser#parse(Ljava/util/Collection;)Ljava/util/Set;");
    }
    public VersionPredicateParser() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.util.version.VersionPredicateParser#<init>()V");
    }
    // endregion generated by tools/shim-gen
        public static net.fabricmc.loader.api.metadata.version.VersionPredicate any() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.util.version.VersionPredicateParser#any()Lnet/fabricmc/loader/api/metadata/version/VersionPredicate;");
        }
}
