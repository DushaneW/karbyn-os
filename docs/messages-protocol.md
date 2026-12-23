# Encrypted SMS

The Messages app encrypts SMS between two people who both use it. Keys and message encryption come
from [libsignal](https://github.com/signalapp/libsignal) 0.110.0: PQXDH for the key agreement, the
Double Ratchet and SPQR for messages. This document covers what the app adds around it.

## Pairing

The first message of the Signal protocol takes 1.7 kB, which would be 16 SMS, so pairing uses QR
codes and both people have to be in the same place.

1. Alice shows an invite: her registration id, identity key, one-time keys with signatures and
   phone number.
2. Bob scans it, creates the session and shows an answer: a hash of the invite and the first
   protocol message, which contains his phone number.
3. Alice scans the answer and sends an encrypted confirmation SMS.
4. Bob can write once the confirmation or any other message from Alice has arrived. Before that
   every message of his would repeat the 1.7 kB.

An invite works once, and creating a new one cancels the old one. The one-time keys are deleted
after use. A person is identified by the identity key, so a session cannot move to another key.
Pairing again with the same phone number replaces the keys and keeps the messages.

Each payload is split into codes of at most 300 bytes: `KARBYN:` and, in Base45, 4 bytes of the
payload's SHA-256, the index, the count and the data.

## SMS

`%1` and the libsignal message in Base85. The alphabet is the printable ASCII characters that take
one septet in the GSM alphabet, in ASCII order without the space. The first byte of the plaintext is
`0` for text in UTF-8 and `1` for a confirmation.

Up to about 25 characters fit in one SMS and up to about 140 in two. The app shows the upper bound
while typing.

SMS may be lost, repeated or arrive in any order. Keys and the message are saved in one transaction
before an SMS is sent, so a crash cannot lead to a key being used twice.

## Storage

Names, numbers, messages and keys are encrypted with AES-256-GCM. The key is wrapped by a key in the
hardware keystore, so a copy of the database is useless without the phone. The app is excluded from
backups: old session states must never come back.

### App password

Optional, set in the menu of the app. It encrypts the history of messages and calls with a random
AES-256 key, which is wrapped with a key derived from the password (scrypt, N=2^16, r=8, p=1).

The locked app still has to receive SMS and ring. It seals new messages with a public key (HPKE,
X25519 and AES-256-GCM, from libsignal). The private key is wrapped with the password too, so the
locked app can add to the history but not read it. The next unlock seals these messages with the
history key.

Three seconds after its last screen has disappeared, or after an SMS was received in the background,
the app ends its own process. That removes the keys and every decrypted text from memory. After five
wrong passwords each attempt has to wait, from 30 seconds up to an hour.

Names, phone numbers, times and the number of messages stay readable without the password, because
the locked app has to know who is writing or calling. So do the session keys, which can decrypt
messages that arrive later but not those already received.

A forgotten password cannot be reset. The history can only be deleted; people and their keys stay.

## What it does not protect

- The network operator sees who writes to whom, when, and roughly how much.
- Other SMS apps list the encrypted SMS as unreadable text. The SMS app of Karbyn OS hides them.
- Without an app password, anyone who can use the unlocked phone can read the messages.
- Someone can send unreadable SMS in the name of a contact. They show up as undecryptable.
- SMS that arrive while the app is force-stopped are not decrypted later.
- libsignal is not supported outside of Signal's own apps. Its updates need to be checked here.

libsignal is under the AGPL-3.0, so the app is too. The rest of Karbyn OS is under the MIT license.
