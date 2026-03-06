package com.meekdev.openheads;

import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class VoiceChatIntegration implements VoicechatPlugin {

    public static final String MOD_ID = "openheads";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static VoicechatApi VOICECHAT_API;

    public static class AudioData {
        public double volume;
        public double pitch;
        public long timestamp;

        public AudioData(double volume, double pitch, long timestamp) {
            this.volume = volume;
            this.pitch = pitch;
            this.timestamp = timestamp;
        }

        public void update(double volume, double pitch, long timestamp) {
            this.volume = volume;
            this.pitch = pitch;
            this.timestamp = timestamp;
        }
    }

    public static final Map<UUID, AudioData> TALKING_PLAYERS = new ConcurrentHashMap<>();

    @Override
    public String getPluginId() {
        return MOD_ID;
    }

    @Override
    public void initialize(VoicechatApi api) {
        VOICECHAT_API = api;
        LOGGER.info("VoiceChat API initialized");
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(ClientReceiveSoundEvent.class, this::onClientReceiveSound);
    }

    private void onClientReceiveSound(ClientReceiveSoundEvent event) {
        short[] raw = event.getRawAudio();
        UUID uuid = event.getId();

        if (raw.length == 0) {
            TALKING_PLAYERS.remove(uuid);
            return;
        }

        double audioLevel = AudioUtils.calculateAudioLevel(raw);
        double pitch = FFTUtils.detectPitch(raw, 48000);

        updateAudioData(uuid, audioLevel, pitch);
        cleanupStaleEntries();
    }

    public static AudioData getAudioData(UUID playerUuid) {
        AudioData data = TALKING_PLAYERS.get(playerUuid);
        if (data == null) return null;

        if (System.currentTimeMillis() - data.timestamp > 150) {
            TALKING_PLAYERS.remove(playerUuid);
            return null;
        }

        return data;
    }

    public static void updateAudioData(UUID uuid, double volume, double pitch) {
        long timestamp = System.currentTimeMillis();
        TALKING_PLAYERS.compute(uuid, (id, existing) -> {
            if (existing == null) {
                return new AudioData(volume, pitch, timestamp);
            }
            existing.update(volume, pitch, timestamp);
            return existing;
        });
    }

    private void cleanupStaleEntries() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, AudioData>> iterator = TALKING_PLAYERS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, AudioData> entry = iterator.next();
            if (now - entry.getValue().timestamp > 500) {
                iterator.remove();
            }
        }
    }
}
