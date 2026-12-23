package os.karbyn.home;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Knows which apps have a notification waiting. It looks only at who has posted something, never at
 * what it says, and this app has no internet access.
 */
public final class Dots extends NotificationListenerService {
    private static Set<String> waiting = Collections.emptySet();
    private static Runnable listener;

    private final Handler main = new Handler(Looper.getMainLooper());

    static ComponentName component(Context context) {
        return new ComponentName(context, Dots.class);
    }

    /** Main thread only. */
    static boolean isWaiting(App app) {
        return waiting.contains(key(app.component.getPackageName(), app.user));
    }

    /** Main thread only. */
    static void setListener(Runnable changed) {
        listener = changed;
    }

    @Override
    public void onListenerConnected() {
        update();
    }

    @Override
    public void onListenerDisconnected() {
        publish(Collections.emptySet());
    }

    @Override
    public void onNotificationPosted(StatusBarNotification notification) {
        update();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification notification) {
        update();
    }

    @Override
    public void onNotificationRankingUpdate(RankingMap ranking) {
        update();
    }

    private void update() {
        StatusBarNotification[] active;
        try {
            active = getActiveNotifications();
        } catch (SecurityException e) {
            // The access was taken away a moment ago.
            return;
        }
        if (active == null) {
            return;
        }
        RankingMap ranking = getCurrentRanking();
        Set<String> found = new HashSet<>();
        for (StatusBarNotification notification : active) {
            Ranking rank = new Ranking();
            boolean ongoing = (notification.getNotification().flags
                    & (Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE)) != 0;
            if (!ongoing && (!ranking.getRanking(notification.getKey(), rank)
                    || rank.canShowBadge())) {
                found.add(key(notification.getPackageName(), notification.getUser()));
            }
        }
        publish(found);
    }

    private void publish(Set<String> found) {
        main.post(() -> {
            if (!found.equals(waiting)) {
                waiting = found;
                if (listener != null) {
                    listener.run();
                }
            }
        });
    }

    private static String key(String packageName, UserHandle user) {
        return packageName + "/" + user.hashCode();
    }
}
