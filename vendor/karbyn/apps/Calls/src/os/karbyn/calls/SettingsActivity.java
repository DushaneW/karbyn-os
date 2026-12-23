package os.karbyn.calls;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;

/** The relay servers. */
public final class SettingsActivity extends Activity {
    private Settings settings;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.settings);
        settings = new Settings(this);
        EditText relays = findViewById(R.id.relays);
        TextView message = findViewById(R.id.message);
        if (state == null) {
            relays.setText(settings.relays().trim());
        }
        findViewById(R.id.save).setOnClickListener(v -> {
            String wrong = settings.setRelays(relays.getText().toString());
            message.setTextColor(getColor(wrong == null ? R.color.text : R.color.error));
            message.setText(wrong == null ? getString(R.string.saved)
                    : getString(R.string.relay_invalid, wrong));
        });
    }
}
