package com.mind.api.sdk;

import android.Manifest;
import android.app.Application;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraMetadata;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import androidx.annotation.MainThread;
import org.webrtc.Camera2Capturer;
import org.webrtc.Camera2Enumerator;
import org.webrtc.CameraVideoCapturer;
import org.webrtc.EglBase;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.VideoSource;

import java.util.UUID;

@MainThread
public class Camera {

    private final Application application;
    private final PeerConnectionFactory peerConnectionFactory;
    private final EglBase.Context eglBaseContext;

    private SurfaceTextureHelper surfaceTextureHelper;
    private Camera2Capturer cameraCapturer;
    private VideoSource videoSource;

    private int facing = CameraMetadata.LENS_FACING_FRONT;
    private int width = 640;
    private int height = 480;
    private int fps = 30;

    private int acquisitions;

    Camera(Application application, PeerConnectionFactory peerConnectionFactory, EglBase.Context eglBaseContext) {
        this.application = application;
        this.peerConnectionFactory = peerConnectionFactory;
        this.eglBaseContext = eglBaseContext;
    }

    @Deprecated
    Camera(Application application, PeerConnectionFactory peerConnectionFactory, EglBase.Context eglBaseContext, int facing) {
        this.application = application;
        this.peerConnectionFactory = peerConnectionFactory;
        this.eglBaseContext = eglBaseContext;
        this.facing = facing;
    }

    public void setFacing(int facing) {
        if (facing != CameraMetadata.LENS_FACING_FRONT && facing != CameraMetadata.LENS_FACING_BACK) {
            throw new IllegalArgumentException("Invalid facing value: " + facing);
        }
        if (this.facing != facing) {
            this.facing = facing;
            if (acquisitions > 0) {
                cameraCapturer.switchCamera(new CameraVideoCapturer.CameraSwitchHandler() {

                    @Override
                    public void onCameraSwitchDone(boolean facingFront) {
                        new Handler(Looper.getMainLooper()).post(() -> { // TODO: Main looper shouldn't be used directly
                            if (Camera.this.facing != (facingFront ? CameraMetadata.LENS_FACING_FRONT : CameraMetadata.LENS_FACING_BACK) && cameraCapturer != null) {
                                cameraCapturer.switchCamera(this);
                            }
                        });
                    }

                    @Override
                    public void onCameraSwitchError(String errorDescription) {}

                });
            }
        }
    }

    public void setResolution(int width, int height) {
        if (width <= 0) {
            throw new IllegalArgumentException("Invalid width value: " + width);
        }
        if (height <= 0) {
            throw new IllegalArgumentException("Invalid height value: " + height);
        }
        if (this.width != width || this.height != height) {
            this.width = width;
            this.height = height;
            if (acquisitions > 0) {
                cameraCapturer.changeCaptureFormat(width, height, fps);
            }
        }
    }

    public void setFps(int fps) {
        if (fps <= 0) {
            throw new IllegalArgumentException("Invalid fps value: " + height);
        }
        if (this.fps != fps) {
            this.fps = fps;
            if (acquisitions > 0) {
                cameraCapturer.changeCaptureFormat(width, height, fps);
            }
        }
    }

    void acquire() {
        if (acquisitions == 0) {
            if (application.checkPermission(Manifest.permission.CAMERA, android.os.Process.myPid(), Process.myUid()) == PackageManager.PERMISSION_GRANTED) {
                surfaceTextureHelper = SurfaceTextureHelper.create(UUID.randomUUID().toString(), eglBaseContext);
                cameraCapturer = new Camera2Capturer(application, findCamera(), null);
                videoSource = peerConnectionFactory.createVideoSource(false);
                cameraCapturer.initialize(surfaceTextureHelper, application, videoSource.getCapturerObserver());
                cameraCapturer.startCapture(width, height, fps);
            }
        }
        acquisitions++;
    }

    void release() {
        if (acquisitions == 0) {
            throw new IllegalStateException(getClass().getSimpleName() + " should be acquired first");
        }
        acquisitions--;
        if (acquisitions == 0) {
            if (cameraCapturer != null) {
                cameraCapturer.dispose();
                cameraCapturer = null;
                videoSource.dispose();
                videoSource = null;
                surfaceTextureHelper.dispose();
                surfaceTextureHelper = null;
            }
        }
    }

    VideoSource getVideoSource() {
        return videoSource;
    }

    private String findCamera() {
        Camera2Enumerator cameraEnumerator = new Camera2Enumerator(application);
        String[] ids = cameraEnumerator.getDeviceNames();
        for (String id : ids) {
            if (facing == CameraMetadata.LENS_FACING_FRONT && cameraEnumerator.isFrontFacing(id) || facing == CameraMetadata.LENS_FACING_BACK && cameraEnumerator.isBackFacing(id)) {
                return id;
            }
        }
        throw new RuntimeException("Camera with facing " + (facing == CameraMetadata.LENS_FACING_FRONT? "front" : "back") + " not found");
    }

}
