package com.mind.api.sdk;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Objects;

class ParticipantMedia {

    static ParticipantMedia fromJSON(JSONObject json) throws JSONException {
        return new ParticipantMedia(json.getBoolean("audio"), json.getBoolean("video"));
    }

    private final boolean audio;
    private final boolean video;

    private ParticipantMedia(boolean audio, boolean video) {
        this.audio = audio;
        this.video = video;
    }

    public boolean isAudio() {
        return audio;
    }

    public boolean isVideo() {
        return video;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) return true;
        if (object == null || getClass() != object.getClass()) return false;
        ParticipantMedia that = (ParticipantMedia) object;
        return audio == that.audio && video == that.video;
    }

    @Override
    public int hashCode() {
        return Objects.hash(audio, video);
    }

}
