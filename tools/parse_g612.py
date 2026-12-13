"""Decode G612 frames from a Probe notification JSONL capture."""
import argparse
from collections import Counter, defaultdict
import json
from pathlib import Path
import struct

LENGTHS = {b"\xaa\x01": 18, b"\xaa\x02": 18, b"\x55\x55": 37}


def decode(records):
    streams = defaultdict(bytearray)
    frames = []
    rejected = Counter()
    skipped = Counter()
    for packet, record in enumerate(records, 1):
        if record["event"] != "notification":
            continue
        channel = record["uuid"]
        buf = streams[channel]
        buf.extend(bytes.fromhex(record["raw"]))
        while len(buf) >= 2:
            header = bytes(buf[:2])
            size = LENGTHS.get(header)
            if size is None:
                del buf[0]
                skipped[channel] += 1
                continue
            if len(buf) < size:
                break
            raw = bytes(buf[:size])
            checksum_start = 2 if header == b"\x55\x55" else 0
            checksum = sum(raw[checksum_start:-4]) & 0xffff
            if raw[-2:] != b"\xbb\xbb" or checksum != int.from_bytes(raw[-4:-2], "big"):
                rejected[channel] += 1
                del buf[0]
                continue
            frame = dict(timeMs=record["timeMs"], packetLine=packet, uuid=channel,
                         raw=raw.hex(" ").upper(), checksum=f"{checksum:04X}")
            if size == 18:
                frame.update(side="left" if header[1] == 1 else "right",
                             pressurePa=struct.unpack(">6H", raw[2:14]))
            else:
                zones = struct.unpack(">12H", raw[2:26])
                start, low, high, delay = struct.unpack(">3HB", raw[26:33])
                frame.update(setpointsPa=zones, startPa=start, valleyPa=low,
                             peakPa=high, delaySeconds=delay)
            frames.append(frame)
            del buf[:size]
    return dict(frames=frames, rejectedCandidates=rejected, skippedBytes=skipped,
                trailingHex={k: v.hex() for k, v in streams.items() if v})


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("capture", type=Path)
    args = parser.parse_args()
    with args.capture.open(encoding="utf-8-sig") as source:
        print(json.dumps(decode(map(json.loads, source)), indent=2))
