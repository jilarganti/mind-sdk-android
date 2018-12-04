package com.mind.api.sdk;

import android.content.Context;
import android.util.Log;

import org.webrtc.VideoCapturer;

import java.util.concurrent.TimeUnit;

import io.reactivex.Observable;
import io.reactivex.Observer;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;

class WebRtcPublication
{
    private static final String TAG = "mind.WebRtcPublication";

    private Connection connection;
    private String url;
    private String token;

    WebRtcPublication(String url, String token)
    {
        this.url = url;
        this.token = token;
    }

    Observable<Void> open(Context context, StreamingMode mode, VideoCapturer videoCapturer)
    {
        return openInternal(0, context, mode, videoCapturer);
    }

    Observable<Void> openInternal(int initialRecoverDelay, Context context, StreamingMode mode, VideoCapturer videoCapturer)
    {
        return new Observable<Void>()
        {
            private transient int recoverDelay = initialRecoverDelay;

            @Override
            protected void subscribeActual(Observer<? super Void> observer)
            {
                if (connection == null)
                {
                    connection = new Connection(context);
                }
                else if(mode.isVideo() && videoCapturer != null && videoCapturer.equals(connection.getVideoCapturer()))
                {
                    throw new RuntimeException("Please pass a new instance of VideoCapturer every time you call a method Participant.setMediaStream");
                }
                else
                {
                    connection.stop();
                }
                connection.setStateChangeCallback((id, state, error) ->
                {
                    Log.d(TAG, "State: " + state);
                    switch (state)
                    {
                        case RUNNING:
                            observer.onNext(null);
                            recoverDelay = 0;
                            break;
                        case CONNECTING_FAILED:
                        case RUNNING_FAILED:
                            recoverDelay = Math.min(recoverDelay + 1, 10);
                            Log.w(TAG, "WebRTC publication to `" + url + "` failed, but it will be recovered in " + recoverDelay + " seconds");
                            close();
                            openInternal(recoverDelay, context, mode, videoCapturer).delaySubscription(recoverDelay, TimeUnit.SECONDS).subscribe();
                            break;
                    }
                });
                connection.enableAudioVideo(mode);
                connection.setVideoCapture(videoCapturer);
                connection.start(url, token, Connection.PubSubPattern.PUBLISH);
            }
        }.subscribeOn(Schedulers.newThread()).observeOn(AndroidSchedulers.mainThread());
    }

    void close()
    {
        if (connection != null && connection.getState() != Connection.State.IDLE)
        {
            connection.stop();
        }
    }
}
