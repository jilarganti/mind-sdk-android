package com.mind.api.sdk;

import org.json.JSONException;
import org.json.JSONObject;

public class Message {

    static Message fromDTO(JSONObject dto) throws JSONException {
        return new Message(dto.getString("id"), dto.getString("sentTo"), dto.getString("sentBy"), dto.getLong("sentAt"), dto.getString("text"), dto.getBoolean("persistent"));
    }

    private String id;
    private String sentTo;
    private String sentBy;
    private long sentAt;
    private String text;
    private boolean persistent;

    private Message(String id, String sentTo, String sentBy, long sentAt, String text, boolean persistent) {
        this.id = id;
        this.sentTo = sentTo;
        this.sentBy = sentBy;
        this.sentAt = sentAt;
        this.text = text;
        this.persistent = persistent;
    }

    public String getId() {
        return id;
    }

    public String getSentTo() {
        return sentTo;
    }

    public String getSentBy() {
        return sentBy;
    }

    public long getSentAt() {
        return sentAt;
    }

    public String getText() {
        return text;
    }

    public boolean isPersistent() {
        return persistent;
    }

}
