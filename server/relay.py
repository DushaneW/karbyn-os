#!/usr/bin/env python3
"""Karbyn OS call relay: passes encrypted packets between the members of a room over UDP.

Usage:
    relay.py CODE [PORT]
    CODE=... relay.py

CODE is the access code from the relay address, 8 to 22 letters, digits, "-" or "_". Other users of
a server can see it on the command line but not in the environment. Needs nothing but Python 3.9. The relay cannot decrypt anything. It keeps addresses and rooms in memory only and
logs nothing about them.
"""

import asyncio
import hashlib
import hmac
import os
import re
import sys
import time

DEFAULT_PORT = 4600
JOIN, CHALLENGE, JOINED, MEDIA, LEAVE, FULL = range(1, 7)
ROOM_BYTES = COOKIE_BYTES = 16
CODE_BYTES = 22
JOIN_BYTES = 1 + ROOM_BYTES + COOKIE_BYTES + CODE_BYTES
MAX_PACKET_BYTES = 256
MAX_MEMBERS = 10
MAX_ROOMS = 1000
TIMEOUT = 20
# Voice needs 50 packets per second.
PACKETS_PER_SECOND = 80


class Member:
    def __init__(self, room, now):
        self.room = room
        self.seen = now
        self.second = int(now)
        self.packets = 0

    def allows(self, now):
        if int(now) != self.second:
            self.second = int(now)
            self.packets = 0
        self.packets += 1
        return self.packets <= PACKETS_PER_SECOND


class Relay(asyncio.DatagramProtocol):
    def __init__(self, code, clock=time.monotonic):
        self.code = code.encode().ljust(CODE_BYTES, b"\0")
        self.clock = clock
        self.secret = os.urandom(32)
        self.rooms = {}
        self.members = {}
        self.transport = None

    def connection_made(self, transport):
        self.transport = transport

    def datagram_received(self, data, address):
        if not data or len(data) > MAX_PACKET_BYTES:
            return
        now = self.clock()
        if data[0] == JOIN and len(data) == JOIN_BYTES:
            self.join(data, address, now)
            return
        member = self.members.get(address)
        if member is None:
            return
        if data[0] == MEDIA and member.allows(now):
            member.seen = now
            for other in self.rooms[member.room]:
                if other != address:
                    self.transport.sendto(data, other)
        elif data[0] == LEAVE:
            self.remove(address)

    def join(self, data, address, now):
        room, cookie, code = data[1:17], data[17:33], data[33:]
        if not hmac.compare_digest(code, self.code):
            return
        # Only somebody who receives our packets can return the cookie, so nobody can be flooded
        # by joining in their name. The challenge is smaller than the request.
        expected = self.cookie(room, address)
        if not hmac.compare_digest(cookie, expected):
            self.transport.sendto(bytes([CHALLENGE]) + expected, address)
            return
        member = self.members.get(address)
        if member is None or member.room != room:
            self.remove(address)
            if len(self.rooms.get(room, ())) >= MAX_MEMBERS or (
                    room not in self.rooms and len(self.rooms) >= MAX_ROOMS):
                self.transport.sendto(bytes([FULL]), address)
                return
            self.members[address] = member = Member(room, now)
            self.rooms.setdefault(room, set()).add(address)
        member.seen = now
        self.transport.sendto(bytes([JOINED, len(self.rooms[room])]), address)

    def cookie(self, room, address):
        text = f"{address[0]} {address[1]}".encode()
        return hmac.new(self.secret, room + text, hashlib.sha256).digest()[:COOKIE_BYTES]

    def remove(self, address):
        member = self.members.pop(address, None)
        if member:
            room = self.rooms[member.room]
            room.discard(address)
            if not room:
                del self.rooms[member.room]

    def expire(self):
        limit = self.clock() - TIMEOUT
        for address in [a for a, member in self.members.items() if member.seen < limit]:
            self.remove(address)


async def serve(code, port):
    loop = asyncio.get_running_loop()
    _, relay = await loop.create_datagram_endpoint(lambda: Relay(code), local_addr=("0.0.0.0", port))
    print(f"relay on UDP port {port}", flush=True)
    while True:
        await asyncio.sleep(5)
        relay.expire()


def main(argv):
    argv = argv or [os.environ.get("CODE", "")]
    if len(argv) not in (1, 2) or not re.fullmatch(r"[A-Za-z0-9_-]{8,22}", argv[0]):
        sys.exit(__doc__)
    if sys.platform == "win32":
        # The default event loop on Windows stops reading after the first unreachable client.
        asyncio.set_event_loop_policy(asyncio.WindowsSelectorEventLoopPolicy())
    try:
        asyncio.run(serve(argv[0], int(argv[1]) if len(argv) == 2 else DEFAULT_PORT))
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main(sys.argv[1:])
