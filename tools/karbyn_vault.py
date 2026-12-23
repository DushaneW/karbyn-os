#!/usr/bin/env python3
"""Encrypt and decrypt Karbyn Vault files on a computer. Needs the `cryptography` package.

Usage:
    karbyn_vault.py encrypt FILE OUTPUT
    karbyn_vault.py decrypt VAULT [OUTPUT]

Without OUTPUT, decrypt uses the original file name in the current directory.
The format is described in docs/vault-format.md.
"""

import getpass
import hashlib
import os
import struct
import sys
import unicodedata
from pathlib import Path

from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

MAGIC = b"KRBNVLT\x01"
HEADER = struct.Struct(">8sBBB16s7s")
CHUNK = 64 * 1024
TAG = 16
LOG_N, R, P = 16, 8, 2
MAX_MEMORY = 128 << 20


def derive_key(password, salt, log_n, r, p):
    if not (1 <= log_n <= 20 and 1 <= r <= 127 and 1 <= p <= 8) or 128 * r << log_n > MAX_MEMORY:
        raise ValueError("unsupported key derivation parameters")
    secret = unicodedata.normalize("NFC", password).encode()
    return hashlib.scrypt(secret, salt=salt, n=1 << log_n, r=r, p=p, dklen=32, maxmem=2 * MAX_MEMORY)


def nonce(prefix, index, last):
    return prefix + struct.pack(">IB", index, last)


def chunks(stream, size):
    """Yield (index, data, is_last)."""
    index, data = 0, stream.read(size)
    while True:
        following = stream.read(size) if len(data) == size else b""
        yield index, data, not following
        if not following:
            return
        index, data = index + 1, following


def encrypt(source, target, password):
    salt, prefix = os.urandom(16), os.urandom(7)
    header = HEADER.pack(MAGIC, LOG_N, R, P, salt, prefix)
    cipher = AESGCM(derive_key(password, salt, LOG_N, R, P))
    name = source.name.encode()
    with source.open("rb") as plain, target.open("xb") as out:
        out.write(header)
        lead = struct.pack(">H", len(name)) + name
        data = lead + plain.read(CHUNK - len(lead))
        index = 0
        while True:
            following = plain.read(CHUNK) if len(data) == CHUNK else b""
            out.write(cipher.encrypt(nonce(prefix, index, not following), data, header))
            if not following:
                return
            index, data = index + 1, following


def decrypt(source, target, password):
    with source.open("rb") as vault:
        header = vault.read(HEADER.size)
        if len(header) != HEADER.size or header[:7] != MAGIC[:7]:
            raise ValueError("not a Karbyn Vault file")
        magic, log_n, r, p, salt, prefix = HEADER.unpack(header)
        if magic != MAGIC:
            raise ValueError("unsupported vault version")
        cipher = AESGCM(derive_key(password, salt, log_n, r, p))
        out = None
        try:
            for index, data, last in chunks(vault, CHUNK + TAG):
                try:
                    plain = cipher.decrypt(nonce(prefix, index, last), data, header)
                except InvalidTag:
                    raise ValueError("damaged file" if index else "wrong password or damaged file") from None
                if index == 0:
                    length = struct.unpack_from(">H", plain)[0]
                    # The name comes from whoever made the file, so never let it carry a path.
                    name = plain[2:2 + length].decode().replace("\\", "/").rsplit("/", 1)[-1]
                    if target is None and name in ("", ".", ".."):
                        raise ValueError("the vault has no usable file name, pass OUTPUT")
                    target = target or Path(name)
                    out = target.open("xb")
                    plain = plain[2 + length:]
                out.write(plain)
        except BaseException:
            if out:
                out.close()
                target.unlink()
            raise
        out.close()
    return target


def main(argv):
    if len(argv) == 3 and argv[0] == "encrypt":
        password = getpass.getpass("Password: ")
        if not password or password != getpass.getpass("Repeat password: "):
            sys.exit("passwords are empty or do not match")
        encrypt(Path(argv[1]), Path(argv[2]), password)
    elif len(argv) in (2, 3) and argv[0] == "decrypt":
        target = Path(argv[2]) if len(argv) == 3 else None
        print(decrypt(Path(argv[1]), target, getpass.getpass("Password: ")))
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    try:
        main(sys.argv[1:])
    except (OSError, ValueError) as error:
        sys.exit(f"error: {error}")
