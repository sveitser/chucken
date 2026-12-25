"""Cuts an MP3 between frames of 24 ms and changes its volume, without decoding it. The app does the same in Clip.kt.

Only for what the dataset has: MPEG-2 Layer III, 24 kHz, mono, no checksums."""
RATES = (0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
SAMPLES, HERTZ = 576, 24000


def frames(data):
    at, out = 0, []
    while at + 4 <= len(data):
        head = data[at : at + 4]
        if head[0] != 0xFF or head[1] != 0xF3 or head[2] >> 2 & 3 != 1 or head[3] >> 6 != 3 or head[2] >> 4 in (0, 15):
            raise ValueError(f"not a frame at {at}: {head.hex()}")
        size = 72000 * RATES[head[2] >> 4] // HERTZ + (head[2] >> 1 & 1)
        if at + size > len(data):
            break
        out.append(data[at : at + size])
        at += size
    # The first frame may only describe the rest, which is no longer true once cut.
    return out[1:] if out and out[0][13:17] in (b"Xing", b"Info") else out


def louder(frame, steps):
    """Adds steps of 1.5 dB to global_gain, the 8 bits that start 30 bits into the side information."""
    bits = int.from_bytes(frame[7:9], "big")
    gain = bits >> 2 & 0xFF
    if gain:
        gain = min(255, max(1, gain + steps))
    return frame[:7] + (bits & ~(0xFF << 2) | gain << 2).to_bytes(2, "big") + frame[9:]


def cut(data, first, last, steps):
    return b"".join(louder(f, steps) for f in frames(data)[first:last])
