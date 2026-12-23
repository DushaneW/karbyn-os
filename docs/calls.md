# Calls

Calls run over the internet between people who have paired in the Messages app. The Calls app is
separate, so that the Messages app can do without internet access.

## Setting up a call

1. The caller's Calls app picks one of its relay servers at random and creates an invite: the time,
   a random 32-byte secret and the relay address.
2. The Messages app sends the invite as an encrypted SMS (two SMS).
3. The other phone decrypts it and rings for 45 seconds. Invites older than a few minutes are shown
   as missed calls.
4. Both phones join a room on the relay. Its name is derived from the secret.

The secret is not stored by either app. The SMS cannot be decrypted later, because the Double
Ratchet has deleted its key. Somebody who records a call and gets hold of a phone afterwards cannot
decrypt the call.

A call starts from the chat in Karbyn SMS or from the list in the Calls app. The list comes from
Karbyn SMS and is not stored. When Karbyn SMS has a password the list stays empty and calls start
from the chat, because the Calls app does not ask for the password.

Apps talk to each other through the permission `os.karbyn.permission.CALL`, which only apps signed
with the same key can hold. Before each contact they also compare signatures, because on a phone
without one of the two any other app could take its name.

## Media

- Opus at 24 kbit/s with a constant bit rate, 20 ms per packet, through Android's own codecs.
- Every packet is an SFrame (RFC 9605) with AES_256_GCM_SHA512_128. The key id is a new random
  number whenever a phone starts a call, so nonces never repeat.
- All packets have the same size. Silence and a muted microphone are sent like speech.
- The delay adapts to the network. After 5 seconds without packets a phone opens a new connection,
  and a call survives 30 seconds without a network.

The voice changer works on the phone before encryption. Its settings vary a little from call to
call. "Try it" records four seconds and plays them back changed. The recording stays in memory and
is gone after that.

## What it does not protect

- The mobile network knows where a phone is as long as its radio is on. No app can change that.
- The relay cannot listen. The key of a call is only in the encrypted invite SMS, and the name of
  the room on the relay is derived from it one way.
- The relay sees the IP addresses of both phones, when they talk and for how long. A VPN hides them.
- The caller chooses the relay. The other person does not see your IP address, unless they run the
  relay themselves and you answer their call. Declining a call contacts only relays from your own
  list, so with any other one the caller just hears no answer.
- The network operator sees the invite SMS and that there is a call-like data stream.
- The voice changer fools the ear. Analysing a recording can still identify a speaker.
- Everybody in a call has the same secret. In a group a member could pretend to be another member.
- The other person can record the call.

## Relay

`server/relay.py` needs Python 3.9 and nothing else. On a Linux server:

```
CODE=... python3 relay.py
```

CODE is an access code of 8 to 22 letters, digits, `-` or `_`. It keeps strangers from using the
server. Open UDP port 4600 in the firewall and enter `HOST/CODE` in the Calls app; a phone that is
called needs no setup. `server/karbyn-relay.service` runs the relay as a systemd service.

One person in a call uses about 57 kbit/s in each direction, and in a group of ten about
510 kbit/s downstream. The relay keeps addresses and rooms in memory only, for up to 20 seconds
after the last packet.

With several relays each call takes a random one, so no single server sees all calls. Changing the
relay during a call would interrupt the sound and show the IP address to more servers.
