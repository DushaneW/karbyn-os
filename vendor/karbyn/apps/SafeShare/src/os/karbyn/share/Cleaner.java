package os.karbyn.share;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.media.ExifInterface;
import android.media.MediaMetadataRetriever;
import android.media.ThumbnailUtils;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.util.Log;
import android.util.Size;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import os.karbyn.share.clean.Chunks;
import os.karbyn.share.clean.Jpeg;

/** Makes a clean copy of one file and says what was hidden in the original. */
final class Cleaner {
    static final class Result {
        /** Null when there is no copy. */
        File copy;
        String type;
        Bitmap preview;
        final List<String> notes = new ArrayList<>();
    }

    private static final String TAG = "KarbynSafeShare";
    private static final int MAX_IMAGE_BYTES = 100 << 20;
    private static final int PREVIEW_PIXELS = 300;
    private static final Set<String> IMAGE_BRANDS = new HashSet<>(Arrays.asList(
            "heic", "heix", "heim", "heis", "mif1", "msf1", "avif", "avis"));

    private final Context context;
    private final ContentResolver resolver;
    private final File directory;

    Cleaner(Context context) {
        this.context = context;
        resolver = context.getContentResolver();
        directory = CleanFiles.createDirectory(context);
    }

    /** Slow. The number makes the new name, which says nothing about the original. */
    Result clean(Uri source, int number) {
        Result result = new Result();
        try {
            byte[] start = start(source);
            String name = new String(start, StandardCharsets.ISO_8859_1);
            String brand = name.length() >= 12 && name.startsWith("ftyp", 4) ? name.substring(8, 12) : null;
            if (Jpeg.matches(start) || Chunks.isPng(start) || Chunks.isWebp(start)
                    || IMAGE_BRANDS.contains(brand)) {
                cleanImage(source, number, result);
            } else if (name.startsWith("%PDF-")) {
                cleanDocument(source, number, result);
            } else if (brand != null || name.startsWith("\u001aE\u00df\u00a3")) {
                cleanMovie(source, number, brand == null, result);
            } else {
                result.notes.add(context.getString(R.string.unsupported));
                return result;
            }
            result.notes.add(context.getString(R.string.name, displayName(source)));
        } catch (IOException | RuntimeException e) {
            // Broken or hostile files make the decoders of the system throw almost anything.
            Log.w(TAG, "cannot clean a file: " + e.getClass().getSimpleName());
            if (result.copy != null) {
                result.copy.delete();
                result.copy = null;
            }
            result.notes.clear();
            result.notes.add(context.getString(R.string.damaged));
        }
        return result;
    }

