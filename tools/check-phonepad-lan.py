"""Measure authenticated PhonePad round trips or drive the isolated Game Boy player probe."""

import argparse
import hashlib
import hmac
import re
import secrets
import socket
import statistics
import struct
import subprocess
import time

PACKET = struct.Struct(">IBqq7s")
MAGIC = 0x52425031
NEUTRAL = bytes((0, 0, 8, 0, 0, 0, 0))
BUTTON_A = bytes((1, 0, 8, 0, 0, 0, 0))
GAME_BOY_LAYOUT = 4
QA_PACKAGE = "com.retrobit.app.phonepadtouchqa"
DUMP = "/data/local/tmp/retrobit-pad-qa.xml"


def pairing_key(adb, serial):
    command = [adb, "-s", serial, "shell"]
    try:
        subprocess.run([*command, "uiautomator", "dump", DUMP], check=True, stdout=subprocess.DEVNULL)
        xml = subprocess.check_output([*command, "cat", DUMP], text=True, encoding="utf-8")
        match = re.search(r"(?i)\b(?:[a-f0-9]{4}-){7}[a-f0-9]{4}\b", xml)
        if not match:
            raise RuntimeError("Open the TV's PhonePad pairing dialog before measuring")
        return bytes.fromhex(match[0].replace("-", ""))
    finally:
        subprocess.run([*command, "rm", "-f", DUMP], check=False, stdout=subprocess.DEVNULL)


def exchange(peer, key, controller, sequence, report):
    frame = PACKET.pack(MAGIC, 1, controller, sequence, report)
    start = time.perf_counter_ns()
    peer.send(frame + hmac.digest(key, frame, hashlib.sha256))
    response = peer.recv(61)
    body, tag = response[:PACKET.size], response[PACKET.size:]
    if len(body) != PACKET.size or not hmac.compare_digest(hmac.digest(key, body, hashlib.sha256), tag):
        raise RuntimeError("Unauthenticated ACK")
    ack = PACKET.unpack(body)
    if ack[:4] != (MAGIC, 2, controller, sequence):
        raise RuntimeError("ACK does not match the sent frame")
    return ack[4][0], (time.perf_counter_ns() - start) / 1e6


def player_probe(adb, serial):
    command = [adb, "-s", serial, "shell", "run-as", QA_PACKAGE]
    deadline = time.monotonic() + 30
    while time.monotonic() < deadline:
        result = subprocess.run(
            [*command, "cat", "cache/phonepad-test-session"], capture_output=True, text=True
        )
        code = result.stdout.strip().replace("-", "")
        if result.returncode == 0 and re.fullmatch("[0-9a-fA-F]{32}", code):
            key = bytes.fromhex(code)
            break
        time.sleep(0.25)
    else:
        raise RuntimeError("The isolated player test did not publish a pairing session")

    tv = serial.rsplit(":", 1)[0]
    controller = secrets.randbits(63)
    sequence = 0
    samples = []
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as peer:
        peer.connect((tv, 39376))
        peer.settimeout(0.4)
        while time.monotonic() < deadline:
            sequence += 1
            try:
                if exchange(peer, key, controller, sequence, NEUTRAL)[0] == GAME_BOY_LAYOUT:
                    break
            except TimeoutError:
                pass
            time.sleep(0.04)
        else:
            raise RuntimeError("The Game Boy layout did not become active")

        subprocess.run([*command, "touch", "cache/phonepad-test-peer-ready"], check=True)
        while time.monotonic() < deadline:
            check = subprocess.run([*command, "test", "-f", "cache/phonepad-test-start"])
            if check.returncode == 0:
                break
            sequence += 1
            exchange(peer, key, controller, sequence, NEUTRAL)
            time.sleep(0.04)
        else:
            raise RuntimeError("The test cartridge did not reset its press counter")

        for _ in range(32):
            for report in (BUTTON_A, NEUTRAL):
                sequence += 1
                try:
                    layout, rtt = exchange(peer, key, controller, sequence, report)
                except TimeoutError as failure:
                    raise RuntimeError(f"No acknowledgement for edge {len(samples) + 1}/64") from failure
                if layout != GAME_BOY_LAYOUT:
                    raise RuntimeError("The player left the Game Boy layout during the test")
                samples.append(rtt)
                time.sleep(0.004)
            time.sleep(0.07)
        subprocess.run([*command, "touch", "cache/phonepad-test-peer-done"], check=True)
    p95 = sorted(samples)[(95 * len(samples) + 99) // 100 - 1]
    print(f"External Wi-Fi sender: {len(samples)}/64 authenticated edge ACKs; RTT p95 {p95:.2f} ms")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial", help="TV Wi-Fi ADB serial, including its ADB port")
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--count", type=int, default=100)
    parser.add_argument("--player-probe", action="store_true", help="Drive 32 A taps for the running isolated player test")
    args = parser.parse_args()
    if args.player_probe:
        player_probe(args.adb, args.serial)
        return
    if args.count < 2:
        parser.error("--count must be at least 2")
    key = pairing_key(args.adb, args.serial)
    tv = args.serial.rsplit(":", 1)[0]
    controller = secrets.randbits(63)
    samples = []
    missed = 0
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as peer:
        peer.connect((tv, 39376))
        peer.settimeout(0.3)
        for sequence in range(1, args.count + 1):
            try:
                _, rtt = exchange(peer, key, controller, sequence, NEUTRAL)
            except TimeoutError:
                missed += 1
                continue
            samples.append(rtt)
            time.sleep(0.02)
    if not samples:
        raise RuntimeError("No valid response")
    p95 = sorted(samples)[(95 * len(samples) + 99) // 100 - 1]
    print(f"ACKs {len(samples)}/{args.count}  missed {missed}  "
          f"RTT p50 {statistics.median(samples):.2f} ms  p95 {p95:.2f} ms  max {max(samples):.2f} ms")


if __name__ == "__main__":
    main()
