import unittest

from transcription_resources import status_peak_rss_bytes


class ResidentMemoryTest(unittest.TestCase):
    def test_resident_peak_is_not_virtual_peak_or_current_resident_size(self):
        status = "VmPeak:\t9000 kB\nVmHWM:\t1234 kB\nVmRSS:\t1000 kB\n"
        self.assertEqual(status_peak_rss_bytes(status), 1234 * 1024)

    def test_unavailable_measurement_is_not_fabricated_zero_or_inherited_peak(self):
        self.assertIsNone(status_peak_rss_bytes("Name:\tpython\n"))

    def test_unknown_units_cannot_be_reported_as_bytes(self):
        with self.assertRaises(ValueError):
            status_peak_rss_bytes("VmHWM: 1024 MB\n")


if __name__ == "__main__":
    unittest.main()
