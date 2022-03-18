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
    private final List<Accident> endedAccidents = new LinkedList<>();

    AccidentRegistry() {}

    void addMtid(String mtid) {
        mtids.put(mtid, System.currentTimeMillis());
    }

    void removeMtid(String mtid) {
        mtids.remove(mtid);
    }

    void registerAccident(String mtid) {
        if (mtids.containsKey(mtid) && System.currentTimeMillis() - mtids.get(mtid) > 3000) {
            Accident accident = accidents.get(mtid);
            if (accident != null) {
                if (accident.prolong()) {
                    return;
                } else {
                    endedAccidents.add(accident);
                }
            }
            accidents.put(mtid, new Accident(mtid));
        }
    }

    void report(DataChannel dataChannel) {
        for (Iterator<Map.Entry<String, Accident>> iterator = accidents.entrySet().iterator(); iterator.hasNext();) {
            Accident accident = iterator.next().getValue();
            if (accident.isEnded()) {
                endedAccidents.add(accident);
                iterator.remove();
            }
        }
        for (Accident accident : endedAccidents) {
            dataChannel.send(new DataChannel.Buffer(ByteBuffer.wrap(accident.toString().getBytes(StandardCharsets.UTF_8)), false));
        }
        endedAccidents.clear();
    }

}
