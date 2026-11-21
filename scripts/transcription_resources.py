"""Current-address-space memory measurements, not inherited pre-exec peaks."""
from pathlib import Path


def status_peak_rss_bytes(status):
    for line in status.splitlines():
        fields = line.split()
        if fields and fields[0] == "VmHWM:":
            if len(fields) != 3 or fields[2] != "kB" or int(fields[1]) < 0:
                raise ValueError("Unexpected Linux VmHWM units/value")
            return int(fields[1]) * 1024
    return None


def process_peak_rss_bytes():
    try:
        return status_peak_rss_bytes(Path("/proc/self/status").read_text())
    except FileNotFoundError:
        return None
