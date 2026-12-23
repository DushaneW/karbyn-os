package os.karbyn.sms;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import android.telephony.PhoneNumberUtils;
import android.telephony.SmsMessage;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import os.karbyn.people.Avatar;
import os.karbyn.people.People;

/** One conversation in normal SMS. */
public final class ChatActivity extends Activity {
    private static final String NUMBER = "number";

    private static String visible;

    private final Adapter adapter = new Adapter();
    private final ContentObserver changes = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean self) {
            load();
        }
    };
    private String number;
    private EditText input;
    private View send;
    private TextView count;

    static Intent intent(Context context, String number) {
        return new Intent(context, ChatActivity.class).putExtra(NUMBER, number);
    }

    /** The recipient of an address like smsto:123?body=text, or null. */
    static String number(Uri target) {
        String rest = target.getSchemeSpecificPart();
        if (rest == null) {
            return null;
        }
        String number = PhoneNumberUtils.stripSeparators(rest.split("[?;,]", 2)[0]);
        return number.isEmpty() ? null : number;
    }

    /** Read from the background: a message that arrives in an open chat needs no notification. */
    static synchronized boolean isVisible(String number) {
        return visible != null && PhoneNumberUtils.normalizeNumber(visible)
                .equals(PhoneNumberUtils.normalizeNumber(number));
    }

    private static synchronized void setVisible(String number) {
        visible = number;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.chat);
        number = getIntent().getStringExtra(NUMBER);
        if (getIntent().getData() != null) {
            number = number(getIntent().getData());
        }
        if (number == null || !Store.isDefault(this)) {
            // The list explains how to make this the SMS app.
            startActivity(new Intent(this, ThreadsActivity.class));
            finish();
            return;
        }
        input = findViewById(R.id.input);
        send = findViewById(R.id.send);
        count = findViewById(R.id.count);
        ListView list = findViewById(R.id.messages);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, row, position, id) -> showOptions(row, adapter.getItem(position)));
        send.setOnClickListener(v -> send());
        findViewById(R.id.call).setOnClickListener(v ->
                startActivity(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))));
        findViewById(R.id.menu).setOnClickListener(this::showMenu);
        Intent secure = getPackageManager().getLaunchIntentForPackage("os.karbyn.messages");
        if (secure != null) {
            findViewById(R.id.warning).setOnClickListener(v -> startActivity(secure));
        }
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int before, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int after) {}

            @Override
            public void afterTextChanged(Editable text) {
                showCount();
            }
        });
        // Filled in, never sent, by links and other apps.
        String body = getIntent().getStringExtra("sms_body");
        if (state == null && body != null) {
            input.setText(body);
        }
        showCount();
        this.<TextView>findViewById(R.id.name).setText(number);
        Background.run(() -> People.nameOf(getApplicationContext(), number), name -> {
            this.<Avatar>findViewById(R.id.avatar).setName(name);
            if (name != null) {
                this.<TextView>findViewById(R.id.name).setText(name);
                this.<TextView>findViewById(R.id.number).setText(number);
            }
            findViewById(R.id.number).setVisibility(name == null ? View.GONE : View.VISIBLE);
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (isFinishing()) {
            return;
        }
        setVisible(number);
        getContentResolver().registerContentObserver(Telephony.Sms.CONTENT_URI, true, changes);
        load();
    }

    @Override
    protected void onStop() {
        setVisible(null);
        getContentResolver().unregisterContentObserver(changes);
        super.onStop();
    }

    private void load() {
        Context context = getApplicationContext();
        Background.run(() -> {
            long thread = Telephony.Threads.getOrCreateThreadId(context, number);
            Store.markRead(context, thread);
            return Store.messages(context, thread);
        }, adapter::show);
        Notifications.cancel(this, number);
    }

    private void showCount() {
        String text = input.getText().toString();
        send.setEnabled(!text.trim().isEmpty());
        int[] length = SmsMessage.calculateLength(text, false);
        // Every SMS after the first costs again.
        count.setText(length[0] > 1 ? length[0] + " SMS" : null);
        count.setVisibility(length[0] > 1 ? View.VISIBLE : View.GONE);
    }

    private void send() {
        String text = input.getText().toString().trim();
        Context context = getApplicationContext();
        Background.run(() -> Store.send(context, number, text));
        input.setText(null);
    }

    private void showOptions(View anchor, Sms message) {
        PopupMenu menu = new PopupMenu(this, anchor);
        Context context = getApplicationContext();
        if (message.type == Telephony.Sms.MESSAGE_TYPE_FAILED) {
            menu.getMenu().add(R.string.try_again).setOnMenuItemClickListener(item -> {
                Background.run(() -> {
                    Store.delete(context, message);
                    Store.send(context, number, message.text);
                });
                return true;
            });
        }
        menu.getMenu().add(R.string.copy).setOnMenuItemClickListener(item -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(null, message.text));
            return true;
        });
        menu.getMenu().add(R.string.delete_message).setOnMenuItemClickListener(item -> {
            Background.run(() -> Store.delete(context, message));
            return true;
        });
        menu.show();
    }

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(R.string.delete_chat).setOnMenuItemClickListener(item -> {
            Context context = getApplicationContext();
            new AlertDialog.Builder(this)
                    .setMessage(R.string.delete_chat_question)
                    .setPositiveButton(R.string.delete, (dialog, which) -> {
                        Background.run(() -> Store.deleteConversation(context,
                                Telephony.Threads.getOrCreateThreadId(context, number)));
                        finish();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return true;
        });
        menu.show();
    }

    private final class Adapter extends BaseAdapter {
        private List<Sms> messages = new ArrayList<>();

        void show(List<Sms> messages) {
            this.messages = messages;
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return messages.size();
        }

        @Override
        public Sms getItem(int position) {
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
            LinearLayout row = (LinearLayout) (reused != null ? reused
                    : getLayoutInflater().inflate(R.layout.message, parent, false));
            Sms message = getItem(position);
            boolean received = message.type == Telephony.Sms.MESSAGE_TYPE_INBOX;
            boolean failed = message.type == Telephony.Sms.MESSAGE_TYPE_FAILED;
            boolean sending = message.type == Telephony.Sms.MESSAGE_TYPE_OUTBOX
                    || message.type == Telephony.Sms.MESSAGE_TYPE_QUEUED;
            row.setGravity(received ? Gravity.START : Gravity.END);
            TextView text = row.findViewById(R.id.text);
            text.setText(message.text);
            text.setTextColor(getColor(received ? R.color.text : R.color.on_accent));
            text.setBackgroundResource(received ? R.drawable.bubble_incoming : R.drawable.bubble_outgoing);
            TextView details = row.findViewById(R.id.time);
            details.setTextColor(getColor(failed ? R.color.error : R.color.text_secondary));
            details.setText(failed ? getString(R.string.failed) : sending ? getString(R.string.sending)
                    : DateUtils.formatDateTime(ChatActivity.this, message.time,
                            DateUtils.isToday(message.time) ? DateUtils.FORMAT_SHOW_TIME
                                    : DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME
                                            | DateUtils.FORMAT_ABBREV_ALL));
            return row;
        }
    }
}
