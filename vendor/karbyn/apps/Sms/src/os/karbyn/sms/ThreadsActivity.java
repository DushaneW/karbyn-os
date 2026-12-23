package os.karbyn.sms;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.database.ContentObserver;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import os.karbyn.people.Avatar;

/** All conversations in normal SMS. */
public final class ThreadsActivity extends Activity {
    private final Adapter adapter = new Adapter();
    private final ContentObserver changes = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean self) {
            load();
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.threads);
        ListView list = findViewById(R.id.threads);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, row, position, id) ->
                startActivity(ChatActivity.intent(this, adapter.getItem(position).number)));
        findViewById(R.id.add).setOnClickListener(v ->
                startActivity(new Intent(this, NewMessageActivity.class)));
        findViewById(R.id.set_default).setOnClickListener(v -> startActivityForResult(
                getSystemService(RoleManager.class).createRequestRoleIntent(RoleManager.ROLE_SMS), 0));
    }

    @Override
    protected void onStart() {
        super.onStart();
        getContentResolver().registerContentObserver(Telephony.Sms.CONTENT_URI, true, changes);
        load();
    }

    @Override
    protected void onStop() {
        getContentResolver().unregisterContentObserver(changes);
        super.onStop();
    }

    private void load() {
        boolean usable = Store.isDefault(this);
        findViewById(R.id.setup).setVisibility(usable ? View.GONE : View.VISIBLE);
        findViewById(R.id.add).setVisibility(usable ? View.VISIBLE : View.GONE);
        if (!usable) {
            adapter.show(new ArrayList<>());
            findViewById(R.id.empty).setVisibility(View.GONE);
            return;
        }
        Background.run(() -> Store.conversations(getApplicationContext()), conversations -> {
            adapter.show(conversations);
            findViewById(R.id.empty).setVisibility(conversations.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private final class Adapter extends BaseAdapter {
        private List<Conversation> conversations = new ArrayList<>();

        void show(List<Conversation> conversations) {
            this.conversations = conversations;
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return conversations.size();
        }

        @Override
        public Conversation getItem(int position) {
            return conversations.get(position);
        }

        @Override
        public long getItemId(int position) {
            return conversations.get(position).thread;
        }

        @Override
        public View getView(int position, View reused, ViewGroup parent) {
            View row = reused != null ? reused
                    : getLayoutInflater().inflate(R.layout.person, parent, false);
            Conversation conversation = getItem(position);
            boolean unread = conversation.unread > 0;
            row.<Avatar>findViewById(R.id.avatar).setName(conversation.name);
            row.<TextView>findViewById(R.id.name).setText(conversation.title());
            TextView details = row.findViewById(R.id.details);
            details.setText(conversation.newest);
            details.setTextColor(getColor(unread ? R.color.text : R.color.text_secondary));
            TextView side = row.findViewById(R.id.side);
            side.setText(DateUtils.getRelativeTimeSpanString(ThreadsActivity.this, conversation.time));
            side.setTextColor(getColor(unread ? R.color.accent : R.color.text_secondary));
            return row;
        }
    }
}
