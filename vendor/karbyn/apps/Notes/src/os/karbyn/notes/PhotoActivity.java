package os.karbyn.notes;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.Toast;

import os.karbyn.lock.LockedApp;
import os.karbyn.lock.ProtectedActivity;

/** One photo of a note. */
public final class PhotoActivity extends ProtectedActivity {
    private static final String NOTE = "note";
    private static final String PHOTO = "photo";
    private static final int REQUEST_SAVE = 1;
    /** Enough to zoom in, and still fits into memory. */
    private static final int MAX_PIXELS = 4096;

    private String photo;
    private ZoomView view;
    private Uri target;

    static Intent intent(Context context, String note, String photo) {
        return new Intent(context, PhotoActivity.class).putExtra(NOTE, note).putExtra(PHOTO, photo);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.photo);
        photo = getIntent().getStringExtra(PHOTO);
        view = findViewById(R.id.photo);
        findViewById(R.id.save).setOnClickListener(v -> {
            LockedApp.of(this).expectResult();
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/jpeg")
                    .putExtra(Intent.EXTRA_TITLE, "photo.jpg"), REQUEST_SAVE);
        });
        findViewById(R.id.delete).setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage(R.string.delete_photo_question)
                .setPositiveButton(R.string.delete, (dialog, which) -> Notes.get(this)
                        .removePhoto(getIntent().getStringExtra(NOTE), photo, this::finish))
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    @Override
    protected void onUnlocked() {
        Notes notes = Notes.get(this);
        notes.photo(photo, MAX_PIXELS, picture -> {
            if (picture == null) {
                finish();
            } else {
                view.setImageBitmap(picture);
            }
        });
        if (target != null) {
            notes.export(photo, target, done -> Toast.makeText(this,
                    done ? R.string.saved : R.string.failed, Toast.LENGTH_LONG).show());
            target = null;
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == REQUEST_SAVE && result == RESULT_OK && data != null) {
            target = data.getData();
        }
    }
}
