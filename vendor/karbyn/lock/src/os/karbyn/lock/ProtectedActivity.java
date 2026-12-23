package os.karbyn.lock;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

/** Stays empty until the app is unlocked. */
public abstract class ProtectedActivity extends Activity {
    private boolean started;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Nobody may lay a window over this one to steal taps.
        getWindow().setHideOverlayWindows(true);
    }

    @Override
    protected void onStart() {
        super.onStart();
        started = true;
        View content = findViewById(android.R.id.content);
        content.setVisibility(View.INVISIBLE);
        LockedApp.of(this).lock().state(state -> {
            if (!started) {
                return;
            }
            if (state.locked) {
                startActivity(new Intent(this, LockActivity.class));
            } else {
                content.setVisibility(View.VISIBLE);
                onUnlocked();
            }
        });
    }

    @Override
    protected void onStop() {
        started = false;
        super.onStop();
    }

    /** Every time the screen becomes visible, after the password if there is one. */
    protected void onUnlocked() {}
}
