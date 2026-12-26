package com.pocketbros.xserver;

public interface XLock extends AutoCloseable {
    @Override
    void close();
}
