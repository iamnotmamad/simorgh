#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بنچمارک فارسی سالیست برای مدل‌های سیمرغ.

دیتاست «Salist Persian Benchmark Suite» (۶ بخش × ۱۱۰ پرامپت = ۶۶۰ پرامپت،
مجوز MIT) و ارزیاب رسمی‌اش (eval.py) را از هاگینگ‌فیس می‌گیرد، روی هر سرور
سازگار با OpenAI (llama-server، Ollama، LM Studio، vLLM و…) اجرا می‌کند و
علاوه بر خروجی JSON رسمی، یک گزارش فارسی خوانا هم می‌سازد.

فقط کتابخانهٔ استاندارد پایتون لازم است؛ هیچ پکیج اضافه‌ای نمی‌خواهد.

نکتهٔ مهم: سیمرغ خودش سرور سازگار با OpenAI ندارد و مدل‌ها را روی گوشی با
LiteRT-LM اجرا می‌کند. پس این ابزار همان وزن‌های مدل را روی یک سرور محلی
می‌سنجد تا مدل‌ها با یک معیار ثابت و قابل‌مقایسه رتبه‌بندی شوند؛ نمره،
نمرهٔ خودِ مدل است، نه سرعت/رفتار اپ روی گوشی.

هشدار امنیتی: بخش «کدنویسی» ارزیاب رسمی، کد پایتون تولیدشده توسط مدل را
بدون سندباکس اجرا می‌کند. روی ماشین اصلی اجراش نکنید؛ داخل ماشین مجازی یا
کانتینر اجرا کنید، یا با ‎--sections‎ آن بخش را کنار بگذارید.
"""

import argparse
import hashlib
import json
import math
import os
import subprocess
import sys
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

DATASET = "sl-hapy/salist-persian-benchmarks"
# نسخهٔ ثابت‌شده (آخرین تغییر ۲۵ دسامبر ۲۰۲۶) تا نمره‌ها بین اجراها قابل‌مقایسه بمانند.
REVISION = "e365c73bd74e8183502b18ac653a159a8e09275d"
BASE = f"https://huggingface.co/datasets/{DATASET}/resolve/{REVISION}"

# نام فایل -> (کلید بخش در eval.py، عنوان فارسی، sha256 نسخهٔ ثابت‌شده)
FILES = {
    "eval.py": ("", "ارزیاب رسمی", "b004c24cd6d10df59b628bb8b789025600db2d987a436098de70a0182a1f273b"),
    "fa_ifeval_110.jsonl": ("ifeval", "پیروی از دستورالعمل فارسی", "a3776a0cf273c43991b1db6d7efa5c060607989421a59366e8f2f0f97a012683"),
    "fa_tools_110.jsonl": ("tools", "فراخوانی ابزار و خویشتن‌داری", "77d378c80eae426b69378ec53bf992ee7c98d83a307a7cb9f08b92f71baf4b83"),
    "fa_reasoning_culture_110.jsonl": ("reasoning", "استدلال و فرهنگ فارسی", "0767c321d1374975eb8d05478f869224311ad3cbf6a9cceed4fe3a9feab5d18a"),
    "fa_rag_hallucination_110.jsonl": ("rag", "درک مطلب و ضد توهم", "b6fc9b43b25ec1b9df6a28f1f6898d937fcb194a36b8d1dba1e0d87fff68003f"),
    "fa_translation_110.jsonl": ("translation", "ترجمهٔ دوطرفه انگلیسی↔فارسی", "7a9f12a5113e363080caaf8e47a005baec30779ffef3808a19eb4e9f62cbfbc4"),
    "fa_coding_110.jsonl": ("coding", "کدنویسی با صورت‌مسئلهٔ فارسی", "80d9e20db9cc155e9d2583aba12725d28757939d8ae4b6db017147066b67371a"),
}
SECTIONS = [v[0] for v in FILES.values() if v[0]]
SECTION_FA = {v[0]: v[1] for v in FILES.values() if v[0]}
PROMPTS_PER_SECTION = 110


def sha256_of(path: Path) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def ensure_dataset(data_dir: Path, download: bool = True) -> None:
    """فایل‌های دیتاست و ارزیاب را (در صورت نیاز) می‌گیرد و هششان را چک می‌کند."""
    data_dir.mkdir(parents=True, exist_ok=True)
    for name, (_, _, expected_hash) in FILES.items():
        path = data_dir / name
        if path.exists() and sha256_of(path) == expected_hash:
            continue
        if not download:
            raise SystemExit(
                f"فایل {name} در {data_dir} نیست یا هشش با نسخهٔ ثابت‌شده نمی‌خواند؛ "
                "بدون ‎--no-download‎ اجرا کنید تا خودش بگیرد."
            )
        url = f"{BASE}/{name}"
        print(f"⬇️  دانلود {name} از {url}")
        tmp = path.with_suffix(path.suffix + ".part")
        req = urllib.request.Request(url, headers={"User-Agent": "simorgh-salist-bench"})
        with urllib.request.urlopen(req, timeout=120) as resp, open(tmp, "wb") as out:
            while True:
                chunk = resp.read(1 << 16)
                if not chunk:
                    break
                out.write(chunk)
        got = sha256_of(tmp)
        if got != expected_hash:
            tmp.unlink(missing_ok=True)
            raise SystemExit(
                f"هش {name} نمی‌خواند (گرفته‌شده {got}، موردانتظار {expected_hash}). "
                "احتمالاً نسخهٔ دیتاست عوض شده؛ REVISION و هش‌ها را به‌روز کنید."
            )
        tmp.replace(path)


def validate_dataset(data_dir: Path) -> dict:
    """شمارش پرامپت هر بخش؛ باید هر بخش دقیقاً ۱۱۰ تا باشد."""
    counts = {}
    for name, (key, _, _) in FILES.items():
        if not key:
            continue
        rows = [ln for ln in (data_dir / name).read_text(encoding="utf-8").splitlines() if ln.strip()]
        for ln in rows:  # هر خط باید JSON معتبر باشد
            json.loads(ln)
        counts[key] = len(rows)
        if len(rows) != PROMPTS_PER_SECTION:
            raise SystemExit(f"بخش {key}: {len(rows)} پرامپت، انتظار {PROMPTS_PER_SECTION} بود.")
    return counts


def redact_url_userinfo(url: str) -> str:
    """آدرس سرور برای گزارش؛ بدون نام کاربری/رمز داخل URL.

    --base-url می‌تواند به شکل http://user:pass@host/v1 داده شود (سرورهای
    پشت basic-auth). گزارش فارسی و متای JSON برای اشتراک‌گذاری ساخته
    می‌شوند، پس اعتبارنامه نباید عیناً داخلشان چاپ شود؛ خود ارزیاب
    همچنان آدرس کامل را می‌گیرد.
    """
    parsed = urllib.parse.urlparse(url)
    if not parsed.username and not parsed.password:
        return url
    host = parsed.hostname or ""
    if ":" in host:  # IPv6
        host = f"[{host}]"
    try:
        port = parsed.port
    except ValueError:
        port = None
    netloc = f"{host}:{port}" if port else host
    return urllib.parse.urlunparse(parsed._replace(netloc=netloc))


def fa_num(n) -> str:
    return str(n).translate(str.maketrans("0123456789", "۰۱۲۳۴۵۶۷۸۹"))


def write_persian_report(result: dict, meta: dict, out_path: Path) -> None:
    overall = result.get("overall", {})
    lines = [
        "# گزارش بنچمارک فارسی سالیست — سیمرغ",
        "",
        f"- **مدل:** `{meta['model']}`",
        f"- **سرور:** `{meta['base_url']}`",
        f"- **تاریخ اجرا:** {meta['ran_at']}",
        f"- **دیتاست:** `{DATASET}` (نسخهٔ `{REVISION[:12]}`، مجوز MIT)",
        f"- **حالت تفکر (thinking):** {'روشن' if meta['enable_thinking'] else 'خاموش'}",
        f"- **دمای نمونه‌برداری:** {fa_num(meta['temperature'])}",
    ]
    if meta["limit"]:
        lines.append(
            f"- **زیرمجموعه:** فقط {fa_num(meta['limit'])} پرامپت اول هر بخش "
            "(اجرای سریع؛ نمره با اجرای کامل ۶۶۰تایی قابل‌مقایسه نیست)"
        )
    lines += [
        "",
        f"## نمرهٔ کلی: {fa_num(overall.get('passed', 0))} از {fa_num(overall.get('total', 0))} "
        f"({fa_num(overall.get('score', 0))}٪) در {fa_num(overall.get('elapsed_sec', 0))} ثانیه",
        "",
        "| بخش | قبول | کل | نمره |",
        "|---|---|---|---|",
    ]
    for key in SECTIONS:
        sec = result.get("sections", {}).get(key)
        if not sec:
            continue
        lines.append(
            f"| {SECTION_FA[key]} | {fa_num(sec['passed'])} | {fa_num(sec['total'])} | {fa_num(sec['score'])}٪ |"
        )
    failed = [
        (SECTION_FA[key], item["id"], item.get("error"))
        for key in SECTIONS
        for item in result.get("sections", {}).get(key, {}).get("items", [])
        if not item["passed"]
    ]
    if failed:
        lines += ["", f"## موارد ردشده ({fa_num(len(failed))} مورد)", ""]
        for title, item_id, err in failed:
            suffix = f" — خطا: `{err}`" if err else ""
            lines.append(f"- {title} · `{item_id}`{suffix}")
    lines += [
        "",
        "> نمره با ارزیاب رسمی سالیست (eval.py) حساب شده و این گزارش فقط خلاصهٔ فارسی آن است؛ "
        "جزئیات کامل در فایل JSON کنار همین گزارش است.",
        "",
    ]
    out_path.write_text("\n".join(lines), encoding="utf-8")


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(
        description="بنچمارک فارسی سالیست (۶۶۰ پرامپت) روی سرور سازگار با OpenAI",
        formatter_class=argparse.ArgumentDefaultsHelpFormatter,
    )
    ap.add_argument("--base-url", default="http://127.0.0.1:8080/v1",
                    help="آدرس سرور سازگار با OpenAI (llama-server/Ollama/LM Studio/vLLM)")
    ap.add_argument("--model", default="default", help="نام مدل روی سرور")
    ap.add_argument("--api-key-env", default="OPENAI_API_KEY",
                    help="نام متغیر محیطی‌ای که کلید API در آن است (اگر سرور کلید می‌خواهد)")
    ap.add_argument("--sections", nargs="*", choices=SECTIONS, default=SECTIONS,
                    help="بخش‌های موردنظر؛ پیش‌فرض هر شش بخش")
    ap.add_argument("--limit", type=int, default=0,
                    help="فقط N پرامپت اول هر بخش (۰ یعنی همهٔ ۱۱۰ تا)؛ برای تست سریع روی مدل کوچک")
    ap.add_argument("--quick", action="store_true", help="معادل ‎--limit 5‎")
    ap.add_argument("--max-tokens", type=int, default=1024)
    ap.add_argument("--temperature", type=float, default=0.0)
    ap.add_argument("--enable-thinking", action="store_true",
                    help="حالت تفکر مدل روشن شود (پیش‌فرض خاموش، مثل ارزیاب رسمی)")
    ap.add_argument("--data-dir", default=str(Path(__file__).parent / "data"),
                    help="پوشهٔ دیتاست؛ اگر نباشد خودش دانلود می‌کند")
    ap.add_argument("--no-download", action="store_true", help="دانلود نکن؛ فقط فایل‌های موجود")
    ap.add_argument("--out-dir", default=str(Path(__file__).parent / "results"),
                    help="پوشهٔ خروجی گزارش JSON و فارسی")
    ap.add_argument("--dry-run", action="store_true",
                    help="فقط دیتاست را بگیرد و اعتبارسنجی کند؛ به سرور وصل نمی‌شود")
    args = ap.parse_args(argv)

    # Validate before downloading anything or launching the evaluator: a
    # negative --limit was passed through to eval.py while the report
    # claimed a "-5 prompt" subset, --limit above
    # the section size silently ran everything under a subset label, an
    # empty --sections produced a broken evaluator command, and nan/inf or
    # negative temperature / non-positive max-tokens only failed deep inside
    # the server call after the dataset download.
    if not args.sections:
        ap.error("--sections must name at least one section")
    args.sections = list(dict.fromkeys(args.sections))
    if args.limit < 0 or args.limit > PROMPTS_PER_SECTION:
        ap.error(f"--limit must be between 0 and {PROMPTS_PER_SECTION}")
    if args.max_tokens <= 0:
        ap.error("--max-tokens must be positive")
    if not math.isfinite(args.temperature) or args.temperature < 0:
        ap.error("--temperature must be a finite, non-negative number")
    # Blank/whitespace string arguments slipped past the checks above and
    # only failed deep inside the evaluator after the dataset download --
    # or worse, did not fail at all: Path("") is the current directory, so
    # --data-dir "" / --out-dir "" silently downloaded the dataset into and
    # wrote reports to wherever the command happened to run, and a blank
    # --api-key-env silently sent no API key. Trim the values that are
    # passed on, and reject the ones that are empty or unusable up front.
    args.base_url = args.base_url.strip()
    parsed_base_url = urllib.parse.urlparse(args.base_url)
    if parsed_base_url.scheme not in ("http", "https") or not parsed_base_url.netloc:
        ap.error("--base-url must be an http(s) URL, e.g. http://127.0.0.1:8080/v1")
    args.model = args.model.strip()
    if not args.model:
        ap.error("--model must not be blank")
    if not args.api_key_env.strip().isidentifier():
        ap.error("--api-key-env must name an environment variable")
    args.api_key_env = args.api_key_env.strip()
    if not args.data_dir.strip():
        ap.error("--data-dir must not be blank")
    if not args.out_dir.strip():
        ap.error("--out-dir must not be blank")

    if args.quick and not args.limit:
        args.limit = 5
    data_dir = Path(args.data_dir)
    ensure_dataset(data_dir, download=not args.no_download)
    counts = validate_dataset(data_dir)
    print("✅ دیتاست سالم است:", "، ".join(f"{SECTION_FA[k]} {fa_num(v)}" for k, v in counts.items()),
          f"— مجموع {fa_num(sum(counts.values()))} پرامپت")
    if args.dry_run:
        return 0

    out_dir = Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    stamp = datetime.now().strftime("%Y%m%d-%H%M%S")
    safe_model = "".join(c if c.isalnum() or c in "-_." else "-" for c in args.model)
    json_out = out_dir / f"salist-{safe_model}-{stamp}.json"
    md_out = out_dir / f"salist-{safe_model}-{stamp}.md"

    cmd = [
        sys.executable, str(data_dir / "eval.py"),
        "--base-url", args.base_url,
        "--model", args.model,
        "--data-dir", str(data_dir),
        "--sections", *args.sections,
        "--max-tokens", str(args.max_tokens),
        "--temperature", str(args.temperature),
        "--out", str(json_out),
    ]
    if args.limit:
        cmd += ["--limit", str(args.limit)]
    if args.enable_thinking:
        cmd.append("--enable-thinking")
    env = dict(os.environ)
    api_key = os.environ.get(args.api_key_env, "")
    if api_key:
        env["OPENAI_API_KEY"] = api_key
    print("▶️  اجرای ارزیاب رسمی سالیست…")
    proc = subprocess.run(cmd, env=env)
    if proc.returncode != 0 or not json_out.exists():
        print("❌ ارزیاب رسمی ناموفق بود؛ سرور و نام مدل را چک کنید.", file=sys.stderr)
        return proc.returncode or 1

    result = json.loads(json_out.read_text(encoding="utf-8"))
    meta = {
        "model": args.model,
        "base_url": redact_url_userinfo(args.base_url),
        "ran_at": datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds"),
        "enable_thinking": bool(args.enable_thinking),
        "temperature": args.temperature,
        "limit": args.limit,
        "sections": args.sections,
        "dataset": DATASET,
        "dataset_revision": REVISION,
    }
    result["simorgh_meta"] = meta
    json_out.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
    write_persian_report(result, meta, md_out)
    overall = result["overall"]
    print(f"🏁 نمرهٔ کلی: {fa_num(overall['passed'])} از {fa_num(overall['total'])} "
          f"({fa_num(overall['score'])}٪)")
    print(f"📄 گزارش فارسی: {md_out}")
    print(f"🧾 خروجی JSON: {json_out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
