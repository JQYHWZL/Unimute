package net.minecraftforge.jarjar.nio.pathfs;


/**
 * <p>upstream: net.minecraftforge:JarJar{Selector,Metadata,FileSystems}:0.3.19（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.function.Function;

class PathFSUtils
{

    private PathFSUtils()
    {
        throw new IllegalStateException("Can not instantiate an instance of: PathFSUtils. This is a utility class");
    }

    public static final DirectoryStream<Path> NULL_STREAM = new DirectoryStream<Path>()
    {
        @Override
        public Iterator<Path> iterator()
        {
            return new Iterator<Path>()
            {
                @Override
                public boolean hasNext()
                {
                    return false;
                }

                @Override
                public Path next()
                {
                    return null;
                }
            };
        }

        @Override
        public void close() throws IOException
        {

        }
    };

    public static DirectoryStream<Path> adapt(final DirectoryStream<Path> inner, final Function<Path, Path> adapter) {
        return new DirectoryStream<Path>() {
            @Override
            public Iterator<Path> iterator()
            {
                final Iterator<Path> targetIterator = inner.iterator();

                return new Iterator<Path>() {
                    @Override
                    public boolean hasNext()
                    {
                        return targetIterator.hasNext();
                    }

                    @Override
                    public Path next()
                    {
                        final Path targetPath = targetIterator.next();
                        return adapter.apply(targetPath);
                    }
                };
            }

            @Override
            public void close() throws IOException
            {
                inner.close();
            }
        };
    }
}
