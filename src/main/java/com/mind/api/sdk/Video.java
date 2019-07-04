package com.mind.api.sdk;

import android.content.Context;
import android.graphics.Point;
import android.support.annotation.UiThread;
import android.util.AttributeSet;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import org.webrtc.AudioTrack;
import org.webrtc.EglBase;
import org.webrtc.GlRectDrawer;
import org.webrtc.RendererCommon;
import org.webrtc.SurfaceEglRenderer;
import org.webrtc.ThreadUtils;
import org.webrtc.VideoFrame;
import org.webrtc.VideoSink;
import org.webrtc.VideoTrack;

public class Video extends SurfaceView implements SurfaceHolder.Callback, VideoSink, RendererCommon.RendererEvents, MediaStreamListener {

    private final RendererCommon.VideoLayoutMeasure videoLayoutMeasure = new RendererCommon.VideoLayoutMeasure();
    private final SurfaceEglRenderer eglRenderer;

    private int rotatedFrameWidth;
    private int rotatedFrameHeight;
    private MediaStream stream;

    @UiThread
    public Video(Context context) {
        this(context, null);
    }

    @UiThread
    public Video(Context context, AttributeSet attributes) {
        super(context, attributes);
        eglRenderer = new SurfaceEglRenderer(getId() == View.NO_ID ? "" : getResources().getResourceEntryName(getId()));
        getHolder().addCallback(this);
        getHolder().addCallback(eglRenderer);
    }

    /**
     * Sets {@code MediaStream} that should used as a source of audio and video for the {@code Video}. The {@code null}
     * value can be used for stopping playing previously set {@code MediaStream}.
     */
    @UiThread
    public void setMediaStream(MediaStream stream) {
        ThreadUtils.checkIsOnMainThread();
        if (this.stream != null) {
            if (this.stream.getVideoTrack() != null) {
                this.stream.getVideoTrack().removeSink(this);
            }
            if (this.stream.getAudioTrack() != null) {
                this.stream.getAudioTrack().setEnabled(false);
            }
            this.stream.removeListener(this);
        }
        if (stream == null) {
            release();
            this.stream = null;
        } else {
            if (this.stream == null) {
                prepare(MindSDK.getEglBaseContext());
            }
            stream.addListener(this);
            if (stream.getVideoTrack() != null) {
                stream.getVideoTrack().addSink(this);
            }
            if (stream.getAudioTrack() != null) {
                stream.getAudioTrack().setEnabled(true);
            }
            this.stream = stream;
        }
    }

    /**
     * Enables or disables video mirroring.
     */
    @UiThread
    public void setMirror(boolean mirror) {
        eglRenderer.setMirror(mirror);
    }

    /**
     * Configures how the video will fill the allowed layout area.
     */
    @UiThread
    public void setScalingType(RendererCommon.ScalingType scalingType) {
        ThreadUtils.checkIsOnMainThread();
        videoLayoutMeasure.setScalingType(scalingType);
        requestLayout();
    }

    @Override
    public void onAudioTrackReplaced(AudioTrack newAudioTrack, AudioTrack oldAudioTrack) {
        post(() -> {
            if (oldAudioTrack != null) {
                oldAudioTrack.setEnabled(false);
            }
            if (newAudioTrack != null) {
                newAudioTrack.setEnabled(true);
            }
        });
    }

    @Override
    public void onVideoTrackReplaced(VideoTrack newVideoTrack, VideoTrack oldVideoTrack) {
        post(() -> {
            if (oldVideoTrack != null) {
                oldVideoTrack.removeSink(Video.this);
            }
            if (newVideoTrack != null) {
                newVideoTrack.addSink(Video.this);
            }
        });
    }

    @Override
    public void onFrame(VideoFrame frame) {
        eglRenderer.onFrame(frame);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        ThreadUtils.checkIsOnMainThread();
        Point size = videoLayoutMeasure.measure(widthSpec, heightSpec, rotatedFrameWidth, rotatedFrameHeight);
        setMeasuredDimension(size.x, size.y);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        ThreadUtils.checkIsOnMainThread();
        eglRenderer.setLayoutAspectRatio((right - left) / (float) (bottom - top));
        getHolder().setSizeFromLayout();
    }

    @Override
    public void surfaceCreated(final SurfaceHolder holder) {
        ThreadUtils.checkIsOnMainThread();
        getHolder().setSizeFromLayout();
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {}

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}

    @Override
    public void onFirstFrameRendered() {}

    @Override
    public void onFrameResolutionChanged(int videoWidth, int videoHeight, int rotation) {
        post(() -> {
            rotatedFrameWidth = rotation == 0 || rotation == 180 ? videoWidth : videoHeight;
            rotatedFrameHeight = rotation == 0 || rotation == 180 ? videoHeight : videoWidth;
            getHolder().setSizeFromLayout();
            requestLayout();
        });
    }

    private void prepare(EglBase.Context sharedContext) {
        ThreadUtils.checkIsOnMainThread();
        rotatedFrameWidth = 0;
        rotatedFrameHeight = 0;
        eglRenderer.init(sharedContext, this, EglBase.CONFIG_PLAIN, new GlRectDrawer());
    }

    private void release() {
        eglRenderer.release();
    }

}
