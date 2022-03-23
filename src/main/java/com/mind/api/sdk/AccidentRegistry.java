package com.mind.api.sdk;

import org.webrtc.DataChannel;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

class AccidentRegistry {

    private final Map<String, Long> mtids = new HashMap<>();
    private final Map<String, Accident> accidents = new HashMap<>();
    private final List<String> messages = new LinkedList<>();

    AccidentRegistry() {}

    void addMtid(String mtid) {
        mtids.put(mtid, System.currentTimeMillis());
        messages.add("1:" + mtid + ":" + System.currentTimeMillis() + ":started");
    }

    void removeMtid(String mtid) {
        mtids.remove(mtid);
        messages.add("1:" + mtid + ":" + System.currentTimeMillis() + ":stopped");
    }

    void registerAccident(String mtid) {
        if (mtids.containsKey(mtid) && System.currentTimeMillis() - mtids.get(mtid) > 3000) {
            Accident accident = accidents.get(mtid);
            if (accident != null) {
                if (accident.prolong()) {
                    return;
                } else {
                    messages.add(accident.toString());
                }
            }
            accidents.put(mtid, new Accident(mtid));
        }
    }

    void report(DataChannel dataChannel) {
        for (Iterator<Map.Entry<String, Accident>> iterator = accidents.entrySet().iterator(); iterator.hasNext();) {
            Accident accident = iterator.next().getValue();
            if (accident.isEnded()) {
                messages.add(accident.toString());
                iterator.remove();
            }
        }
        for (String message : messages) {
            dataChannel.send(new DataChannel.Buffer(ByteBuffer.wrap(message.getBytes(StandardCharsets.UTF_8)), false));
        }
        messages.clear();
    }

}
