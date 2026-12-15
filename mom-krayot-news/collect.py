#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""collect.py - כלי עזר לאיסוף חדשות הקריות. ספריית פייתון סטנדרטית בלבד, בלי התקנות.

פקודות:
  python3 collect.py fetch [--hours 24] [--max 25] [--keep-weak] [--json]   אוסף, מסנן, מסיר כפילויות, מדפיס פריטים חדשים
  python3 collect.py mark-sent                                   אחרי ששלחת לאמא: מסמן שהפריטים האחרונים נשלחו
  python3 collect.py check                                       בודק שקובץ המקורות תקין ואילו מקורות עובדים
  python3 collect.py test-feed URL                               בודק כתובת RSS חדשה: האם נפתחת, כמה פריטים, ומתי הכי חדש
  python3 collect.py discover URL                               מחפש כתובות RSS בעמוד של אתר
  python3 collect.py add-feed "שם" URL [--no-keyword]           מוסיף מקור RSS מאושר ל-sources.json

fetch לא מסמן כלום כנשלח. רק mark-sent מסמן, ורק אחרי ששלחת.
"""
import argparse, difflib, email.utils, html, json, os, re, sys, time, urllib.error, urllib.parse, urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone

HERE = os.path.dirname(os.path.abspath(__file__))
SOURCES = os.path.join(HERE, "sources.json")
STATE = os.path.join(HERE, "state")
SEEN = os.path.join(STATE, "seen.json")
LAST = os.path.join(STATE, "last_run.json")
UA = {"User-Agent": "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124 Safari/537.36"}

try:
    from zoneinfo import ZoneInfo
    IL = ZoneInfo("Asia/Jerusalem")
except Exception:  # אין מידע אזורי במחשב: קירוב לשעון חורף
    IL = timezone(timedelta(hours=2))


def http(url, timeout=15, tries=3):
    last = None
    for n in range(tries):
        try:
            req = urllib.request.Request(url, headers=UA)
            return urllib.request.urlopen(req, timeout=timeout).read().decode("utf-8", "replace")
        except urllib.error.HTTPError as e:
            last = e
            if e.code not in (429, 503):
                break
            time.sleep(2.5 * (n + 1))
        except Exception as e:
            last = e
            time.sleep(1)
    raise last


def parse_dt(s):
    if not s:
        return None
    try:
        d = email.utils.parsedate_to_datetime(s)
    except Exception:
        try:
            d = datetime.fromisoformat(s.strip().replace("Z", "+00:00"))
        except Exception:
            return None
    return d if d.tzinfo else d.replace(tzinfo=timezone.utc)


def parse_feed(xml, default_source=""):
    out = []
    try:
        root = ET.fromstring(xml.lstrip())
    except ET.ParseError:
        return out
    A = "{http://www.w3.org/2005/Atom}"
    for it in root.iter("item"):
        src = it.find("source")
        out.append({
            "title": html.unescape(it.findtext("title") or "").strip(),
            "link": (it.findtext("link") or "").strip(),
            "source": (src.text if src is not None and src.text else default_source).strip(),
            "dt": parse_dt(it.findtext("pubDate") or it.findtext("{http://purl.org/dc/elements/1.1/}date")),
            "summary": html.unescape(re.sub(r"<[^>]+>", " ", it.findtext("description") or ""))[:300].strip(),
        })
    for e in root.iter(A + "entry"):
        ln = e.find(A + "link[@rel='alternate']")
        ln = ln if ln is not None else e.find(A + "link")
        out.append({
            "title": html.unescape(e.findtext(A + "title") or "").strip(),
            "link": ln.get("href", "") if ln is not None else "",
            "source": default_source,
            "dt": parse_dt(e.findtext(A + "published") or e.findtext(A + "updated")),
            "summary": html.unescape(re.sub(r"<[^>]+>", " ", e.findtext(A + "summary") or ""))[:300].strip(),
        })
    return out


def norm_text(s):
    """מנרמל עברית להשוואה: קרית=קריית, בלי ניקוד, בלי סימנים."""
    s = (s or "").replace("קרית", "קריית").replace("קריית", "קריית")
    s = re.sub(r"[\u0591-\u05C7]", "", s)
    s = re.sub(r"[^\w\s]", " ", s.lower())
    return re.sub(r"\s+", " ", s).strip()


def norm_title(title, source=""):
    t = title
    for sep in (" - ", " | ", " – "):
        if sep in t:
            head, tail = t.rsplit(sep, 1)
            if len(tail) < 40:
                t = head
    return norm_text(t)


def same_story(a, b):
    """דומה אם הכותרות חולקות הרבה מילים משמעותיות (לאותה כתבה במקורות שונים)."""
    wa = {w for w in a.split() if len(w) > 2}
    wb = {w for w in b.split() if len(w) > 2}
    if len(wa) < 4 or len(wb) < 4:
        return False
    return len(wa & wb) / min(len(wa), len(wb)) >= 0.6


def norm_url(u):
    p = urllib.parse.urlsplit(u)
    q = [(k, v) for k, v in urllib.parse.parse_qsl(p.query) if not k.startswith(("utm_", "fbclid", "ocid"))]
    return (p.netloc.lower().replace("www.", "") + p.path.rstrip("/") + ("?" + urllib.parse.urlencode(q) if q else ""))


def load_json(path, default):
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return default


def save_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
    os.replace(tmp, path)


def build_urls(src, hours):
    """מחזיר רשימת (שם_מקור, כתובת, עיר או None, צריך_מילת_מפתח)."""
    jobs = []
    tmpl = src.get("google_news_url")
    for c in src.get("cities", []):
        for qt in src.get("query_templates", ["{city}"]):
            q = qt.replace("{city}", c["search"])
            if " " in c["search"] or " " in q:
                pass
            url = tmpl.replace("{q}", urllib.parse.quote_plus(q)).replace("{hours}", str(int(hours)))
            jobs.append(("Google News", url, c["name"], False))
    for f in src.get("feeds", []):
        jobs.append((f.get("name", f["url"]), f["url"], None, f.get("needs_keyword", True)))
    return jobs


def fetch_all(src, hours):
    items, errors = [], []
    for name, url, city, need_kw in build_urls(src, hours):
        try:
            for it in parse_feed(http(url), name):
                it["city_query"] = city
                it["need_kw"] = need_kw
                items.append(it)
        except Exception as e:
            errors.append(f"{name} {city or ''}: {type(e).__name__} {e}")
        time.sleep(0.4)
    return items, errors


def cmd_fetch(a):
    src = load_json(SOURCES, None)
    if not src:
        sys.exit("sources.json לא נמצא או לא תקין")
    hours = a.hours or src.get("hours", 24)
    seen = load_json(SEEN, {"items": {}})
    now = datetime.now(timezone.utc)
    seen["items"] = {k: v for k, v in seen["items"].items() if now.timestamp() - v < 14 * 86400}
    kws = [norm_text(k) for k in src.get("area_keywords", [])]
    sens = [norm_text(k) for k in src.get("sensitive_keywords", [])]
    blocked = [norm_text(k) for k in src.get("blocked_title_words", [])]
    raw, errors = fetch_all(src, hours)
    stats = {"raw": len(raw), "old": 0, "no_area": 0, "seen": 0, "dup": 0, "blocked": 0, "weak": 0}
    keep, keys, titles = [], set(), []
    for it in sorted(raw, key=lambda x: x["dt"] or datetime.min.replace(tzinfo=timezone.utc), reverse=True):
        if not it["title"] or not it["link"]:
            continue
        if it["dt"] is None or now - it["dt"] > timedelta(hours=hours) or it["dt"] > now + timedelta(hours=2):
            stats["old"] += 1
            continue
        text = norm_text(it["title"] + " " + it["summary"])
        if any(b in norm_text(it["title"]) for b in blocked):
            stats["blocked"] += 1
            continue
        if it["need_kw"] and not any(k in text for k in kws):
            stats["no_area"] += 1
            continue
        if it["city_query"] and not any(k in text for k in kws):
            # תוצאת חיפוש שלא מזכירה את האזור בכותרת או בתקציר: חשודה, מסומנת במקום להיזרק
            it["weak_area"] = True
            if not a.keep_weak:
                stats["weak"] += 1
                continue
        nt, nu = norm_title(it["title"]), norm_url(it["link"])
        if nt in seen["items"] or nu in seen["items"]:
            stats["seen"] += 1
            continue
        if nt in keys or nu in keys or any(difflib.SequenceMatcher(None, nt, t).ratio() > 0.82 or same_story(nt, t) for t in titles):
            stats["dup"] += 1
            continue
        keys.update((nt, nu))
        titles.append(nt)
        keep.append({
            "title": it["title"], "source": it["source"], "link": it["link"],
            "time_il": it["dt"].astimezone(IL).strftime("%d/%m %H:%M"),
            "city_hint": it["city_query"] or "",
            "sensitive": any(k in text for k in sens),
            "weak_area": bool(it.get("weak_area")),
            "summary": it["summary"] if it["summary"] and not norm_text(it["summary"]).startswith(norm_text(it["title"])[:25]) else "",
            "_keys": [nt, nu],
        })
    keep = keep[: a.max]
    save_json(LAST, {"at": now.isoformat(), "items": keep})
    out = [{k: v for k, v in i.items() if k != "_keys"} for i in keep]
    if a.json:
        print(json.dumps({"stats": stats, "errors": errors, "items": out}, ensure_ascii=False, indent=1))
        return
    print(f"נאספו {stats['raw']} פריטים גולמיים; חדשים אחרי סינון: {len(out)}  (ישנים {stats['old']}, לא מהאזור {stats['no_area']}, כבר נשלחו {stats['seen']}, כפולים {stats['dup']}, לא ברור שקשור לאזור {stats['weak']})")
    for e in errors:
        print("שגיאה:", e)
    for n, i in enumerate(out, 1):
        flags = (" [רגיש]" if i["sensitive"] else "") + (" [אזור לא ודאי]" if i["weak_area"] else "")
        print(f"\n{n}. {i['title']}{flags}\n   {i['source']} | {i['time_il']} | {i['city_hint']}\n   {i['link']}")
        if i["summary"]:
            print("   " + i["summary"][:200])


def cmd_mark(a):
    last = load_json(LAST, None)
    if not last:
        sys.exit("אין ריצה אחרונה לסמן")
    seen = load_json(SEEN, {"items": {}})
    ts = time.time()
    ids = None
    if a.ids:
        ids = {int(x) for x in a.ids.split(",") if x.strip()}
    n = 0
    for idx, it in enumerate(last["items"], 1):
        if ids is not None and idx not in ids:
            continue
        for k in it["_keys"]:
            seen["items"][k] = ts
        n += 1
    save_json(SEEN, seen)
    print(f"סומנו {n} פריטים כנשלחו")


def cmd_check(a):
    src = load_json(SOURCES, None)
    if not src:
        sys.exit("sources.json לא תקין")
    print("ערים:", len(src.get("cities", [])), "| תבניות:", len(src.get("query_templates", [])), "| מקורות RSS נוספים:", len(src.get("feeds", [])))
    for f in src.get("feeds", []):
        print(("  ✓ " if feed_ok(f["url"]) else "  ✗ ") + f.get("name", f["url"]))
    u = build_urls(src, 24)[0]
    print("בדיקת חיפוש לדוגמה:", "תקין" if feed_ok(u[1]) else "לא עובד", "-", u[1])


def feed_ok(url):
    try:
        return len(parse_feed(http(url, tries=2))) > 0
    except Exception:
        return False


def cmd_test_feed(a):
    try:
        items = parse_feed(http(a.url))
    except Exception as e:
        print("לא נפתח:", e)
        return
    if not items:
        print("נפתח, אבל אין בו פריטים שאפשר לקרוא (לא RSS תקין?)")
        return
    dts = [i["dt"] for i in items if i["dt"]]
    newest = max(dts).astimezone(IL).strftime("%d/%m/%Y %H:%M") if dts else "לא ידוע"
    print(f"תקין. {len(items)} פריטים. הכי חדש: {newest}")
    for i in items[:3]:
        print(" -", i["title"][:90])


def cmd_discover(a):
    page = http(a.url)
    base = a.url
    found = set()
    for m in re.finditer(r"<link[^>]+>", page, re.I):
        tag = m.group(0)
        if re.search(r"(rss|atom)\+xml", tag, re.I):
            h = re.search(r'href=["\']([^"\']+)', tag)
            if h:
                found.add(urllib.parse.urljoin(base, h.group(1)))
    root = "{0.scheme}://{0.netloc}".format(urllib.parse.urlsplit(a.url))
    for p in ("/feed", "/rss", "/feed/", "/rss.xml", "/?feed=rss2"):
        if feed_ok(root + p):
            found.add(root + p)
    print("\n".join(sorted(found)) if found else "לא נמצא RSS באתר הזה. אפשר להסתמך על חיפוש החדשות של גוגל.")


def cmd_add_feed(a):
    src = load_json(SOURCES, {})
    if not feed_ok(a.url):
        sys.exit("הכתובת לא עובדת, לא נוספה")
    if any(f["url"] == a.url for f in src.get("feeds", [])):
        sys.exit("כבר קיים")
    src.setdefault("feeds", []).append({"name": a.name, "url": a.url, "needs_keyword": not a.no_keyword})
    save_json(SOURCES, src)
    print("נוסף:", a.name)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sp = p.add_subparsers(dest="cmd", required=True)
    f = sp.add_parser("fetch"); f.add_argument("--hours", type=float); f.add_argument("--max", type=int, default=25); f.add_argument("--keep-weak", action="store_true", help="לכלול גם תוצאות שהאזור לא מוזכר בהן"); f.add_argument("--json", action="store_true"); f.set_defaults(fn=cmd_fetch)
    m = sp.add_parser("mark-sent"); m.add_argument("--ids", help="מספרים מופרדים בפסיק; בלי זה מסמן הכל"); m.set_defaults(fn=cmd_mark)
    c = sp.add_parser("check"); c.set_defaults(fn=cmd_check)
    t = sp.add_parser("test-feed"); t.add_argument("url"); t.set_defaults(fn=cmd_test_feed)
    d = sp.add_parser("discover"); d.add_argument("url"); d.set_defaults(fn=cmd_discover)
    af = sp.add_parser("add-feed"); af.add_argument("name"); af.add_argument("url"); af.add_argument("--no-keyword", action="store_true"); af.set_defaults(fn=cmd_add_feed)
    a = p.parse_args()
    a.fn(a)


if __name__ == "__main__":
    main()
