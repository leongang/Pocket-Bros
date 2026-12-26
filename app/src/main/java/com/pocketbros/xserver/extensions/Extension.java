package com.pocketbros.xserver.extensions;

import com.pocketbros.xconnector.XInputStream;
import com.pocketbros.xconnector.XOutputStream;
import com.pocketbros.xserver.XClient;
import com.pocketbros.xserver.errors.XRequestError;

import java.io.IOException;

public interface Extension {
    String getName();

    byte getMajorOpcode();

    byte getFirstErrorId();

    byte getFirstEventId();

    void handleRequest(XClient client, XInputStream inputStream, XOutputStream outputStream) throws IOException, XRequestError;
}
