package com.mind.api.sdk;

import androidx.annotation.AnyThread;

@AnyThread
@Deprecated
public class MediaDeviceRegistry {

    private final Camera frontCamera;
    private final Camera backCamera;
    private final Microphone microphone;

    MediaDeviceRegistry(Camera frontCamera, Camera backCamera, Microphone microphone) {
        this.frontCamera = frontCamera;
        this.backCamera = backCamera;
        this.microphone = microphone;
    }

    /**
     * @deprecated Use {@link MindSDK#getCamera()} instead.
     */
    @Deprecated
    public Camera getFrontCamera() {
        return frontCamera;
    }

    /**
     * @deprecated Use {@link MindSDK#getCamera()} instead.
     */
    @Deprecated
    public Camera getBackCamera() {
        return backCamera;
    }

    /**
     * @deprecated Use {@link MindSDK#getMicrophone()} instead.
     */
    @Deprecated
    public Microphone getMicrophone() {
        return microphone;
    }

}
