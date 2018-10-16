package com.mind.api.sdk;

public class Message
{
    private Conference conference;
    private String id;
    private String sentTo;
    //        this.sentBy = sentBy;
    //        this.sentAt = sentAt;
    private String text;
    private boolean persistent;

    public boolean isPersistent()
    {
        return persistent;
    }
}
