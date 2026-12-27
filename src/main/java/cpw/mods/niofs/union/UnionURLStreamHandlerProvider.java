/**
 * upstream: net.minecraftforge:modlauncher:10.2.4 / securejarhandler:2.1.10
 */
package cpw.mods.niofs.union;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.net.spi.URLStreamHandlerProvider;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * upstream cpw.mods:securemodules:2.2.24. Serves the "union" URL protocol through UnionPath.
 */
public class UnionURLStreamHandlerProvider extends URLStreamHandlerProvider {
    public UnionURLStreamHandlerProvider() {
    }

    @Override
    public URLStreamHandler createURLStreamHandler(String protocol) {
        if ("union".equals(protocol)) {
            return new URLStreamHandler() {
                @Override
                protected URLConnection openConnection(URL u) throws IOException {
                    return new URLConnection(u) {
                        @Override
                        public void connect() throws IOException {
                        }

                        @Override
                        public InputStream getInputStream() throws IOException {
                            try {
                                Path path = Paths.get(url.toURI());
                                if (path instanceof UnionPath unionPath) {
                                    return unionPath.buildInputStream();
                                }
                                throw new IllegalArgumentException("Path " + url.toURI() + " is not a union path");
                            } catch (URISyntaxException e) {
                                return sneak(e);
                            } catch (UncheckedIOException e) {
                                throw e.getCause();
                            }
                        }
                    };
                }
            };
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable, R> R sneak(Exception e) throws E {
        throw (E) e;
    }
}
