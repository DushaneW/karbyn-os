package os.karbyn.calls;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

import os.karbyn.calls.core.Relay;
import os.karbyn.calls.core.VoiceChanger;

final class Settings {
    private static final String RELAYS = "relays";
    private static final String VOICE = "voice";

    private final SharedPreferences preferences;

    Settings(Context context) {
        preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    /** One address per line. */
    String relays() {
        return preferences.getString(RELAYS, "");
    }

    /** Returns the first line that is not a relay address, or null after saving. */
    String setRelays(String text) {
        StringBuilder saved = new StringBuilder();
        for (String line : text.split("\\s+")) {
            if (line.isEmpty()) {
                continue;
            }
            Relay relay = Relay.parse(line);
            if (relay == null) {
                return line;
            }
            saved.append(relay).append('\n');
        }
        preferences.edit().putString(RELAYS, saved.toString()).apply();
        return null;
    }

    boolean uses(Relay relay) {
        for (Relay own : parsed()) {
            if (own.toString().equals(relay.toString())) {
                return true;
            }
        }
        return false;
    }

    /** A new random choice for every call. Returns null when there is no relay. */
    Relay chooseRelay() {
        List<Relay> relays = parsed();
        return relays.isEmpty() ? null : relays.get(new SecureRandom().nextInt(relays.size()));
    }

    private List<Relay> parsed() {
        List<Relay> relays = new ArrayList<>();
        for (String line : relays().split("\n")) {
            Relay relay = Relay.parse(line);
            if (relay != null) {
                relays.add(relay);
            }
        }
        return relays;
    }

    VoiceChanger.Mode voice() {
        return VoiceChanger.Mode.valueOf(
                preferences.getString(VOICE, VoiceChanger.Mode.OFF.name()));
    }

    void setVoice(VoiceChanger.Mode mode) {
        preferences.edit().putString(VOICE, mode.name()).apply();
    }
}
