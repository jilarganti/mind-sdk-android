package com.mind.api.sdk;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;
import org.webrtc.VideoCapturer;

import java.util.concurrent.TimeUnit;

import io.reactivex.Observable;
import io.reactivex.Observer;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;

import static com.mind.api.sdk.HttpHepler.doPost;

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

    Observable<Boolean> open(Context context, StreamingMode mode, VideoCapturer videoCapturer)
    {
        Log.d(TAG, "Open publication to `" + url + "`");
        return openInternal(0, context, mode, videoCapturer);
    }

    Observable<Boolean> openInternal(int initialRecoverDelay, Context context, StreamingMode mode, VideoCapturer videoCapturer)
    {
        Log.d(TAG, "Open publication internal to: " + url);
        return new Observable<Boolean>()
        {
            private transient int recoverDelay = initialRecoverDelay;

            @Override
            protected void subscribeActual(Observer<? super Boolean> observer)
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
                            observer.onNext(true);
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
                if(mode.isAudio() || mode.isVideo())
                {
                    connection.enableAudioVideo(mode);
                    connection.setVideoCapture(videoCapturer);
                    connection.start(url + "/publish", token, Connection.PubSubPattern.PUBLISH);
                }
                else
                {
                    sendUnpublish();
                    observer.onNext(true);
                }
            }
        }.subscribeOn(Schedulers.newThread()).observeOn(AndroidSchedulers.mainThread());
    }


    private void sendUnpublish()
    {
        Log.d(TAG, "Send unpublish");
        try
        {
            doPost(url + "/unpublish", token, new JSONObject());
        }
        catch (Exception e)
        {
            Log.d(TAG, "Unpublish error", e);
        }
    }

    void close()
    {
        Log.d(TAG, "Close publication");
        if (connection != null && connection.getState() != Connection.State.IDLE)
        {
            Log.d(TAG, "Close publication for connection: " + connection.getId());
            connection.stop();
        }
    }
}
