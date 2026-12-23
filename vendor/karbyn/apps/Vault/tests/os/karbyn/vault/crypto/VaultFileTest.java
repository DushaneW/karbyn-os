package os.karbyn.vault.crypto;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;

import os.karbyn.common.Scrypt;

/**
 * Plain main() so that it runs on a desktop JVM and through app_process on a device.
 * With arguments it acts as a command line tool: encrypt|decrypt IN OUT PASSWORD.
 */
public final class VaultFileTest {
    private static final int HEADER = 34;
    private static final int CHUNK = 64 * 1024;
    private static final char[] PASSWORD = "zażółć gęślą jaźń 42".toCharArray();

    private static int checks;

    public static void main(String[] args) throws Exception {
        if (args.length == 4) {
            runTool(args[0], args[1], args[2], args[3].toCharArray());
            return;
        }
        scryptVectors();
        roundTrips();
        normalizedPassword();
        rejectsTampering();
        long start = System.nanoTime();
        encrypt(new byte[1], "x");
        System.out.println(checks + " checks passed, key derivation and one chunk take "
                + (System.nanoTime() - start) / 1_000_000 + " ms");
    }

    /** RFC 7914 section 12, except the vectors with an empty password or 1 GiB of memory. */
    private static void scryptVectors() throws Exception {
        check("scrypt N=1024", hex(Scrypt.derive(ascii("password"), ascii("NaCl"), 10, 8, 16, 64))
                .equals("fdbabe1c9d3472007856e7190d01e9fe7c6ad7cbc8237830e77376634b373162"
                        + "2eaf30d92e22a3886ff109279d9830dac727afb94a83ee6d8360cbdfa2cc0640"));
        check("scrypt N=16384", hex(Scrypt.derive(
                ascii("pleaseletmein"), ascii("SodiumChloride"), 14, 8, 1, 64))
                .equals("7023bdcb3afd7348461c06cd81fd38ebfda8fbba904f8e3ea9b543f6545da1f2"
                        + "d5432955613f0fcf62d49705242a9af9e61e85dc0d651e40dfcf017b45575887"));
    }

    private static void roundTrips() throws Exception {
        String name = "umowa – kopia.pdf";
        int prologue = 2 + name.getBytes(StandardCharsets.UTF_8).length;
        int[] sizes = {0, 1, CHUNK - prologue - 1, CHUNK - prologue, CHUNK - prologue + 1,
                2 * CHUNK - prologue, 3 * CHUNK + 17};
        for (int size : sizes) {
            byte[] data = random(size);
            byte[] vault = encrypt(data, name);
            Opened opened = decrypt(vault, PASSWORD);
            check("content of " + size + " bytes", Arrays.equals(data, opened.data));
            check("name for " + size + " bytes", name.equals(opened.name));
        }
        check("two encryptions differ", !Arrays.equals(encrypt(random(8), "a"), encrypt(random(8), "a")));
        check("name is not readable", !new String(encrypt(new byte[0], "secret-name"),
                StandardCharsets.ISO_8859_1).contains("secret-name"));
    }

    private static void normalizedPassword() throws Exception {
        byte[] vault = encrypt(random(5), "a", "\u00f3".toCharArray());
        check("decomposed password opens the file",
                decrypt(vault, "o\u0301".toCharArray()).data.length == 5);
    }

    private static void rejectsTampering() throws Exception {
        byte[] vault = encrypt(random(2 * CHUNK + 100), "a");
        int second = HEADER + CHUNK + 16;
        int third = second + CHUNK + 16;

        expect("wrong password", vault, "other".toCharArray(), VaultException.Reason.WRONG_PASSWORD);
        expect("changed salt", flip(vault, 12), PASSWORD, VaultException.Reason.WRONG_PASSWORD);
        expect("changed first chunk", flip(vault, HEADER), PASSWORD, VaultException.Reason.WRONG_PASSWORD);
        expect("changed second chunk", flip(vault, second), PASSWORD, VaultException.Reason.DAMAGED);
        expect("changed last byte", flip(vault, vault.length - 1), PASSWORD, VaultException.Reason.DAMAGED);
        expect("cut at a chunk boundary", Arrays.copyOf(vault, third), PASSWORD, VaultException.Reason.DAMAGED);
        expect("cut inside a chunk", Arrays.copyOf(vault, third + 9), PASSWORD, VaultException.Reason.DAMAGED);
        expect("header only", Arrays.copyOf(vault, HEADER), PASSWORD, VaultException.Reason.DAMAGED);
        expect("extra data", Arrays.copyOf(vault, vault.length + 1), PASSWORD, VaultException.Reason.DAMAGED);

        byte[] swapped = vault.clone();
        System.arraycopy(vault, HEADER, swapped, second, CHUNK + 16);
        System.arraycopy(vault, second, swapped, HEADER, CHUNK + 16);
        expect("swapped chunks", swapped, PASSWORD, VaultException.Reason.WRONG_PASSWORD);

        expect("other file", random(500), PASSWORD, VaultException.Reason.NOT_A_VAULT);
        expect("empty file", new byte[0], PASSWORD, VaultException.Reason.NOT_A_VAULT);
        byte[] future = vault.clone();
        future[7] = 2;
        expect("newer version", future, PASSWORD, VaultException.Reason.UNSUPPORTED);
        byte[] greedy = vault.clone();
        greedy[8] = 20;
        expect("excessive memory cost", greedy, PASSWORD, VaultException.Reason.UNSUPPORTED);
    }

    private static void runTool(String mode, String in, String out, char[] password) throws Exception {
        try (InputStream input = new FileInputStream(in)) {
            if (mode.equals("encrypt")) {
                try (OutputStream output = new FileOutputStream(out)) {
                    VaultFile.encrypt(input, output, in.replaceAll(".*[/\\\\]", ""), password);
                }
            } else {
                VaultFile.Reader reader = new VaultFile.Reader(input, password);
                System.out.println(reader.name());
                try (OutputStream output = new FileOutputStream(out)) {
                    reader.copyTo(output);
                }
            }
        }
    }

    private static final class Opened {
        String name;
        byte[] data;
    }

    private static byte[] encrypt(byte[] data, String name) throws Exception {
        return encrypt(data, name, PASSWORD);
    }

    private static byte[] encrypt(byte[] data, String name, char[] password) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        VaultFile.encrypt(new ByteArrayInputStream(data), out, name, password);
        return out.toByteArray();
    }

    private static Opened decrypt(byte[] vault, char[] password) throws Exception {
        Opened opened = new Opened();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (VaultFile.Reader reader =
                new VaultFile.Reader(new ByteArrayInputStream(vault), password)) {
            opened.name = reader.name();
            reader.copyTo(out);
        }
        opened.data = out.toByteArray();
        return opened;
    }

    private static void expect(String what, byte[] vault, char[] password, VaultException.Reason reason)
            throws Exception {
        try {
            decrypt(vault, password);
        } catch (VaultException e) {
            check(what + ": expected " + reason + ", got " + e.reason, e.reason == reason);
            return;
        }
        check(what + " was accepted", false);
    }

    private static void check(String what, boolean ok) {
        if (!ok) {
            throw new AssertionError(what);
        }
        checks++;
    }

    private static byte[] flip(byte[] data, int position) {
        byte[] copy = data.clone();
        copy[position] ^= 1;
        return copy;
    }

    private static byte[] random(int size) {
        byte[] data = new byte[size];
        new Random(size).nextBytes(data);
        return data;
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static String hex(byte[] data) {
        StringBuilder text = new StringBuilder();
        for (byte b : data) {
            text.append(String.format("%02x", b));
        }
        return text.toString();
    }
}
