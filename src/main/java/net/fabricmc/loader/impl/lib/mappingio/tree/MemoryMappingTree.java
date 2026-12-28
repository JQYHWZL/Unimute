package net.fabricmc.loader.impl.lib.mappingio.tree;

public abstract class MemoryMappingTree extends java.lang.Object implements net.fabricmc.loader.impl.lib.mappingio.tree.VisitableMappingTree {
    public abstract class ClassEntry extends net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.Entry implements net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.ClassMapping {
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.FieldEntry addField(net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.FieldMapping a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry#addField(Lnet/fabricmc/loader/impl/lib/mappingio/tree/MappingTree$FieldMapping;)Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$FieldEntry;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.MethodEntry addMethod(net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.MethodMapping a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry#addMethod(Lnet/fabricmc/loader/impl/lib/mappingio/tree/MappingTree$MethodMapping;)Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.FieldEntry getField(java.lang.String a0, java.lang.String a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry#getField(Ljava/lang/String;Ljava/lang/String;)Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$FieldEntry;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.FieldEntry getField(java.lang.String a0, java.lang.String a1, int a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry#getField(Ljava/lang/String;Ljava/lang/String;I)Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$FieldEntry;");
        }
        public java.util.Collection getFields() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry#getFields()Ljava/util/Collection;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.MappedElementKind getKind() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry#getKind()Lnet/fabricmc/loader/impl/lib/mappingio/MappedElementKind;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.MethodEntry getMethod(java.lang.String a0, java.lang.String a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry#getMethod(Ljava/lang/String;Ljava/lang/String;)Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.MethodEntry getMethod(java.lang.String a0, java.lang.String a1, int a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry#getMethod(Ljava/lang/String;Ljava/lang/String;I)Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry;");
        }
        public java.util.Collection getMethods() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry#getMethods()Ljava/util/Collection;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree getTree() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry#getTree()Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree;");
        }
        public void setDstName(java.lang.String a0, int a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry#setDstName(Ljava/lang/String;I)V");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry#toString()Ljava/lang/String;");
        }
    }
    public abstract class Entry extends java.lang.Object implements net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.ElementMapping {
        public final java.lang.String getComment() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$Entry#getComment()Ljava/lang/String;");
        }
        public final java.lang.String getDstName(int a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$Entry#getDstName(I)Ljava/lang/String;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.MappedElementKind getKind() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$Entry#getKind()Lnet/fabricmc/loader/impl/lib/mappingio/MappedElementKind;");
        }
        public final java.lang.String getSrcName() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$Entry#getSrcName()Ljava/lang/String;");
        }
        public final void setComment(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$Entry#setComment(Ljava/lang/String;)V");
        }
        public void setDstName(java.lang.String a0, int a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$Entry#setDstName(Ljava/lang/String;I)V");
        }
    }
    public abstract class FieldEntry extends net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.MemberEntry implements net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.FieldMapping {
        public net.fabricmc.loader.impl.lib.mappingio.MappedElementKind getKind() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$FieldEntry#getKind()Lnet/fabricmc/loader/impl/lib/mappingio/MappedElementKind;");
        }
        public void setSrcDesc(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$FieldEntry#setSrcDesc(Ljava/lang/String;)V");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$FieldEntry#toString()Ljava/lang/String;");
        }
    }
    public abstract class GlobalMemberKey extends java.lang.Object {
        public boolean equals(java.lang.Object a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$GlobalMemberKey#equals(Ljava/lang/Object;)Z");
        }
        public int hashCode() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$GlobalMemberKey#hashCode()I");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$GlobalMemberKey#toString()Ljava/lang/String;");
        }
    }
    public abstract class MemberEntry extends net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.Entry implements net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.MemberMapping {
        public final net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.ClassEntry getOwner() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MemberEntry#getOwner()Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$ClassEntry;");
        }
        public final java.lang.String getSrcDesc() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MemberEntry#getSrcDesc()Ljava/lang/String;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree getTree() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MemberEntry#getTree()Lnet/fabricmc/loader/impl/lib/mappingio/tree/MappingTree;");
        }
    }
    public abstract class MemberKey extends java.lang.Object {
        public boolean equals(java.lang.Object a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MemberKey#equals(Ljava/lang/Object;)Z");
        }
        public int hashCode() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MemberKey#hashCode()I");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MemberKey#toString()Ljava/lang/String;");
        }
    }
    public abstract class MetadataEntryImpl extends java.lang.Object implements net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.MetadataEntry {
        public boolean equals(java.lang.Object a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MetadataEntryImpl#equals(Ljava/lang/Object;)Z");
        }
        public java.lang.String getKey() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MetadataEntryImpl#getKey()Ljava/lang/String;");
        }
        public java.lang.String getValue() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MetadataEntryImpl#getValue()Ljava/lang/String;");
        }
        public int hashCode() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MetadataEntryImpl#hashCode()I");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MetadataEntryImpl#toString()Ljava/lang/String;");
        }
    }
    public abstract class MethodArgEntry extends net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.Entry implements net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.MethodArgMapping {
        public int getArgPosition() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodArgEntry#getArgPosition()I");
        }
        public net.fabricmc.loader.impl.lib.mappingio.MappedElementKind getKind() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodArgEntry#getKind()Lnet/fabricmc/loader/impl/lib/mappingio/MappedElementKind;");
        }
        public int getLvIndex() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodArgEntry#getLvIndex()I");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.MethodEntry getMethod() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodArgEntry#getMethod()Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree getTree() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodArgEntry#getTree()Lnet/fabricmc/loader/impl/lib/mappingio/tree/MappingTree;");
        }
        public void setArgPosition(int a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodArgEntry#setArgPosition(I)V");
        }
        public void setLvIndex(int a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodArgEntry#setLvIndex(I)V");
        }
        public void setSrcName(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodArgEntry#setSrcName(Ljava/lang/String;)V");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodArgEntry#toString()Ljava/lang/String;");
        }
    }
    public abstract class MethodEntry extends net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.MemberEntry implements net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.MethodMapping {
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.MethodArgEntry addArg(net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.MethodArgMapping a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry#addArg(Lnet/fabricmc/loader/impl/lib/mappingio/tree/MappingTree$MethodArgMapping;)Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodArgEntry;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.MethodVarEntry addVar(net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.MethodVarMapping a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry#addVar(Lnet/fabricmc/loader/impl/lib/mappingio/tree/MappingTree$MethodVarMapping;)Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.MethodArgEntry getArg(int a0, int a1, java.lang.String a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry#getArg(IILjava/lang/String;)Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodArgEntry;");
        }
        public java.util.Collection getArgs() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry#getArgs()Ljava/util/Collection;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.MappedElementKind getKind() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry#getKind()Lnet/fabricmc/loader/impl/lib/mappingio/MappedElementKind;");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.MethodVarEntry getVar(int a0, int a1, int a2, int a3, java.lang.String a4) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry#getVar(IIIILjava/lang/String;)Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry;");
        }
        public java.util.Collection getVars() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry#getVars()Ljava/util/Collection;");
        }
        public void setSrcDesc(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry#setSrcDesc(Ljava/lang/String;)V");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry#toString()Ljava/lang/String;");
        }
    }
    public abstract class MethodVarEntry extends net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.Entry implements net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.MethodVarMapping {
        public int getEndOpIdx() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry#getEndOpIdx()I");
        }
        public net.fabricmc.loader.impl.lib.mappingio.MappedElementKind getKind() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry#getKind()Lnet/fabricmc/loader/impl/lib/mappingio/MappedElementKind;");
        }
        public int getLvIndex() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry#getLvIndex()I");
        }
        public int getLvtRowIndex() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry#getLvtRowIndex()I");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree.MethodEntry getMethod() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry#getMethod()Lnet/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodEntry;");
        }
        public int getStartOpIdx() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry#getStartOpIdx()I");
        }
        public net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree getTree() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry#getTree()Lnet/fabricmc/loader/impl/lib/mappingio/tree/MappingTree;");
        }
        public void setLvIndex(int a0, int a1, int a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry#setLvIndex(III)V");
        }
        public void setLvtRowIndex(int a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry#setLvtRowIndex(I)V");
        }
        public void setSrcName(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry#setSrcName(Ljava/lang/String;)V");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree$MethodVarEntry#toString()Ljava/lang/String;");
        }
    }
    // region generated by tools/shim-gen from net.fabricmc:fabric-loader:0.15.11 sha256=f58fca271b5b48dd4f8faad792b09002439e8444d50af670b8493de3b2d85f08；不要手改，改请改生成器
    public MemoryMappingTree() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree#<init>()V");
    }
    public MemoryMappingTree(boolean a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.mappingio.tree.MemoryMappingTree#<init>(Z)V");
    }
    // endregion generated by tools/shim-gen
    public void accept(net.fabricmc.loader.impl.lib.mappingio.MappingVisitor a0, net.fabricmc.loader.impl.lib.mappingio.tree.VisitOrder a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#accept(Lnet/fabricmc/loader/impl/lib/mappingio/MappingVisitor;Lnet/fabricmc/loader/impl/lib/mappingio/tree/VisitOrder;)V");
    }

    public java.util.Collection getClasses() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#getClasses()Ljava/util/Collection;");
    }

    public java.util.List getDstNamespaces() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#getDstNamespaces()Ljava/util/List;");
    }

    public java.lang.String getSrcNamespace() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#getSrcNamespace()Ljava/lang/String;");
    }

    public void reset() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#reset()V");
    }

    public void visitComment(net.fabricmc.loader.impl.lib.mappingio.MappedElementKind a0, java.lang.String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#visitComment(Lnet/fabricmc/loader/impl/lib/mappingio/MappedElementKind;Ljava/lang/String;)V");
    }

    public void visitMetadata(java.lang.String a0, java.lang.String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#visitMetadata(Ljava/lang/String;Ljava/lang/String;)V");
    }

    public void visitNamespaces(java.lang.String a0, java.util.List a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#visitNamespaces(Ljava/lang/String;Ljava/util/List;)V");
    }
    public void addMetadata(net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.MetadataEntry a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#addMetadata(Lnet/fabricmc/loader/impl/lib/mappingio/tree/MappingTree$MetadataEntry;)V");
    }
    public net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.ClassMapping getClass(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#getClass(Ljava/lang/String;)Lnet/fabricmc/loader/impl/lib/mappingio/tree/MappingTree$ClassMapping;");
    }
    public net.fabricmc.loader.impl.lib.mappingio.tree.MappingTree.ClassMapping getClass(java.lang.String a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#getClass(Ljava/lang/String;I)Lnet/fabricmc/loader/impl/lib/mappingio/tree/MappingTree$ClassMapping;");
    }
    public boolean visitClass(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#visitClass(Ljava/lang/String;)Z");
    }
    public void visitDstName(net.fabricmc.loader.impl.lib.mappingio.MappedElementKind a0, int a1, java.lang.String a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#visitDstName(Lnet/fabricmc/loader/impl/lib/mappingio/MappedElementKind;ILjava/lang/String;)V");
    }
    public boolean visitElementContent(net.fabricmc.loader.impl.lib.mappingio.MappedElementKind a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#visitElementContent(Lnet/fabricmc/loader/impl/lib/mappingio/MappedElementKind;)Z");
    }
    public boolean visitEnd() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#visitEnd()Z");
    }
    public boolean visitField(java.lang.String a0, java.lang.String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#visitField(Ljava/lang/String;Ljava/lang/String;)Z");
    }
    public boolean visitMethod(java.lang.String a0, java.lang.String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#visitMethod(Ljava/lang/String;Ljava/lang/String;)Z");
    }
    public boolean visitMethodArg(int a0, int a1, java.lang.String a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#visitMethodArg(IILjava/lang/String;)Z");
    }
    public boolean visitMethodVar(int a0, int a1, int a2, int a3, java.lang.String a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/mappingio/tree/MemoryMappingTree#visitMethodVar(IIIILjava/lang/String;)Z");
    }
}
