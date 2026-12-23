package os.karbyn.messages;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;

import java.util.Collections;
import java.util.List;

import os.karbyn.lock.PasswordDialog;
import os.karbyn.lock.ProtectedActivity;

/** The list of paired people. */
public final class MainActivity extends ProtectedActivity {
    private final Adapter adapter = new Adapter();
    private final Runnable reload = this::load;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.main);
        ListView list = findViewById(R.id.contacts);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) ->
                startActivity(ChatActivity.intent(this, id)));
        findViewById(R.id.menu).setOnClickListener(this::showMenu);
        findViewById(R.id.add).setOnClickListener(v ->
                startActivity(new Intent(this, PairActivity.class)));
    }

    @Override
    protected void onStart() {
        super.onStart();
        Repository.get(this).addListener(reload);
    }

    @Override
    protected void onUnlocked() {
        load();
    }

    @Override
    protected void onStop() {
        Repository.get(this).removeListener(reload);
        super.onStop();
    }

    private void showMenu(View anchor) {
        Repository.get(this).state(state -> {
            PopupMenu menu = new PopupMenu(this, anchor);
            if (state.hasPassword) {
                menu.getMenu().add(R.string.change_password).setOnMenuItemClickListener(item -> {
                    PasswordDialog.change(this);
                    return true;
                });
                menu.getMenu().add(R.string.remove_password).setOnMenuItemClickListener(item -> {
                    PasswordDialog.remove(this,
                            () -> Repository.get(this).removePassword(() -> { }));
                    return true;
                });
            } else {
                menu.getMenu().add(R.string.set_password).setOnMenuItemClickListener(item -> {
                    PasswordDialog.set(this);
                    return true;
                });
            }
            menu.show();
        });
    }

    private void load() {
        Repository.get(this).contacts(contacts -> {
            adapter.contacts = contacts;
            adapter.notifyDataSetChanged();
            findViewById(R.id.empty).setVisibility(contacts.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private static final class Adapter extends BaseAdapter {
        private List<Contact> contacts = Collections.emptyList();

        @Override
        public int getCount() {
            return contacts.size();
        }

        @Override
        public Contact getItem(int position) {
            return contacts.get(position);
        }

        @Override
        public long getItemId(int position) {
            return contacts.get(position).id;
        }

        @Override
        public View getView(int position, View reused, ViewGroup parent) {
            View row = reused != null ? reused : LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.contact, parent, false);
            Contact contact = getItem(position);
            TextView unread = row.findViewById(R.id.unread);
            row.<TextView>findViewById(R.id.name).setText(contact.name);
            row.<TextView>findViewById(R.id.number).setText(contact.number);
            unread.setText(String.format("%d", contact.unread));
            unread.setVisibility(contact.unread > 0 ? View.VISIBLE : View.GONE);
            return row;
        }
    }
}
