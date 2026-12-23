package os.karbyn.notes;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

import os.karbyn.lock.LockedApp;
import os.karbyn.lock.ProtectedActivity;
import os.karbyn.notes.store.Note;

/** One note. It is saved whenever the screen is left. */
public final class NoteActivity extends ProtectedActivity {
    private static final String ID = "id";
    private static final String CAMERA = "camera";
    private static final int REQUEST_PICK = 1;
    private static final int REQUEST_CAMERA = 2;
    private static final int MAX_PICKED = 20;

    /** Pictures that arrived while the app was locked. */
    private final List<Uri> waiting = new ArrayList<>();
    private EditText text;
    private LinearLayout photos;
    /** Null until it was loaded. */
    private Note note;
    private Uri camera;

    static Intent intent(Context context, String id) {
        return new Intent(context, NoteActivity.class).putExtra(ID, id);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.note);
        text = findViewById(R.id.text);
        photos = findViewById(R.id.photos);
        // Saved state is handed to the system in plain text.
        text.setSaveEnabled(false);
        findViewById(R.id.pick).setOnClickListener(v -> pick());
        findViewById(R.id.camera).setOnClickListener(v -> takePhoto());
        findViewById(R.id.delete).setOnClickListener(v -> askDelete());
        camera = state == null ? null : state.getParcelable(CAMERA, Uri.class);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putParcelable(CAMERA, camera);
    }

    @Override
    protected void onUnlocked() {
        String id = getIntent().getStringExtra(ID);
        Notes.get(this).note(id, loaded -> {
            // Photos may have been removed on their own screen, but text that is being written stays.
            if (note == null) {
                note = loaded != null ? loaded : new Note(id);
                text.setText(note.text);
                text.setSelection(text.length());
            } else if (loaded != null) {
                note.photos.clear();
                note.photos.addAll(loaded.photos);
            }
            showPhotos();
            addWaiting();
        });
    }

    @Override
    protected void onPause() {
        if (note != null && !note.text.equals(text.getText().toString())) {
            Notes.get(this).save(note, text.getText().toString());
        }
        super.onPause();
    }

    private void showPhotos() {
        photos.removeAllViews();
        for (String photo : note.photos) {
            ImageView view = (ImageView) getLayoutInflater().inflate(R.layout.thumbnail, photos, false);
            view.setOnClickListener(v -> startActivity(PhotoActivity.intent(this, note.id, photo)));
            Notes.get(this).thumbnail(photo, view::setImageBitmap);
            photos.addView(view);
        }
        findViewById(R.id.strip).setVisibility(note.photos.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void pick() {
        ask(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*")
                .putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, MAX_PICKED), REQUEST_PICK);
    }

    private void takePhoto() {
        camera = CameraFile.create(this);
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                .putExtra(MediaStore.EXTRA_OUTPUT, camera)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri(null, camera));
        ask(intent, REQUEST_CAMERA);
    }

    private void ask(Intent intent, int request) {
        try {
            LockedApp.of(this).expectResult();
            startActivityForResult(intent, request);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.failed, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK) {
            return;
        }
        if (request == REQUEST_CAMERA && camera != null) {
            waiting.add(camera);
            camera = null;
        } else if (request == REQUEST_PICK && data != null) {
            ClipData several = data.getClipData();
            for (int i = 0; several != null && i < several.getItemCount(); i++) {
                waiting.add(several.getItemAt(i).getUri());
            }
            if (several == null && data.getData() != null) {
                waiting.add(data.getData());
            }
        }
        // The photo picker can lie over this screen, which then never went away.
        if (note != null) {
            addWaiting();
        }
    }

    private void addWaiting() {
        if (waiting.isEmpty()) {
            return;
        }
        boolean picked = false;
        for (Uri photo : waiting) {
            picked |= !CameraFile.isOurs(photo);
            // The text goes with it, or a new note would be saved without.
            note.text = text.getText().toString();
            Notes.get(this).addPhoto(note, photo, done -> {
                if (!done) {
                    Toast.makeText(this, R.string.failed, Toast.LENGTH_LONG).show();
                }
                showPhotos();
            });
        }
        waiting.clear();
        if (picked) {
            Toast.makeText(this, R.string.original_stays, Toast.LENGTH_LONG).show();
        }
    }

    private void askDelete() {
        if (note == null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage(R.string.delete_question)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    Note deleted = note;
                    note = null;
                    Notes.get(this).delete(deleted, this::finish);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
