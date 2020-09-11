# `class` MediaStream

MediaStream class is used for representing audio/video content which participants can send and receive. It can contain
one audio and one video only. There are two types of media streams: local and remote. The distinction is nominal —
still there is only one class to represent both of them.

Local media streams are created explicitly with a help of
[createMediaStream](MindSDK.md#static-createmediastreamaudiosupplier-videosupplier) method of [MindSDK](MindSDK.md)
class. They can contains audio/video from local suppliers only (such as [Microphone](Microphone.md) and
[Camera](Camera.md)). Local media streams are intended to be [streamed on behalf of the local
participant](Me.md#setmediastreamstream) only.

Remote media streams contain audio/video of remote participants or the conference. The primary and the secondary media
streams of any remote participant can be got with help of [getMediaStream](Participant.md#getmediastream) or
[getSecondaryMediaStream](Participant.md#getsecondarymediastream) methods of [Participant](Participant.md) class,
respectively. The media stream of the conference can be got with [getMediaStream](Conference.md#getmediastream) method
of [Conference](Conference.md) class.

Any media stream can be played with `Video` or `Audio` classes. Keep in mind that `Video` tries to play (tries to
consume) audio and video of the media stream, whereas `Audio` tries to play (tries to consumes) audio only of the media
stream. This means that if you want to play only audio of a remote media stream, it is better to play it with `Audio`
instead of playing it with invisible `Video` because the latter will force underlying WebRTC connection to receive and
decode both audio and video.

```java
Video myVideo = findViewById(R.id.myVideo);
Video participantVideo = findViewById(R.id.participantVideo);

Me me = conference.getMe();

// We assume that microphone and camera have been already acquired or will be acquired later
MediaStream myStream = MindSDK.createMediaStream(microphone, camera);
me.setMediaStream(myStream);
myVideo.setMediaStream(myStream);

Participant participant = conference.getParticipantById("<PARTICIPANT_ID>");
if (participant != null) {
    participantVideo.setMediaStream(participant.getMediaStream());
}

...

Audio conferenceAudio = new Audio();
conferenceAudio.setMediaStream(conference.getMediaStream());
```

## getAudioStatistics()

Returns the latest [audio statistics](MediaStreamAudioStatistics.md) of the media stream. The statistics consists of
instant and cumulative measures of the network connection which is currently used for transmitting the audio of the
media stream.

**Returns:**

&nbsp;&nbsp;&nbsp;&nbsp;The latest audio statistics of the media stream.

## getVideoStatistics()

Returns the latest [video statistics](MediaStreamVideoStatistics.md) of the media stream. The statistics consists of
instant and cumulative measures of the network connection which is currently used for transmitting the video of the
media stream.

**Returns:**

&nbsp;&nbsp;&nbsp;&nbsp;The latest video statistics of the media stream.
