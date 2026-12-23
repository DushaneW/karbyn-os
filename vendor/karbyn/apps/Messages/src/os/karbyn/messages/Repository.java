package os.karbyn.messages;

import android.content.Context;
import android.os.SystemClock;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import os.karbyn.common.Attempts;
import os.karbyn.lock.Lock;
import os.karbyn.lock.Worker;
import os.karbyn.messages.protocol.Messenger;
import os.karbyn.messages.protocol.NotPairedException;
import os.karbyn.messages.protocol.PairingException;

/**
 * The only access to messages and keys. Work runs on one background thread, every step in one
 * database transaction, and results are delivered on the main thread.
 */
final class Repository implements Lock {
    private static final String TAG = "KarbynMessages";
    private static final String OWN_NUMBER = "number";

    private static Repository instance;

    private final Context context;
    private final Worker worker = new Worker();
    private final List<Runnable> listeners = new ArrayList<>();
    private Database database;
    private Messenger messenger;

    interface Step<T> {
        T run() throws PairingException, NotPairedException;
    }

    /** A scanned invite that was accepted: show the answer to the other person. */
    static final class Accepted {
        final long contact;
        final byte[] answer;

        Accepted(long contact, byte[] answer) {
            this.contact = contact;
            this.answer = answer;
        }
    }

    private Repository(Context context) {
        this.context = context;
    }

    static synchronized Repository get(Context context) {
        if (instance == null) {
            instance = new Repository(context.getApplicationContext());
        }
        return instance;
    }

    /** Main thread only. The listener runs after every change. */
    void addListener(Runnable listener) {
        listeners.add(listener);
    }

    void removeListener(Runnable listener) {
        listeners.remove(listener);
    }

    @Override
    public void state(Consumer<State> result) {
        read(() -> new State(database.hasPassword(), database.isLocked()), result);
    }

    @Override
    public void unlock(char[] password, Consumer<Long> result) {
        read(() -> Attempts.check(database, password, SystemClock.elapsedRealtime(),
                database::unlock), result);
    }

    @Override
    public void setPassword(char[] password, Runnable done) {
        write(() -> {
            database.setPassword(password);
            Arrays.fill(password, '\0');
            return null;
        }, ignored -> done.run(), null);
    }

    void removePassword(Runnable done) {
        write(() -> {
            database.removePassword();
            return null;
        }, ignored -> done.run(), null);
    }

    /** Only the history. People and their keys stay. */
    @Override
    public void erase(Runnable done) {
        write(() -> {
            database.deleteHistory();
            Attempts.succeeded(database);
            return null;
        }, ignored -> done.run(), null);
    }

    /** The system starts the app again for the next SMS or when it is opened. */
    @Override
    public void close() {
        read(() -> database.hasPassword(), hasPassword -> {
            if (hasPassword) {
                worker.endProcessWhenIdle();
            }
        });
    }

    @Override
    public void cancelClose() {
        worker.cancelEnd();
    }

    @Override
    public int passwordHint() {
        return R.string.password_hint;
    }

    @Override
    public int eraseQuestion() {
        return R.string.delete_history;
    }

    void contacts(Consumer<List<Contact>> result) {
        read(() -> database.contacts(), result);
    }

    /** Delivers null when the contact was deleted. */
    void contact(long id, Consumer<Contact> result) {
        read(() -> find(id), result);
    }

    void messages(long contact, Consumer<List<Message>> result) {
        read(() -> database.messages(contact), result);
    }

    void ownNumber(Consumer<String> result) {
        read(this::ownNumber, result);
    }

    void setOwnNumber(String number, Runnable done) {
        write(() -> {
            database.put(OWN_NUMBER, number.getBytes(StandardCharsets.US_ASCII));
            return null;
        }, ignored -> done.run(), null);
    }

    void createInvite(Consumer<byte[]> result) {
        write(() -> messenger.createInvite(ownNumber()), result, null);
    }

    void acceptInvite(byte[] invite, String name, Consumer<Accepted> result, Runnable invalid) {
        write(() -> {
            Messenger.Accepted accepted = messenger.acceptInvite(invite, ownNumber());
            long contact = saveContact(accepted.peer, name, false);
            return new Accepted(contact, accepted.answer);
        }, result, invalid);
    }

    void finishPairing(byte[] answer, String name, Consumer<Long> result, Runnable invalid) {
        write(() -> {
            Messenger.Peer peer = messenger.finishPairing(answer);
            return saveContact(peer, name, true);
        }, contact -> {
            sendConfirmation(contact);
            result.accept(contact);
        }, invalid);
    }

    /** Can be repeated when the first confirmation got lost. */
    void sendConfirmation(long contactId) {
        write(() -> {
            Contact contact = find(contactId);
            return contact == null ? null
                    : new Outgoing(contact.number, messenger.confirmation(contact.peer), 0);
        }, this::transmit, null);
    }

    void send(long contactId, String text) {
        write(() -> {
            Contact contact = find(contactId);
            if (contact == null) {
                return null;
            }
            String sms = messenger.encryptText(contact.peer, text);
            return new Outgoing(contact.number, sms,
                    database.addMessage(contactId, Message.SENDING, text));
        }, this::transmit, null);
    }

    /** Sends an invite. Delivers null when calls are not set up. */
    void call(long contactId, Consumer<byte[]> result) {
        byte[][] invite = new byte[1][];
        write(() -> {
            Contact contact = find(contactId);
            invite[0] = contact == null ? null : CallsApp.createInvite(context);
            if (invite[0] == null) {
                return null;
            }
            String sms = messenger.encryptCall(contact.peer, invite[0]);
            database.addMessage(contactId, Message.CALL_SENT, "");
            return new Outgoing(contact.number, sms, 0);
        }, outgoing -> {
            transmit(outgoing);
            result.accept(invite[0]);
        }, null);
    }