    private void cleanImage(Uri source, int number, Result result) throws IOException {
        byte[] original = read(source);
        findInImage(original, result.notes);
        ByteArrayOutputStream clean = new ByteArrayOutputStream(original.length);
        String extension;
        if (Chunks.isPng(original)) {
            Chunks.cleanPng(original, clean);
            extension = "png";
        } else if (Chunks.isWebp(original)) {
            Chunks.cleanWebp(original, clean);
            extension = "webp";
        } else if (Jpeg.matches(original)) {
            Jpeg.clean(original, clean);
            extension = "jpg";
        } else {
            // Nobody but the camera can read HEIC and AVIF everywhere, so the copy is a JPEG.
            ByteArrayOutputStream encoded = new ByteArrayOutputStream();
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(original)),
                    (decoder, info, from) -> decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE))
                    .compress(Bitmap.CompressFormat.JPEG, 95, encoded);
            Jpeg.clean(encoded.toByteArray(), clean);
            extension = "jpg";
        }
        if (result.notes.isEmpty() && original.length > clean.size()) {
            result.notes.add(context.getString(R.string.other,
                    Formatter.formatShortFileSize(context, original.length - clean.size())));
        }
        List<String> left = new ArrayList<>();
        findInImage(clean.toByteArray(), left);
        if (!left.isEmpty()) {
            throw new IOException("something is left");
        }
        result.copy = new File(directory, "image-" + number + "." + extension);
        result.type = "image/" + (extension.equals("jpg") ? "jpeg" : extension);
        try (OutputStream out = new FileOutputStream(result.copy)) {
            clean.writeTo(out);
        }
        result.preview = ThumbnailUtils.createImageThumbnail(
                result.copy, new Size(PREVIEW_PIXELS, PREVIEW_PIXELS), null);
    }

    private void cleanMovie(Uri source, int number, boolean webm, Result result) throws IOException {
        findInMovie(source, result.notes);
        result.copy = new File(directory, "video-" + number + (webm ? ".webm" : ".mp4"));
        result.type = webm ? "video/webm" : "video/mp4";
        Movies.clean(context, source, webm, result.copy);
        if (location(Uri.fromFile(result.copy)) != null) {
            throw new IOException("something is left");
        }
        result.preview = ThumbnailUtils.createVideoThumbnail(
                result.copy, new Size(PREVIEW_PIXELS, PREVIEW_PIXELS), null);
    }

    private void cleanDocument(Uri source, int number, Result result) throws IOException {
        // The system's PDF reader needs a real file, which the other app may not have.
        File original = new File(directory, "original");
        try (InputStream in = open(source)) {
            Files.copy(in, original.toPath());
            result.copy = new File(directory, "document-" + number + ".pdf");
            result.type = "application/pdf";
            Documents.clean(original, result.copy);
            result.notes.add(context.getString(R.string.pages));
        } finally {
            original.delete();
        }
    }

    private void findInImage(byte[] image, List<String> notes) {
        ExifInterface exif;
        try {
            exif = new ExifInterface(new ByteArrayInputStream(image));
        } catch (IOException e) {
            return;
        }
        float[] place = new float[2];
        if (exif.getLatLong(place)) {
            notes.add(context.getString(R.string.location,
                    String.format(Locale.ROOT, "%.4f, %.4f", place[0], place[1])));
        }
        note(notes, R.string.device, exif.getAttribute(ExifInterface.TAG_MAKE),
                exif.getAttribute(ExifInterface.TAG_MODEL));
        String taken = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
        note(notes, R.string.date, readable("yyyy:MM:dd HH:mm:ss", taken != null ? taken
                : exif.getAttribute(ExifInterface.TAG_DATETIME)));
        note(notes, R.string.author, exif.getAttribute(ExifInterface.TAG_ARTIST),
                exif.getAttribute(ExifInterface.TAG_COPYRIGHT));
    }

    private void findInMovie(Uri source, List<String> notes) throws IOException {
        note(notes, R.string.location, location(source));
        try (MediaMetadataRetriever movie = new MediaMetadataRetriever()) {
            movie.setDataSource(context, source);
            String date = movie.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE);
            // Dates count from 1904, so this is a file without one.
            if (date != null && !date.startsWith("1904")) {
                note(notes, R.string.date, readable("yyyyMMdd'T'HHmmss", date));
            }
            note(notes, R.string.author,
                    movie.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR),
                    movie.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST));
        }
    }

    private String location(Uri movie) throws IOException {
        try (MediaMetadataRetriever retriever = new MediaMetadataRetriever()) {
            retriever.setDataSource(context, movie);
            return retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION);
        }
    }

    private void note(List<String> notes, int label, String... values) {
        StringBuilder text = new StringBuilder();
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                text.append(text.length() == 0 ? "" : " ").append(value.trim());
            }
        }
        if (text.length() > 0) {
            notes.add(context.getString(label, text));
        }
    }

    /** Shows a date that the format does not fit as it is. */
    private String readable(String format, String date) {
        try {
            return date == null ? null : DateUtils.formatDateTime(context,
                    new SimpleDateFormat(format, Locale.ROOT).parse(date).getTime(),
                    DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_YEAR | DateUtils.FORMAT_SHOW_TIME);
        } catch (ParseException e) {
            return date;
        }
    }

    private byte[] start(Uri source) throws IOException {
        try (InputStream in = open(source)) {
            return in.readNBytes(32);
        }
    }

    private byte[] read(Uri source) throws IOException {
        try (InputStream in = open(source)) {
            byte[] data = in.readNBytes(MAX_IMAGE_BYTES);
            if (in.read() != -1) {
                throw new IOException("too large");
            }
            return data;
        }
    }

    /** Only what the other app could have opened itself. */
    private InputStream open(Uri source) throws IOException {
        InputStream in = !ContentResolver.SCHEME_CONTENT.equals(source.getScheme())
                || CleanFiles.isOurs(source) ? null : resolver.openInputStream(source);
        if (in == null) {
            throw new IOException("cannot be opened");
        }
        return in;
    }

    private String displayName(Uri source) {
        try (Cursor cursor = resolver.query(source,
                new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && cursor.getString(0) != null) {
                return cursor.getString(0);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "no name");
        }
        return String.valueOf(source.getLastPathSegment());
    }
}
