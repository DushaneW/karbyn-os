package os.karbyn.share;

import android.app.Activity;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Cleans the files it is given, shows what was hidden in them and passes the copies on. */
public final class ShareActivity extends Activity {
    private static final int REQUEST_FILES = 1;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Cleaner.Result> clean = new ArrayList<>();
    private LinearLayout files;
    private TextView message;
    private View share;
    private View choose;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.share);
        files = findViewById(R.id.files);
        message = findViewById(R.id.message);
        share = findViewById(R.id.share);
        choose = findViewById(R.id.choose);
        choose.setOnClickListener(v -> choose());
        share.setOnClickListener(v -> share());
        worker.execute(() -> CleanFiles.deleteOld(getApplicationContext()));
        List<Uri> sent = sent(getIntent());
        if (!sent.isEmpty()) {
            clean(sent);
        }
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != REQUEST_FILES || result != RESULT_OK || data == null) {
            return;
        }
        ClipData several = data.getClipData();
        List<Uri> chosen = new ArrayList<>();
        for (int i = 0; several != null && i < several.getItemCount(); i++) {
            chosen.add(several.getItemAt(i).getUri());
        }
        if (several == null && data.getData() != null) {
            chosen.add(data.getData());
        }
        clean(chosen);
    }

    private static List<Uri> sent(Intent intent) {
        List<Uri> found = null;
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            Uri one = intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
            found = one == null ? null : Collections.singletonList(one);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction())) {
            found = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri.class);
        }
        return found == null ? Collections.emptyList() : found;
    }

    private void choose() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"image/*", "video/*", "application/pdf"})
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), REQUEST_FILES);
    }

    private void clean(List<Uri> sources) {
        files.removeAllViews();
        clean.clear();
        message.setText(R.string.cleaning);
        choose.setVisibility(View.GONE);
        share.setVisibility(View.GONE);
        worker.execute(() -> {
            Cleaner cleaner = new Cleaner(getApplicationContext());
            int number = 0;
            for (Uri source : sources) {
                number++;
                Cleaner.Result result = cleaner.clean(source, number);
                main.post(() -> show(result));
            }
            main.post(this::showDone);
        });
    }

    private void show(Cleaner.Result result) {
        View row = getLayoutInflater().inflate(R.layout.file, files, false);
        boolean cleaned = result.copy != null;
        ImageView preview = row.findViewById(R.id.preview);
        preview.setImageBitmap(result.preview);
        preview.setVisibility(result.preview == null ? View.GONE : View.VISIBLE);
        TextView title = row.findViewById(R.id.title);
        title.setText(cleaned ? R.string.removed : R.string.left_out);
        title.setTextColor(getColor(cleaned ? R.color.accent : R.color.error));
        row.<TextView>findViewById(R.id.notes).setText(TextUtils.join("\n", result.notes));
        files.addView(row);
        if (cleaned) {
            clean.add(result);
        }
    }

    private void showDone() {
        message.setText(clean.isEmpty() ? R.string.intro : R.string.visible);
        choose.setVisibility(View.VISIBLE);
        share.setVisibility(clean.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void share() {
        ArrayList<Uri> copies = new ArrayList<>();
        String type = clean.get(0).type;
        for (Cleaner.Result result : clean) {
            copies.add(CleanFiles.uri(result.copy));
            type = result.type.equals(type) ? type : "*/*";
        }
        Intent send = new Intent(copies.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE)
                .setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (copies.size() == 1) {
            send.putExtra(Intent.EXTRA_STREAM, copies.get(0));
        } else {
            send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, copies);
        }
        // Only addresses in the clip are opened to the receiving app.
        ClipData clip = ClipData.newRawUri(null, copies.get(0));
        for (Uri copy : copies.subList(1, copies.size())) {
            clip.addItem(new ClipData.Item(copy));
        }
        send.setClipData(clip);
        startActivity(Intent.createChooser(send, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,
                new ComponentName[] {getComponentName()}));
    }
}
