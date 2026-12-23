# Vault file format, version 1

A vault holds one file and its name, encrypted with a password. All integers are big-endian.

## Header

| Offset | Size | Field |
|---|---|---|
| 0 | 7 | ASCII `KRBNVLT` |
| 7 | 1 | version, `1` |
| 8 | 1 | scrypt log2(N) |
| 9 | 1 | scrypt r |
| 10 | 1 | scrypt p |
| 11 | 16 | random salt |
| 27 | 7 | random nonce prefix |

## Key

`scrypt(password, salt, N, r, p)` with a 32-byte output. The password is normalized to NFC and
encoded as UTF-8. New files use N = 2^16, r = 8, p = 2, which takes 64 MiB of memory. Readers
reject headers that ask for more than 128 MiB, log2(N) above 20 or p above 8.

## Chunks

The plaintext is a 2-byte name length, the file name in UTF-8 (at most 1024 bytes) and the file
content. It is split into chunks of 65536 bytes; only the last chunk may be shorter. Each chunk is
encrypted with AES-256-GCM and followed by its 16-byte tag.

- Nonce: the 7-byte prefix, a 4-byte chunk index starting at 0, and one byte that is `1` for the
  last chunk and `0` otherwise.
- Additional data: the whole header.

Changing, reordering, removing or appending chunks therefore fails authentication.

## What it does not protect

- The size of the file and the fact that it is a vault are visible.
- The original file stays where it was. Deleting it does not guarantee that flash storage no longer
  holds the data.
- A weak password can be guessed offline by anyone who has a copy of the vault.

`tools/karbyn_vault.py` is a second implementation of this format for computers.
