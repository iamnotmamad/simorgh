#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تست خط لوله: mock محلی + زیرمجموعهٔ واقعی دیتاست + گزارش فارسی.

اجرا:  python3 -m unittest test_salist_bench -v
دیتاست اگر نباشد از هاگینگ‌فیس دانلود می‌شود (حدود ۴۰۰KB).
"""

import json
import tempfile
import threading
import unittest
from http.server import ThreadingHTTPServer
from pathlib import Path

import mock_server
import salist_bench


class SalistBenchTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = ThreadingHTTPServer(("127.0.0.1", 0), mock_server.Handler)
        cls.port = cls.server.server_address[1]
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()

    def test_dataset_shape(self):
        data_dir = Path(__file__).parent / "data"
        salist_bench.ensure_dataset(data_dir)
        counts = salist_bench.validate_dataset(data_dir)
        self.assertEqual(sum(counts.values()), 660)
        self.assertTrue(all(v == 110 for v in counts.values()))

    def test_mock_end_to_end(self):
        with tempfile.TemporaryDirectory() as tmp:
            rc = salist_bench.main([
                "--base-url", f"http://127.0.0.1:{self.port}/v1",
                "--model", "mock",
                "--limit", "2",
                "--out-dir", tmp,
            ])
            self.assertEqual(rc, 0)
            jsons = list(Path(tmp).glob("*.json"))
            mds = list(Path(tmp).glob("*.md"))
            self.assertEqual(len(jsons), 1)
            self.assertEqual(len(mds), 1)
            result = json.loads(jsons[0].read_text(encoding="utf-8"))
            self.assertEqual(result["overall"]["total"], 12)  # ۶ بخش × ۲ پرامپت
            self.assertGreater(result["overall"]["passed"], 0)
            self.assertEqual(result["simorgh_meta"]["model"], "mock")
            report = mds[0].read_text(encoding="utf-8")
            self.assertIn("گزارش بنچمارک فارسی سالیست", report)
            self.assertIn("پیروی از دستورالعمل فارسی", report)


class RedactUrlUserinfoTest(unittest.TestCase):
    def test_strips_credentials_from_report_url(self):
        redact = salist_bench.redact_url_userinfo
        self.assertEqual(
            redact("http://user:secret@127.0.0.1:8080/v1"),
            "http://127.0.0.1:8080/v1",
        )
        self.assertEqual(
            redact("https://token@example.com/v1"),
            "https://example.com/v1",
        )
        self.assertEqual(
            redact("http://user:secret@[::1]:8080/v1"),
            "http://[::1]:8080/v1",
        )
        # No userinfo: unchanged.
        self.assertEqual(redact("http://127.0.0.1:8080/v1"), "http://127.0.0.1:8080/v1")


if __name__ == "__main__":
    unittest.main()
