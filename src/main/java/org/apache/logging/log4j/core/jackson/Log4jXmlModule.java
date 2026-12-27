/*
 * upstream: Apache Log4j 2.22.1（log4j-core）；本文件按该版本对标。
 *
 * 2.22.1 的 `Log4jXmlModule extends com.fasterxml.jackson.dataformat.xml.JacksonXmlModule`；
 * 1.20.1 编译视图没有 jackson-dataformat-xml，因此按 SimpleModule 落地，公开成员签名与上游一致。
 */
package org.apache.logging.log4j.core.jackson;

import com.fasterxml.jackson.databind.module.SimpleModule;
import org.apache.logging.log4j.core.jackson.Initializers.SetupContextInitializer;
import org.apache.logging.log4j.core.jackson.Initializers.SimpleModuleInitializer;

final class Log4jXmlModule extends SimpleModule {

    private static final long serialVersionUID = 1L;
    private final boolean includeStacktrace;
    private final boolean stacktraceAsString;

    Log4jXmlModule(final boolean includeStacktrace, final boolean stacktraceAsString) {
        this.includeStacktrace = includeStacktrace;
        this.stacktraceAsString = stacktraceAsString;
        new SimpleModuleInitializer().initialize(this, false);
    }

    @Override
    public void setupModule(final SetupContext context) {
        super.setupModule(context);
        new SetupContextInitializer().setupModule(context, includeStacktrace, stacktraceAsString);
    }
}
