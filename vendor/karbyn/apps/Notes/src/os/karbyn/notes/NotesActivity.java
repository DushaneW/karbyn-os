package os.karbyn.notes;

import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import os.karbyn.lock.PasswordDialog;
import os.karbyn.lock.ProtectedActivity;
import os.karbyn.notes.store.Note;
import os.karbyn.notes.store.NoteStore;

/** All notes, newest first. */
public final class NotesActivity extends ProtectedActivity {
    private final Adapter adapter = new Adapter();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.notes);
        ListView list = findViewById(R.id.notes);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, row, position, id) ->
                startActivity(NoteActivity.intent(this, adapter.getItem(position).id)));
        findViewById(R.id.add).setOnClickListener(v ->
                startActivity(NoteActivity.intent(this, NoteStore.newId())));
        findViewById(R.id.menu).setOnClickListener(anchor -> {
            PopupMenu menu = new PopupMenu(this, anchor);
            menu.getMenu().add(R.string.change_password).setOnMenuItemClickListener(item -> {
                PasswordDialog.change(this);
                return true;
            });
            menu.show();
        });
    }

    @Override
    protected void onUnlocked() {
        Notes.get(this).list(notes -> {
            adapter.notes = notes == null ? new ArrayList<>() : notes;
            adapter.notifyDataSetChanged();
            findViewById(R.id.empty).setVisibility(adapter.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private final class Adapter extends BaseAdapter {
        private List<Note> notes = new ArrayList<>();

        @Override
        public int getCount() {
            return notes.size();
        }

        @Override
        public Note getItem(int position) {
            return notes.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View reused, ViewGroup parent) {
            View row = reused != null ? reused
                    : getLayoutInflater().inflate(R.layout.note_row, parent, false);
            Note note = getItem(position);
            String[] lines = note.text.trim().split("\n", 2);
            row.<TextView>findViewById(R.id.title).setText(
                    lines[0].isEmpty() ? getString(R.string.photo) : lines[0]);
            TextView more = row.findViewById(R.id.more);
            more.setText(lines.length > 1 ? lines[1].trim() : null);
            more.setVisibility(lines.length > 1 ? View.VISIBLE : View.GONE);
            row.<TextView>findViewById(R.id.date).setText(
                    DateUtils.getRelativeTimeSpanString(NotesActivity.this, note.time));
            ImageView thumbnail = row.findViewById(R.id.thumbnail);
            thumbnail.setVisibility(note.photos.isEmpty() ? View.GONE : View.VISIBLE);
            thumbnail.setImageBitmap(null);
            thumbnail.setTag(note.id);
            if (!note.photos.isEmpty()) {
                Notes.get(NotesActivity.this).thumbnail(note.photos.get(0), picture -> {
                    // The row may show another note by now.
                    if (note.id.equals(thumbnail.getTag())) {
                        thumbnail.setImageBitmap(picture);
                    }
                });
            }
            return row;
        }
    }
}
