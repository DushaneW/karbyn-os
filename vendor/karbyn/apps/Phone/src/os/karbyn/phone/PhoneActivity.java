package os.karbyn.phone;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

import os.karbyn.people.Avatar;
import os.karbyn.people.People;
import os.karbyn.people.Person;

/** Keypad, recent calls and the address book. */
public final class PhoneActivity extends Activity {
    private static final int[] PAGES = {R.id.page_keypad, R.id.page_recent, R.id.page_people};
    private static final int[] TABS = {R.id.tab_keypad, R.id.tab_recent, R.id.tab_people};
    private static final String PAGE = "page";
    private static final int TONE_VOLUME = 60;
    /** Codes like *#*#4636#*#* are meant for apps and not for the network. */
    private static final String SECRET_START = "*#*#";
    private static final String SECRET_END = "#*#*";

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ContentObserver changes = new ContentObserver(main) {
        @Override
        public void onChange(boolean self) {
            load();
        }
    };
    private final Calls calls = new Calls();
    private final Book book = new Book();
    private List<Person> people = new ArrayList<>();
    private String typed = "";
    private TextView number;
    private TextView match;
    private EditText search;
    private ToneGenerator tones;
    private int page;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.phone);
        number = findViewById(R.id.number);
        match = findViewById(R.id.match);
        search = findViewById(R.id.search);
        for (int i = 0; i < TABS.length; i++) {
            int tab = i;
            findViewById(TABS[i]).setOnClickListener(v -> open(tab));
        }
        DialPad pad = findViewById(R.id.pad);
        pad.setListener(new DialPad.Listener() {
            @Override
            public void onKeyDown(char key) {
                setTyped(typed + key);
                play(key);
            }

            @Override
            public void onKeyUp() {
                if (tones != null) {
                    tones.stopTone();
                }
            }
        });
        pad.setOnLongZero(() -> setTyped(typed.substring(0, typed.length() - 1) + "+"));
        View delete = findViewById(R.id.delete);
        delete.setOnClickListener(v -> setTyped(typed.substring(0, Math.max(0, typed.length() - 1))));
        delete.setOnLongClickListener(v -> {
            setTyped("");
            return true;
        });
        findViewById(R.id.dial).setOnClickListener(v -> dialTyped());

        ListView recent = findViewById(R.id.calls);
        recent.setAdapter(calls);
        recent.setOnItemClickListener((parent, row, position, id) -> showOptions(row, calls.getItem(position)));
        ListView list = findViewById(R.id.people);
        list.setAdapter(book);
        list.setOnItemClickListener((parent, row, position, id) -> showOptions(row, book.getItem(position)));
        findViewById(R.id.add).setOnClickListener(v -> add(typed));
        findViewById(R.id.set_default).setOnClickListener(v -> startActivityForResult(
                getSystemService(RoleManager.class).createRequestRoleIntent(RoleManager.ROLE_DIALER), 0));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                book.show(People.filter(people, text.toString()));
            }
        });
        setTyped("");
        open(state == null ? 0 : state.getInt(PAGE));
        if (state == null) {
            read(getIntent());
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt(PAGE, page);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        read(intent);
    }

    /** Numbers from other apps are only filled in. The user has to press the button. */
    private void read(Intent intent) {
        if (intent.hasCategory(Intent.CATEGORY_APP_CONTACTS)) {
            open(2);
        } else if (CallLog.Calls.CONTENT_TYPE.equals(intent.getType())) {
            open(1);
        } else if (intent.getData() != null && "tel".equals(intent.getData().getScheme())) {
            setTyped(PhoneNumberUtils.stripSeparators(intent.getData().getSchemeSpecificPart()));
            open(0);
        } else if (Intent.ACTION_DIAL.equals(intent.getAction())) {
            open(0);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        boolean usable = getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_DIALER);
        findViewById(R.id.setup).setVisibility(usable ? View.GONE : View.VISIBLE);
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED) {
            getContentResolver().registerContentObserver(CallLog.Calls.CONTENT_URI, true, changes);
            getContentResolver().registerContentObserver(
                    ContactsContract.Contacts.CONTENT_URI, true, changes);
        }
        if (page == 1 && usable) {
            getSystemService(TelecomManager.class).cancelMissedCallsNotification();
        }
        load();
    }

    @Override
    protected void onStop() {
        getContentResolver().unregisterContentObserver(changes);
        if (tones != null) {
            tones.release();
            tones = null;
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }

    private void open(int page) {
        this.page = page;
        for (int i = 0; i < PAGES.length; i++) {
            findViewById(PAGES[i]).setVisibility(i == page ? View.VISIBLE : View.GONE);
            TextView tab = findViewById(TABS[i]);
            tab.setSelected(i == page);
            tab.setTextColor(getColor(i == page ? R.color.accent : R.color.text_secondary));
        }
    }

    private void load() {
        Context context = getApplicationContext();
        run(() -> PastCall.load(context), calls::show);
        run(() -> People.load(context), loaded -> {
            people = loaded;
            book.show(People.filter(people, search.getText().toString()));
            findViewById(R.id.no_people).setVisibility(people.isEmpty() ? View.VISIBLE : View.GONE);
            showMatch();
        });
    }

    private <T> void run(Supplier<T> step, Consumer<T> result) {
        if (worker.isShutdown()) {
            return;
        }
        worker.execute(() -> {
            T value = step.get();
            main.post(() -> {
                if (!isDestroyed()) {
                    result.accept(value);
                }
            });
        });
    }

    private void setTyped(String text) {
        typed = text;
        String shown = PhoneNumberUtils.formatNumber(typed, Locale.getDefault().getCountry());
        // Formatting swallows characters that belong to service codes.
        number.setText(shown == null || typed.contains("*") || typed.contains("#") ? typed : shown);
        findViewById(R.id.delete).setVisibility(typed.isEmpty() ? View.INVISIBLE : View.VISIBLE);
        showMatch();
        if (typed.startsWith(SECRET_START) && typed.endsWith(SECRET_END)
                && typed.length() > SECRET_START.length() + SECRET_END.length()) {
            String code = typed.substring(SECRET_START.length(), typed.length() - SECRET_END.length());
            typed = "";
            number.setText(null);
            try {
                getSystemService(TelephonyManager.class).sendDialerSpecialCode(code);
            } catch (SecurityException e) {
                Toast.makeText(this, R.string.not_default, Toast.LENGTH_LONG).show();
            }
        }
    }

    /** The first person whose number contains what was typed. */
    private void showMatch() {
        List<Person> found = typed.length() < 2 ? new ArrayList<>() : People.filter(people, typed);
        if (found.isEmpty()) {
            match.setText(null);
            match.setOnClickListener(null);
            return;
        }
        Person person = found.get(0);
        match.setText(person.name);
        match.setOnClickListener(v -> setTyped(PhoneNumberUtils.stripSeparators(person.numbers.get(0))));
    }

    private void play(char key) {
        AudioManager audio = getSystemService(AudioManager.class);
        if (audio.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) {
            return;
        }
        try {
            if (tones == null) {
                tones = new ToneGenerator(AudioManager.STREAM_DTMF, TONE_VOLUME);
            }
        } catch (RuntimeException e) {
            // No audio at the moment. The keys work without.
            return;
        }
        tones.startTone(key == '*' ? ToneGenerator.TONE_DTMF_S
                : key == '#' ? ToneGenerator.TONE_DTMF_P : ToneGenerator.TONE_DTMF_0 + key - '0', 150);
    }

    private void dialTyped() {
        if (typed.isEmpty()) {
            // Like other phones: the green button brings the last number back.
            if (calls.getCount() > 0 && calls.getItem(0).number != null) {
                setTyped(calls.getItem(0).number);
            }
            return;
        }
        call(typed);
        setTyped("");
    }

    private void call(String target) {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.CALL_PHONE}, 0);
            return;
        }
        getSystemService(TelecomManager.class).placeCall(Uri.fromParts("tel", target, null), new Bundle());
    }

    private void showOptions(View anchor, PastCall past) {
        PopupMenu popup = new PopupMenu(this, anchor);
        if (past.number != null) {
            addNumber(popup.getMenu(), past.number, false);
            if (past.name == null) {
                popup.getMenu().add(R.string.add_person).setOnMenuItemClickListener(item -> {
                    add(past.number);
                    return true;
                });
            }
        }
        popup.getMenu().add(R.string.delete_call).setOnMenuItemClickListener(item -> {
            run(() -> {
                past.delete(getApplicationContext());
                return true;
            }, done -> load());
            return true;
        });
        popup.show();
    }

    private void showOptions(View anchor, Person person) {
        PopupMenu popup = new PopupMenu(this, anchor);
        for (String each : person.numbers) {
            addNumber(popup.getMenu(), each, person.numbers.size() > 1);
        }
        popup.getMenu().add(R.string.delete_person).setOnMenuItemClickListener(item -> {
            new AlertDialog.Builder(this)
                    .setMessage(getString(R.string.delete_person_question, person.name))
                    .setPositiveButton(R.string.delete, (dialog, which) -> run(() -> {
                        People.delete(getApplicationContext(), person);
                        return true;
                    }, done -> load()))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return true;
        });
        popup.show();
    }

    private void addNumber(Menu menu, String target, boolean named) {
        String suffix = named ? " " + target : "";
        menu.add(getString(R.string.call) + suffix).setOnMenuItemClickListener(item -> {
            call(target);
            return true;
        });
        menu.add(getString(R.string.send_sms) + suffix).setOnMenuItemClickListener(item -> {
            startActivity(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", target, null)));
            return true;
        });
        menu.add(getString(R.string.copy) + suffix).setOnMenuItemClickListener(item -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(null, target));
            return true;
        });
    }

    private void add(String known) {
        View form = getLayoutInflater().inflate(R.layout.add_person, null);
        EditText name = form.findViewById(R.id.new_name);
        EditText target = form.findViewById(R.id.new_number);
        target.setText(known);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.add_person)
                .setView(form)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String chosen = name.getText().toString().trim();
            String digits = target.getText().toString().trim();
            if (chosen.isEmpty()) {
                name.setError(getString(R.string.name));
            } else if (PhoneNumberUtils.normalizeNumber(digits).isEmpty()) {
                target.setError(getString(R.string.number));
            } else {
                dialog.dismiss();
                run(() -> People.add(getApplicationContext(), chosen, digits), done -> {
                    if (!done) {
                        Toast.makeText(this, R.string.not_default, Toast.LENGTH_LONG).show();
                    }
                    load();
                });
            }
        });
        name.requestFocus();
    }

    private final class Calls extends BaseAdapter {
        private List<PastCall> shown = new ArrayList<>();

        void show(List<PastCall> calls) {
            shown = calls;
            notifyDataSetChanged();
            findViewById(R.id.no_calls).setVisibility(calls.isEmpty() ? View.VISIBLE : View.GONE);
        }

        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public PastCall getItem(int position) {
            return shown.get(position);
        }

        @Override
        public long getItemId(int position) {
            return shown.get(position).id;
        }

        @Override
        public View getView(int position, View reused, ViewGroup parent) {
            View row = reused != null ? reused
                    : getLayoutInflater().inflate(R.layout.person, parent, false);
            PastCall past = getItem(position);
            boolean missed = past.type == CallLog.Calls.MISSED_TYPE;
            row.<Avatar>findViewById(R.id.avatar).setName(past.name);
            TextView title = row.findViewById(R.id.name);
            title.setText(past.name != null ? past.name
                    : past.number != null ? past.number : getString(R.string.unknown));
            title.setTextColor(getColor(missed ? R.color.error : R.color.text));
            row.<TextView>findViewById(R.id.details).setText(missed ? R.string.missed
                    : past.type == CallLog.Calls.OUTGOING_TYPE ? R.string.outgoing
                    : past.type == CallLog.Calls.REJECTED_TYPE ? R.string.declined : R.string.incoming);
            row.<TextView>findViewById(R.id.side).setText(
                    DateUtils.getRelativeTimeSpanString(PhoneActivity.this, past.time));
            return row;
        }
    }

    private final class Book extends BaseAdapter {
        private List<Person> shown = new ArrayList<>();

        void show(List<Person> people) {
            shown = people;
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Person getItem(int position) {
            return shown.get(position);
        }

        @Override
        public long getItemId(int position) {
            return shown.get(position).id;
        }

        @Override
        public View getView(int position, View reused, ViewGroup parent) {
            View row = reused != null ? reused
                    : getLayoutInflater().inflate(R.layout.person, parent, false);
            Person person = getItem(position);
            row.<Avatar>findViewById(R.id.avatar).setName(person.name);
            row.<TextView>findViewById(R.id.name).setText(person.name);
            row.<TextView>findViewById(R.id.details).setText(String.join(", ", person.numbers));
            return row;
        }
    }
}
