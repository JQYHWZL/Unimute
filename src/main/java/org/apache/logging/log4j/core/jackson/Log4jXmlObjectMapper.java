/*
 * upstream: Apache Log4j 2.22.1（log4j-core）；本文件按该版本对标。
 *
 * 2.22.1 的 `Log4jXmlObjectMapper extends com.fasterxml.jackson.dataformat.xml.XmlMapper`；
 * 1.20.1 编译视图没有 jackson-dataformat-xml，因此按 ObjectMapper 落地，构造器签名与上游一致。
 */
package org.apache.logging.log4j.core.jackson;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;

public class Log4jXmlObjectMapper extends ObjectMapper {

    private static final long serialVersionUID = 1L;

    public Log4jXmlObjectMapper() {
        this(true, false);
    }

    public Log4jXmlObjectMapper(final boolean includeStacktrace, final boolean stacktraceAsString) {
        super();
        this.registerModule(new Log4jXmlModule(includeStacktrace, stacktraceAsString));
        this.setSerializationInclusion(JsonInclude.Include.NON_EMPTY);
    }
}
