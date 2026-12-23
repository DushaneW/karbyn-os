#!/usr/bin/env python3
"""Tests of the relay's limits, with a fake clock and transport."""

import os
import unittest

import relay

CODE = "test-code-1234"


class Transport:
    def __init__(self):
        self.sent = []

    def sendto(self, data, address):
        self.sent.append((data, address))

    def take(self):
        sent, self.sent = self.sent, []
        return sent


class RelayTest(unittest.TestCase):
    def setUp(self):
        self.now = 100.0
        self.relay = relay.Relay(CODE, clock=lambda: self.now)
        self.transport = Transport()
        self.relay.connection_made(self.transport)

    def join(self, address, room=b"r" * 16, code=CODE):
        def packet(cookie):
            return bytes([relay.JOIN]) + room + cookie + code.encode().ljust(22, b"\0")
        self.relay.datagram_received(packet(bytes(16)), address)
        answers = self.transport.take()
        if not answers:
            return None
        self.relay.datagram_received(packet(answers[0][0][1:]), address)
        return self.transport.take()[0][0]

    def media(self, address, size=100):
        self.relay.datagram_received(bytes([relay.MEDIA]) + bytes(size), address)
        return [to for _, to in self.transport.take()]

    def test_forwards_within_the_room_only(self):
        a, b, c, other = [("10.0.0.1", port) for port in range(4)]
        for address in (a, b, c):
            self.assertEqual(self.join(address)[0], relay.JOINED)
        self.join(other, room=b"x" * 16)
        self.assertCountEqual(self.media(a), [b, c])
        self.assertEqual(self.media(other), [])
        self.assertEqual(self.media(("10.0.0.9", 9)), [])

    def test_wrong_code_gets_no_answer(self):
        self.assertIsNone(self.join(("10.0.0.1", 1), code="other-code"))

    def test_cookie_belongs_to_one_address(self):
        room = b"r" * 16
        cookie = self.relay.cookie(room, ("10.0.0.1", 1))
        packet = bytes([relay.JOIN]) + room + cookie + CODE.encode().ljust(22, b"\0")
        self.relay.datagram_received(packet, ("10.0.0.2", 1))
        self.assertEqual(self.transport.take()[0][0][0], relay.CHALLENGE)
        self.assertEqual(self.relay.members, {})

    def test_room_holds_ten(self):
        for port in range(10):
            self.assertEqual(self.join(("10.0.0.1", port))[0], relay.JOINED)
        self.assertEqual(self.join(("10.0.0.1", 10)), bytes([relay.FULL]))

    def test_rate_and_size_limits(self):
        a, b = ("10.0.0.1", 1), ("10.0.0.1", 2)
        self.join(a)
        self.join(b)
        passed = sum(len(self.media(a)) for _ in range(500))
        self.assertEqual(passed, relay.PACKETS_PER_SECOND)
        self.now += 1
        self.assertEqual(self.media(a), [b])
        self.assertEqual(self.media(a, size=300), [])

    def test_silent_members_and_empty_rooms_disappear(self):
        a, b = ("10.0.0.1", 1), ("10.0.0.1", 2)
        self.join(a)
        self.join(b)
        self.now += relay.TIMEOUT - 1
        self.media(a)
        self.now += 2
        self.relay.expire()
        self.assertEqual(list(self.relay.members), [a])
        self.relay.datagram_received(bytes([relay.LEAVE]), a)
        self.assertEqual(self.relay.rooms, {})

    def test_noise(self):
        for size in range(300):
            self.relay.datagram_received(os.urandom(size), ("10.0.0.3", size))
        self.assertEqual(self.relay.members, {})


if __name__ == "__main__":
    unittest.main()
