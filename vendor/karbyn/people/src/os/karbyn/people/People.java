package os.karbyn.people;

import android.Manifest;
import android.content.ContentProviderOperation;
import android.content.ContentUris;
import android.content.Context;
import android.content.OperationApplicationException;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.RemoteException;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.CommonDataKinds.StructuredName;
import android.provider.ContactsContract.PhoneLookup;
import android.telephony.PhoneNumberUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads and changes the address book. For background threads. */
public final class People {
    private People() {}

    /** Everybody with a phone number, sorted by name. */
    public static List<Person> load(Context context) {
        Map<Long, Person> people = new LinkedHashMap<>();
        if (!mayRead(context)) {
            return new ArrayList<>();
        }
        try (Cursor c = context.getContentResolver().query(Phone.CONTENT_URI,
                new String[] {Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER}, null, null,
                Phone.SORT_KEY_PRIMARY + ", " + Phone.IS_SUPER_PRIMARY + " DESC")) {
            while (c != null && c.moveToNext()) {
                String number = c.getString(2);
                if (number == null) {
                    continue;
                }
                Person person = people.get(c.getLong(0));
                if (person == null) {
                    String name = c.getString(1);
                    person = new Person(c.getLong(0), name == null ? number : name);
                    people.put(person.id, person);
                }
                // Several accounts can hold the same number written differently.
                boolean known = false;
                for (String other : person.numbers) {
                    known |= PhoneNumberUtils.normalizeNumber(other)
                            .equals(PhoneNumberUtils.normalizeNumber(number));
                }
                if (!known) {
                    person.numbers.add(number);
                }
            }
        }
        return new ArrayList<>(people.values());
    }

    /** Returns null for strangers. */
    public static String nameOf(Context context, String number) {
        if (number == null || number.isEmpty() || !mayRead(context)) {
            return null;
        }
        try (Cursor c = context.getContentResolver().query(
                Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                new String[] {PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            return c != null && c.moveToFirst() ? c.getString(0) : null;
        }
    }

    /** Matches parts of a name, or digits of a number. */
    public static List<Person> filter(List<Person> people, String text) {
        String wanted = text.trim().toLowerCase(Locale.getDefault());
        String digits = PhoneNumberUtils.normalizeNumber(wanted);
        List<Person> found = new ArrayList<>();
        for (Person person : people) {
            boolean matches = person.name.toLowerCase(Locale.getDefault()).contains(wanted);
            for (String number : person.numbers) {
                matches |= !digits.isEmpty()
                        && PhoneNumberUtils.normalizeNumber(number).contains(digits);
            }
            if (matches) {
                found.add(person);
            }
        }
        return found;
    }

    /** Stored on this phone only. Returns whether it worked. */
    public static boolean add(Context context, String name, String number) {
        ArrayList<ContentProviderOperation> steps = new ArrayList<>();
        steps.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null).build());
        steps.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.DISPLAY_NAME, name).build());
        steps.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                .withValue(Phone.NUMBER, number)
                .withValue(Phone.TYPE, Phone.TYPE_MOBILE).build());
        try {
            context.getContentResolver().applyBatch(ContactsContract.AUTHORITY, steps);
            return true;
        } catch (OperationApplicationException | RemoteException | SecurityException e) {
            return false;
        }
    }

    public static void delete(Context context, Person person) {
        context.getContentResolver().delete(ContentUris.withAppendedId(
                ContactsContract.Contacts.CONTENT_URI, person.id), null, null);
    }

    private static boolean mayRead(Context context) {
        return context.checkSelfPermission(Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED;
    }
}
