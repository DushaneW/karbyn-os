package os.karbyn.sms;

import android.app.Activity;
import android.os.Bundle;
import android.telephony.PhoneNumberUtils;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import os.karbyn.people.Avatar;
import os.karbyn.people.People;
import os.karbyn.people.Person;

/** Picks who gets the message: a person from the address book or any number. */
public final class NewMessageActivity extends Activity {
    private static final class Target {
        final String name;
        final String number;

        Target(String name, String number) {
            this.name = name;
            this.number = number;
        }
    }

    private final Adapter adapter = new Adapter();
    private List<Person> people = new ArrayList<>();
    private EditText search;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.new_message);
        search = findViewById(R.id.search);
        ListView list = findViewById(R.id.people);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, row, position, id) -> {
            startActivity(ChatActivity.intent(this, adapter.getItem(position).number));
            finish();
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                filter();
            }
        });
        search.requestFocus();
        Background.run(() -> People.load(getApplicationContext()), loaded -> {
            people = loaded;
            filter();
        });
    }

    private void filter() {
        String text = search.getText().toString();
        List<Target> targets = new ArrayList<>();
        String number = PhoneNumberUtils.stripSeparators(text);
        if (!number.isEmpty() && PhoneNumberUtils.isGlobalPhoneNumber(number)) {
            targets.add(new Target(null, number));
        }
        for (Person person : People.filter(people, text)) {
            for (String each : person.numbers) {
                targets.add(new Target(person.name, each));
            }
        }
        adapter.targets = targets;
        adapter.notifyDataSetChanged();
    }

    private final class Adapter extends BaseAdapter {
        private List<Target> targets = new ArrayList<>();

        @Override
        public int getCount() {
            return targets.size();
        }

        @Override
        public Target getItem(int position) {
            return targets.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View reused, ViewGroup parent) {
            View row = reused != null ? reused
                    : getLayoutInflater().inflate(R.layout.person, parent, false);
            Target target = getItem(position);
            row.<Avatar>findViewById(R.id.avatar).setName(target.name);
            row.<TextView>findViewById(R.id.name).setText(target.name != null ? target.name
                    : getString(R.string.send_to, target.number));
            TextView details = row.findViewById(R.id.details);
            details.setText(target.number);
            details.setVisibility(target.name == null ? View.GONE : View.VISIBLE);
            return row;
        }
    }
}
