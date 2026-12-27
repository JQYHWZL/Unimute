package net.minecraftforge.srgutils;


/**
 * <p>upstream: net.minecraftforge:srgutils:0.5.6（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import org.jetbrains.annotations.Nullable;
import net.minecraftforge.srgutils.IRenamer;
import net.minecraftforge.srgutils.InternalUtils;

public interface IMappingFile {
    public static IMappingFile load(File path) throws IOException {
        try (FileInputStream in = new FileInputStream(path);){
            IMappingFile iMappingFile = IMappingFile.load(in);
            return iMappingFile;
        }
    }

    public static IMappingFile load(InputStream in) throws IOException {
        return InternalUtils.load(in);
    }

    public Collection<? extends IPackage> getPackages();

    public IPackage getPackage(String var1);

    public Collection<? extends IClass> getClasses();

    public IClass getClass(String var1);

    public String remapPackage(String var1);

    public String remapClass(String var1);

    public String remapDescriptor(String var1);

    public void write(Path var1, Format var2, boolean var3) throws IOException;

    public IMappingFile reverse();

    public IMappingFile rename(IRenamer var1);

    public IMappingFile chain(IMappingFile var1);

    public IMappingFile merge(IMappingFile var1);

    public static interface IParameter
    extends IOwnedNode<IMethod> {
        public int getIndex();
    }

    public static interface IMethod
    extends IOwnedNode<IClass> {
        public String getDescriptor();

        public String getMappedDescriptor();

        public Collection<? extends IParameter> getParameters();

        public String remapParameter(int var1, String var2);

        @Nullable
        public IParameter getParameter(int var1);
    }

    public static interface IField
    extends IOwnedNode<IClass> {
        @Nullable
        public String getDescriptor();

        @Nullable
        public String getMappedDescriptor();
    }

    public static interface IOwnedNode<T>
    extends INode {
        public T getParent();
    }

    public static interface IClass
    extends INode {
        public Collection<? extends IField> getFields();

        public Collection<? extends IMethod> getMethods();

        public String remapField(String var1);

        public String remapMethod(String var1, String var2);

        @Nullable
        public IField getField(String var1);

        @Nullable
        public IMethod getMethod(String var1, String var2);
    }

    public static interface IPackage
    extends INode {
    }

    public static interface INode {
        public String getOriginal();

        public String getMapped();

        @Nullable
        public String write(Format var1, boolean var2);

        public Map<String, String> getMetadata();
    }

    public static enum Format {
        SRG(false, false, false),
        XSRG(false, true, false),
        CSRG(false, false, false),
        TSRG(true, false, false),
        TSRG2(true, true, true),
        PG(true, true, false),
        TINY1(false, true, true),
        TINY(true, true, false);

        private final boolean ordered;
        private final boolean hasFieldTypes;
        private final boolean hasNames;

        private Format(boolean ordered, boolean hasFieldTypes, boolean hasNames) {
            this.ordered = ordered;
            this.hasFieldTypes = hasFieldTypes;
            this.hasNames = hasNames;
        }

        public boolean isOrdered() {
            return this.ordered;
        }

        public boolean hasFieldTypes() {
            return this.hasFieldTypes;
        }

        public boolean hasNames() {
            return this.hasNames;
        }

        public static Format get(String name) {
            name = name.toUpperCase(Locale.ENGLISH);
            for (Format value : Format.values()) {
                if (!value.name().equals(name)) continue;
                return value;
            }
            return null;
        }
    }
}

