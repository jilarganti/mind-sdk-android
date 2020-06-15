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
import org.webrtc.VideoTrack;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@MainThread
public class Camera implements MediaStreamVideoSupplier {

    private final Set<MediaStream> consumers = new HashSet<>();

    private final Application application;
    private final PeerConnectionFactory peerConnectionFactory;
    private final EglBase.Context eglBaseContext;

    private SurfaceTextureHelper surfaceTextureHelper;
    private Camera2Capturer cameraCapturer;
    private VideoSource videoSource;
    private VideoTrack videoTrack;

    private int facing = CameraMetadata.LENS_FACING_FRONT;
    private int width = 640;
    private int height = 480;
    private int fps = 30;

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
            if (cameraCapturer != null) {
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
            if (cameraCapturer != null) {
                cameraCapturer.changeCaptureFormat(width, height, fps);
            }
        }
    }

    public void setFps(int fps) {
        if (fps <= 0) {
            throw new IllegalArgumentException("Invalid fps value: " + fps);
        }
        if (this.fps != fps) {
            this.fps = fps;
            if (cameraCapturer != null) {
                cameraCapturer.changeCaptureFormat(width, height, fps);
            }
        }
    }

    void acquire() {
        if (application.checkPermission(Manifest.permission.CAMERA, android.os.Process.myPid(), Process.myUid()) == PackageManager.PERMISSION_GRANTED) {
            if (cameraCapturer == null) {
                surfaceTextureHelper = SurfaceTextureHelper.create(UUID.randomUUID().toString(), eglBaseContext);
                cameraCapturer = new Camera2Capturer(application, findCamera(), null);
                videoSource = peerConnectionFactory.createVideoSource(false);
                cameraCapturer.initialize(surfaceTextureHelper, application, videoSource.getCapturerObserver());
                cameraCapturer.startCapture(width, height, fps);
                videoTrack = peerConnectionFactory.createVideoTrack(UUID.randomUUID().toString(), videoSource);
                fireVideoTrack(videoTrack);
            }
        }
    }

    void release() {
        if (videoTrack != null) {
            fireVideoTrack(null);
            videoTrack.dispose();
            videoTrack = null;
            cameraCapturer.dispose();
            cameraCapturer = null;
            videoSource.dispose();
            videoSource = null;
            surfaceTextureHelper.dispose();
            surfaceTextureHelper = null;
        }
    }

    @Override
    public void addVideoConsumer(MediaStream consumer) {
        if (consumers.isEmpty()) {
            acquire();
        }
        if (consumers.add(consumer)) {
            consumer.setVideoTrack(videoTrack);
        }
    }

    @Override
    public void removeVideoConsumer(MediaStream consumer) {
        if (consumers.remove(consumer)) {
            consumer.setVideoTrack(null);
        }
        if (consumers.isEmpty()) {
            release();
        }
    }

    private void fireVideoTrack(VideoTrack videoTrack) {
        for (MediaStream consumer : consumers) {
            consumer.setVideoTrack(videoTrack);
        }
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