    /** Encrypts the text again: a message key is never used for two SMS. */
    void retry(long contact, Message message) {
        write(() -> {
            database.deleteMessage(message.id);
            return null;
        }, ignored -> send(contact, message.text), null);
    }

    void setSendResult(long message, boolean sent, Runnable done) {
        write(() -> {
            database.setSendResult(message, sent);
            return null;
        }, ignored -> done.run(), null);
    }

    void markRead(long contact) {
        read(() -> database.clearUnread(contact), changed -> {
            if (changed) {
                notifyChanged();
            }
        });
    }

    void deleteContact(long contactId, Runnable done) {
        write(() -> {
            Contact contact = find(contactId);
            if (contact != null) {
                messenger.forget(contact.peer);
                database.deleteContact(contactId);
            }
            return null;
        }, ignored -> done.run(), null);
    }

    /** Something the user has to be told about. */
    static final class News {
        final Contact contact;
        /** An invite when the contact is calling, null for a message. */
        final byte[] call;

        News(Contact contact, byte[] call) {
            this.contact = contact;
            this.call = call;
        }
    }

    /** Delivers null when there is nothing new. */
    void receive(String sender, String sms, Consumer<News> result) {
        write(() -> {
            Contact contact = findByNumber(sender);
            if (contact == null) {
                return null;
            }
            Messenger.Incoming incoming = messenger.decrypt(contact.peer, sms);
            switch (incoming.kind) {
                case CONFIRMATION:
                    database.setConfirmed(contact.id);
                    return null;
                case TEXT:
                    // Any readable message proves that the other side has finished pairing.
                    database.setConfirmed(contact.id);
                    database.addMessage(contact.id, Message.RECEIVED, incoming.text);
                    break;
                case CALL:
                    database.setConfirmed(contact.id);
                    database.addMessage(contact.id, Message.CALL_RECEIVED, "");
                    return new News(contact, incoming.call);
                case UNREADABLE:
                    if (database.lastState(contact.id) == Message.UNREADABLE) {
                        // Anybody can fake a sender: one entry must do, however many arrive.
                        return null;
                    }
                    database.addMessage(contact.id, Message.UNREADABLE, "");
                    break;
                default:
                    return null;
            }
            database.addUnread(contact.id);
            return new News(contact, null);
        }, result, null);
    }

    /** Returns null when the input is not a phone number. */
    String normalizeNumber(String input) {
        String international = PhoneNumberUtils.formatNumberToE164(input, country());
        String number = international != null ? international : PhoneNumberUtils.stripSeparators(input);
        return Messenger.isNumber(number) ? number : null;
    }

    private static final class Outgoing {
        final String number;
        final String sms;
        final long message;

        Outgoing(String number, String sms, long message) {
            this.number = number;
            this.sms = sms;
            this.message = message;
        }
    }

    /** Runs after the transaction is committed, so a crash cannot lead to key reuse. */
    private void transmit(Outgoing outgoing) {
        if (outgoing != null) {
            SmsSender.send(context, outgoing.number, outgoing.sms, outgoing.message);
        }
    }

    private String ownNumber() {
        byte[] number = database.get(OWN_NUMBER);
        return number == null ? null : new String(number, StandardCharsets.US_ASCII);
    }

    private long saveContact(Messenger.Peer peer, String name, boolean confirmed) {
        Contact replaced = null;
        for (Contact contact : database.contacts()) {
            if (contact.peer.equals(peer.id)) {
                replaced = contact;
            }
        }
        Contact sameNumber = findByNumber(peer.number);
        if (replaced == null && sameNumber != null) {
            messenger.forget(sameNumber.peer);
            replaced = sameNumber;
        } else if (sameNumber != null && sameNumber.id != replaced.id) {
            messenger.forget(sameNumber.peer);
            database.deleteContact(sameNumber.id);
        }
        return database.saveContact(replaced, peer.id, name, peer.number, confirmed);
    }

    private Contact find(long id) {
        for (Contact contact : database.contacts()) {
            if (contact.id == id) {
                return contact;
            }
        }
        return null;
    }

    private Contact findByNumber(String number) {
        for (Contact contact : database.contacts()) {
            if (contact.number.equals(number)
                    || PhoneNumberUtils.areSamePhoneNumber(contact.number, number, country())) {
                return contact;
            }
        }
        return null;
    }

    private String country() {
        TelephonyManager telephony = context.getSystemService(TelephonyManager.class);
        String country = telephony.getNetworkCountryIso();
        if (country.isEmpty()) {
            country = telephony.getSimCountryIso();
        }
        return (country.isEmpty() ? Locale.getDefault().getCountry() : country).toUpperCase(Locale.ROOT);
    }

    private <T> void read(Step<T> step, Consumer<T> result) {
        run(step, result, null);
    }

    private <T> void write(Step<T> step, Consumer<T> result, Runnable invalid) {
        run(step, value -> {
            result.accept(value);
            notifyChanged();
        }, invalid);
    }

    private <T> void run(Step<T> step, Consumer<T> result, Runnable invalid) {
        worker.run(() -> {
            if (database == null) {
                database = new Database(context);
                messenger = new Messenger(database);
            }
            T value;
            database.getWritableDatabase().beginTransaction();
            try {
                value = step.run();
                database.getWritableDatabase().setTransactionSuccessful();
            } catch (PairingException | NotPairedException e) {
                Log.w(TAG, "rejected: " + e.getClass().getSimpleName());
                return invalid;
            } finally {
                database.getWritableDatabase().endTransaction();
            }
            return () -> result.accept(value);
        });
    }

    private void notifyChanged() {
        for (Runnable listener : new ArrayList<>(listeners)) {
            listener.run();
        }
    }
}
