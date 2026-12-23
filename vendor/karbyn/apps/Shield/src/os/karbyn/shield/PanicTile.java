package os.karbyn.shield;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Emergency restart from the quick settings, also while the phone is locked. */
public final class PanicTile extends TileService {
    @Override
    public void onStartListening() {
        Tile tile = getQsTile();
        tile.setState(Panic.isAvailable(this) ? Tile.STATE_INACTIVE : Tile.STATE_UNAVAILABLE);
        tile.updateTile();
    }

    @Override
    public void onClick() {
        // A restart is as good as powering off here and does not need a screen.
        Panic.trigger(this, false);
    }
}
