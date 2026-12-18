package staticcheck.sc002;

import java.io.IOException;

/** 反例：catch 里既不抛也不记账——这才该判 SC002。 */
class SilentCatch {

    void silent() {
        try {
            read();
        } catch (IOException unreadable) { // expect: SC002
            unreadable.getMessage();
        }
    }

    private void read() throws IOException {
        throw new IOException("x");
    }
}
