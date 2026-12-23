package os.karbyn.messages;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Collections;
import java.util.List;

import os.karbyn.lock.ProtectedActivity;
import os.karbyn.messages.protocol.Messenger;

/** One conversation. */
public final class ChatActivity extends ProtectedActivity {
    private static final String CONTACT = "contact";
    private static final int MENU_CONFIRM = 1;
    private static final int MENU_DELETE = 2;

    private static long visibleContact;

    private final Adapter adapter = new Adapter();
    private final Runnable reload = this::load;
    private long contactId;
    private Contact contact;
    private EditText input;
    private View send;
    private TextView hint;

    static Intent intent(Context context, long contact) {
        return new Intent(context, ChatActivity.class).putExtra(CONTACT, contact);
    }

    /** Main thread only. */
    static boolean isVisible(long contact) {
        return visibleContact == contact;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.chat);
        contactId = getIntent().getLongExtra(CONTACT, 0);
        input = findViewById(R.id.input);
        // Saved state is handed to the system in plain text.
        input.setSaveEnabled(false);
        send = findViewById(R.id.send);
        hint = findViewById(R.id.hint);
        ListView list = findViewById(R.id.messages);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            Message message = adapter.getItem(position);
            if (message.state == Message.FAILED && canSend()) {
                Repository.get(this).retry(contactId, message);
            }
        });
        send.setOnClickListener(v -> send());
        findViewById(R.id.menu).setOnClickListener(this::showMenu);
        findViewById(R.id.call).setOnClickListener(v -> call());
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                showHint();
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        recreate();
    }

    @Override
    protected void onStart() {
        super.onStart();
        Repository.get(this).addListener(reload);
    }

    @Override
    protected void onUnlocked() {
        visibleContact = contactId;
        load();
    }

    @Override
    protected void onStop() {
        visibleContact = 0;
        Repository.get(this).removeListener(reload);
        super.onStop();
    }

    private void load() {
        if (visibleContact != contactId) {
            // Still locked: something arrived behind the password screen.
            return;
        }
        Repository repository = Repository.get(this);
        repository.contact(contactId, loaded -> {
            if (loaded == null) {
                finish();
                return;
            }
            contact = loaded;
            this.<TextView>findViewById(R.id.name).setText(loaded.name);
            this.<TextView>findViewById(R.id.number).setText(loaded.number);
            showHint();
        });
        repository.messages(contactId, messages -> {
            adapter.messages = messages;
            adapter.notifyDataSetChanged();
        });
        repository.markRead(contactId);
        Notifications.cancel(this, contactId);
    }

    private void showHint() {
        String text = input.getText().toString();
        boolean fits = Messenger.fits(text);
        boolean confirmed = contact != null && contact.confirmed;
        findViewById(R.id.call).setVisibility(confirmed ? View.VISIBLE : View.GONE);
        send.setEnabled(confirmed && fits && !text.trim().isEmpty());
        if (contact != null && !confirmed) {
            hint.setText(getString(R.string.waiting, contact.name));
        } else if (!fits) {
            hint.setText(R.string.too_long);
        } else {
            hint.setText(text.isEmpty() ? null
                    : getString(R.string.sms_count, Messenger.maxSmsCount(text)));
        }
        hint.setVisibility(hint.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private boolean canSend() {
        if (checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
            return true;
        }
        requestPermissions(PairActivity.SMS_PERMISSIONS, 0);
        return false;
    }

    private void send() {
        if (canSend()) {
            Repository.get(this).send(contactId, input.getText().toString().trim());
            input.setText(null);
        }
    }

    private void call() {
        if (!canSend()) {
            return;
        }
        Repository.get(this).call(contactId, invite -> {
            if (invite == null) {
                Toast.makeText(this, R.string.call_setup, Toast.LENGTH_LONG).show();
            } else {
                startActivity(CallsApp.call(contact.name, invite));
            }
        });
    }

    private void showMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        if (contact != null && contact.confirmed) {
            popup.getMenu().add(0, MENU_CONFIRM, 0, R.string.confirm_again);
        }
        popup.getMenu().add(0, MENU_DELETE, 1, R.string.delete_person);
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == MENU_DELETE) {
                askDelete();
            } else if (canSend()) {
                Repository.get(this).sendConfirmation(contactId);
            }
            return true;
        });
        popup.show();
    }

    private void askDelete() {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.delete_question, contact.name))
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        Repository.get(this).deleteContact(contactId, this::finish))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static final class Adapter extends BaseAdapter {
        private List<Message> messages = Collections.emptyList();

        @Override
        public int getCount() {
            return messages.size();
        }

        @Override
        public Message getItem(int position) {
            return messages.get(position);
        }

        @Override
        public long getItemId(int position) {
            return messages.get(position).id;
        }

        @Override
        public boolean hasStableIds() {
            return true;
        }

        @Override
        public View getView(int position, View reused, ViewGroup parent) {
            Context context = parent.getContext();
            LinearLayout row = (LinearLayout) (reused != null ? reused
                    : LayoutInflater.from(context).inflate(R.layout.message, parent, false));
            Message message = getItem(position);
            TextView text = row.findViewById(R.id.text);
            TextView details = row.findViewById(R.id.details);
            boolean outgoing = message.outgoing();
            boolean unreadable = message.state == Message.UNREADABLE;
            row.setGravity(outgoing ? Gravity.END : Gravity.START);
            text.setText(unreadable ? context.getString(R.string.unreadable)
                    : message.state == Message.CALL_SENT ? context.getString(R.string.call_sent)
                    : message.state == Message.CALL_RECEIVED ? context.getString(R.string.call_received)
                    : message.text);
            text.setTextColor(context.getColor(outgoing ? R.color.on_accent
                    : unreadable ? R.color.text_secondary : R.color.text));
            text.setBackgroundResource(outgoing ? R.drawable.bubble_outgoing : R.drawable.bubble_incoming);
            boolean failed = message.state == Message.FAILED;
            details.setTextColor(context.getColor(failed ? R.color.error : R.color.text_secondary));
            details.setText(failed ? context.getString(R.string.failed)
                    : message.state == Message.SENDING ? context.getString(R.string.sending)
                    : DateUtils.formatDateTime(context, message.time, DateUtils.isToday(message.time)
                            ? DateUtils.FORMAT_SHOW_TIME
                            : DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME
                                    | DateUtils.FORMAT_ABBREV_ALL));
            return row;
        }
    }
}
