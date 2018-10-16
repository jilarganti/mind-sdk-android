package com.mind.api.sdk;

public class Recording
{
    private ConferenceLayout layout;
    private boolean started;

    public Recording(ConferenceLayout layout, boolean started)
    {
        this.layout = layout;
        this.started = started;
    }

    public ConferenceLayout getLayout()
    {
        return layout;
    }

    public boolean isStarted()
    {
        return started;
    }

    @Override
    public boolean equals(Object o)
    {
        if (this == o)
            return true;
        if (o == null || getClass() != o.getClass())
            return false;

        Recording recording = (Recording) o;

        return started == recording.started;
    }
}
