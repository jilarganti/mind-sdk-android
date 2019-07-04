package com.mind.api.sdk;

import android.support.annotation.AnyThread;

@AnyThread
public class MediaDeviceRegistry {

    private final Camera frontCamera;
    private final Camera backCamera;
    private final Microphone microphone;

    MediaDeviceRegistry(Camera frontCamera, Camera backCamera, Microphone microphone) {
        this.frontCamera = frontCamera;
        this.backCamera = backCamera;
        this.microphone = microphone;
    }

    public Camera getFrontCamera() {
        return frontCamera;
    }

    public Camera getBackCamera() {
        return backCamera;
    }

    public Microphone getMicrophone() {
        return microphone;
    }

}
