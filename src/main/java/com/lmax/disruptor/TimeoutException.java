/*
 * upstream: LMAX Disruptor 3.4.4（com.lmax:disruptor:3.4.4，jar sha256=1524ed31f13bcabee1b6146e67be30c6317cb94fcd0c7c2f7c7a1f3e82087c51）；本文件按该版本源码对标。
 */

package com.lmax.disruptor;

@SuppressWarnings("serial")
public final class TimeoutException extends Exception
{
    public static final TimeoutException INSTANCE = new TimeoutException();

    private TimeoutException()
    {
        // Singleton
    }

    @Override
    public synchronized Throwable fillInStackTrace()
    {
        return this;
    }
}
