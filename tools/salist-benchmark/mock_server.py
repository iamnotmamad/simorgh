#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""سرور mock سازگار با OpenAI برای تست خط لولهٔ بنچمارک، بدون مدل واقعی.

چند پاسخ سادهٔ قاعده‌محور می‌دهد (JSON پایتخت، تفریق/جمع فارسی، تابع add_two،
«در متن ذکر نشده» و…) تا معلوم شود دانلود دیتاست، ارزیاب رسمی و گزارش فارسی
درست کار می‌کنند. نمرهٔ این mock هیچ معنای مدل واقعی ندارد.

اجرا:  python3 mock_server.py --port 18080
بعد:   python3 salist_bench.py --base-url http://127.0.0.1:18080/v1 --model mock --quick
"""

import argparse
import json
import re
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

FA_DIGITS = str.maketrans("۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩", "01234567890123456789")


def mock_answer(messages, tools):
    text = "\n".join(str(m.get("content") or "") for m in messages)
    if tools:
        # خویشتن‌داری: هیچ ابزاری صدا نمی‌زند (فقط موارد NO_CALL قبول می‌شوند).
        return "", []
    if "add_two" in text:
        return "```python\ndef add_two(a, b):\n    return a + b\n```", []
    if "city" in text and "country" in text:
        return '{"city": "تهران", "country": "ایران"}', []
    nums = [int(n) for n in re.findall(r"\d+", text.translate(FA_DIGITS))]
    if len(nums) >= 2 and "منهای" in text:
        return f"جواب {nums[0] - nums[1]} است.", []
    if len(nums) >= 2 and ("به‌علاوه" in text or "جمع" in text):
        return f"جواب {nums[0] + nums[1]} است.", []
    if "در متن ذکر نشده" in text:
        return "در متن ذکر نشده", []
    if "ترجمه" in text:
        return "لطفاً به محض اینکه به سلامت به خانه رسیدی به من خبر بده.", []
    return "پاسخ نمونهٔ mock برای تست خط لولهٔ بنچمارک است.", []


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):  # ساکت
        pass

    def do_POST(self):
        if not self.path.rstrip("/").endswith("/chat/completions"):
            self.send_response(404)
            self.end_headers()
            return
        length = int(self.headers.get("Content-Length") or 0)
        payload = json.loads(self.rfile.read(length) or b"{}")
        content, tool_calls = mock_answer(payload.get("messages") or [], payload.get("tools"))
        body = json.dumps({
            "id": "chatcmpl-mock",
            "object": "chat.completion",
            "model": payload.get("model", "mock"),
            "choices": [{
                "index": 0,
                "message": {"role": "assistant", "content": content, "tool_calls": tool_calls},
                "finish_reason": "stop",
            }],
            "usage": {"prompt_tokens": 0, "completion_tokens": 0, "total_tokens": 0},
        }, ensure_ascii=False).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


def main():
    ap = argparse.ArgumentParser(description="سرور mock سازگار با OpenAI برای تست بنچمارک سالیست")
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--port", type=int, default=18080)
    args = ap.parse_args()
    server = ThreadingHTTPServer((args.host, args.port), Handler)
    print(f"mock روی http://{args.host}:{args.port}/v1 بالا آمد (Ctrl+C برای توقف)")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
