#!/usr/bin/env python3
"""Frugal daily stats collector for Noteelus.

Collects:
  1. GitHub Releases download counts (Noteelus/noteelus.github.io)
  2. GitHub repo stats (Noteelus/noteelus.github.io + Noteelus/Noteelus)
  3. GitHub Traffic 14-day views, clones, referrers, paths (optional via GH_TRAFFIC_TOKEN)
  4. Google Search Console 90d daily + 28d top queries/pages/countries/devices (optional via Service Account)
  5. Community forum aggregates from Firestore `threads` collection

Writes ONLY 2 Firestore documents per run (plus annual archive docs only when history > 400 days):
  - publicStats/summary   (< 1 KB, public read)
  - adminStats/dashboard  (~30-80 KB, admin-only read)

Uses Python stdlib only for HTTP/JSON; lazy-imports `google-auth` only when Firestore/GSC credentials are provided.
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import math
import os
import pathlib
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
from typing import Any

USER_AGENT = "Noteelus-Stats-Sync/1.0 (+https://noteelus.github.io/)"
FIRESTORE_SCOPE = "https://www.googleapis.com/auth/datastore"
GSC_SCOPE = "https://www.googleapis.com/auth/webmasters.readonly"
MAX_HISTORY_DAYS = 400
RECENT_RELEASES_LIMIT = 25


# ---------------------------------------------------------------------------
# HTTP helpers
# ---------------------------------------------------------------------------


def http_json(
    url: str,
    method: str = "GET",
    headers: dict[str, str] | None = None,
    payload: Any = None,
    timeout: int = 30,
) -> tuple[int, Any]:
    hdrs = {"User-Agent": USER_AGENT, "Accept": "application/json"}
    if headers:
        hdrs.update(headers)
    data = None
    if payload is not None:
        data = json.dumps(payload, separators=(",", ":")).encode("utf-8")
        hdrs.setdefault("Content-Type", "application/json")
    req = urllib.request.Request(url, data=data, headers=hdrs, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8")
            return resp.status, json.loads(raw) if raw else None
    except urllib.error.HTTPError as e:
        raw = ""
        try:
            raw = e.read().decode("utf-8", errors="replace")
        except Exception:
            pass
        try:
            body = json.loads(raw) if raw else {"error": e.reason}
        except Exception:
            body = {"error": raw[:400] or str(e.reason)}
        return e.code, body


# ---------------------------------------------------------------------------
# Firestore REST value encoding / decoding
# ---------------------------------------------------------------------------


def to_fs_value(v: Any) -> dict[str, Any]:
    # Check bool before int because bool is a subclass of int in Python.
    if isinstance(v, bool):
        return {"booleanValue": v}
    if v is None:
        return {"nullValue": None}
    if isinstance(v, int):
        return {"integerValue": str(v)}
    if isinstance(v, float):
        if math.isnan(v) or math.isinf(v):
            return {"doubleValue": 0.0}
        return {"doubleValue": v}
    if isinstance(v, str):
        return {"stringValue": v}
    if isinstance(v, (list, tuple)):
        return {"arrayValue": {"values": [to_fs_value(x) for x in v]}}
    if isinstance(v, dict):
        return {"mapValue": {"fields": {str(k): to_fs_value(val) for k, val in v.items()}}}
    return {"stringValue": str(v)}


def to_fs_fields(doc: dict[str, Any]) -> dict[str, Any]:
    return {str(k): to_fs_value(v) for k, v in doc.items()}


def from_fs_value(obj: dict[str, Any]) -> Any:
    if not isinstance(obj, dict):
        return None
    if "stringValue" in obj:
        return obj["stringValue"]
    if "integerValue" in obj:
        return int(obj["integerValue"])
    if "doubleValue" in obj:
        return float(obj["doubleValue"])
    if "booleanValue" in obj:
        return bool(obj["booleanValue"])
    if "nullValue" in obj:
        return None
    if "timestampValue" in obj:
        return obj["timestampValue"]
    if "arrayValue" in obj:
        vals = obj["arrayValue"].get("values") or []
        return [from_fs_value(x) for x in vals]
    if "mapValue" in obj:
        fields = obj["mapValue"].get("fields") or {}
        return {k: from_fs_value(v) for k, v in fields.items()}
    return None


def from_fs_doc(resp: dict[str, Any] | None) -> dict[str, Any]:
    if not resp or not isinstance(resp, dict):
        return {}
    fields = resp.get("fields") or {}
    return {k: from_fs_value(v) for k, v in fields.items()}


# ---------------------------------------------------------------------------
# Google Service Account auth (lazy import so --dry-run needs zero packages)
# ---------------------------------------------------------------------------


def load_service_account_info() -> dict[str, Any] | None:
    raw = os.environ.get("FIREBASE_SERVICE_ACCOUNT", "").strip()
    if raw:
        return json.loads(raw)
    path = os.environ.get("FIREBASE_SERVICE_ACCOUNT_FILE", "").strip()
    if path and os.path.isfile(path):
        with open(path, "r", encoding="utf-8") as f:
            return json.load(f)
    return None


def get_oauth_token(sa_info: dict[str, Any], scopes: list[str]) -> str:
    from google.auth.transport.requests import Request  # type: ignore[import-not-found]
    from google.oauth2 import service_account  # type: ignore[import-not-found]

    creds = service_account.Credentials.from_service_account_info(sa_info, scopes=scopes)
    creds.refresh(Request())
    if not creds.token:
        raise RuntimeError("Failed to obtain OAuth2 access token.")
    return creds.token


# ---------------------------------------------------------------------------
# Firestore REST read / write
# ---------------------------------------------------------------------------


def fs_base_url(project_id: str) -> str:
    return f"https://firestore.googleapis.com/v1/projects/{project_id}/databases/(default)/documents"


def fs_get_doc(project_id: str, token: str, doc_path: str) -> dict[str, Any] | None:
    url = f"{fs_base_url(project_id)}/{doc_path}"
    status, body = http_json(url, headers={"Authorization": f"Bearer {token}"})
    if status == 404:
        return None
    if status >= 400:
        raise RuntimeError(f"Firestore GET {doc_path} failed ({status}): {body}")
    return from_fs_doc(body)


def fs_set_doc(project_id: str, token: str, doc_path: str, data: dict[str, Any]) -> None:
    url = f"{fs_base_url(project_id)}/{doc_path}"
    payload = {"fields": to_fs_fields(data)}
    status, body = http_json(
        url,
        method="PATCH",
        headers={"Authorization": f"Bearer {token}"},
        payload=payload,
    )
    if status >= 400:
        raise RuntimeError(f"Firestore PATCH {doc_path} failed ({status}): {body}")


def fs_delete_doc(project_id: str, token: str, doc_path: str) -> None:
    url = f"{fs_base_url(project_id)}/{doc_path}"
    status, body = http_json(url, method="DELETE", headers={"Authorization": f"Bearer {token}"})
    if status >= 400 and status != 404:
        raise RuntimeError(f"Firestore DELETE {doc_path} failed ({status}): {body}")


# ---------------------------------------------------------------------------
# Data collectors
# ---------------------------------------------------------------------------


DELTA_ASSET_RE = re.compile(
    r"^Noteelus-delta-[^-]+-to-[^-]+-(mac-apple-silicon|mac-intel|windows|linux-x64|android)\.ndelta$",
    re.I,
)
DELTA_PLATFORM_MAP = {
    "mac-apple-silicon": "macArm",
    "mac-intel": "macIntel",
    "windows": "windows",
    "linux-x64": "linux",
    "android": "android",
}


def classify_asset_detail(name: str) -> tuple[str, str]:
    """Returns (platform_category, kind) where kind is 'full', 'delta', or 'meta'."""
    if name.lower().endswith(".zsync"):
        return "other", "meta"
    m = DELTA_ASSET_RE.match(name)
    if m:
        return DELTA_PLATFORM_MAP[m.group(1).lower()], "delta"
    return classify_asset(name), "full"


def classify_asset(name: str) -> str:
    if name.lower().endswith(".zsync"):
        return "other"
    m = DELTA_ASSET_RE.match(name)
    if m:
        return DELTA_PLATFORM_MAP[m.group(1).lower()]
    if re.search(r"android.*\.apk$", name, re.I):
        return "android"
    if re.search(r"windows.*\.exe$", name, re.I):
        return "windows"
    if re.search(r"mac.*(intel|x86_64|x64).*\.pkg$", name, re.I):
        return "macIntel"
    if re.search(r"mac.*(apple-silicon|arm64).*\.pkg$", name, re.I) or (
        re.search(r"mac.*\.pkg$", name, re.I)
        and not re.search(r"(intel|x86_64|x64)", name, re.I)
    ):
        return "macArm"
    if re.search(r"linux.*\.AppImage$", name, re.I):
        return "linux"
    return "other"


def gh_headers(token: str | None) -> dict[str, str]:
    h = {"Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28"}
    if token:
        h["Authorization"] = f"Bearer {token}"
    return h


def fetch_releases(
    site_repo: str,
    gh_token: str | None,
    today_dt: dt.date | None = None,
) -> dict[str, Any]:
    headers = gh_headers(gh_token)
    if today_dt is None:
        today_dt = dt.datetime.now(dt.timezone.utc).date()
    cutoff_7 = (today_dt - dt.timedelta(days=6)).isoformat()
    cutoff_30 = (today_dt - dt.timedelta(days=29)).isoformat()

    all_releases: list[dict[str, Any]] = []
    page = 1
    while page <= 100:
        url = f"https://api.github.com/repos/{site_repo}/releases?per_page=100&page={page}"
        status, batch = http_json(url, headers=headers)
        if status >= 400 or not isinstance(batch, list):
            raise RuntimeError(f"GitHub releases API failed ({status}): {batch}")
        if not batch:
            break
        all_releases.extend(batch)
        if len(batch) < 100:
            break
        page += 1

    short_map = {
        "android": "a",
        "windows": "w",
        "macArm": "ms",
        "macIntel": "mi",
        "linux": "l",
    }

    parsed_releases: list[dict[str, Any]] = []
    latest_version = ""
    latest_date = ""
    latest_beta_version = ""
    zsync_checks = 0

    for rel in all_releases:
        if rel.get("draft"):
            continue
        is_pre = bool(rel.get("prerelease"))
        tag = str(rel.get("tag_name") or "")
        pub = str(rel.get("published_at") or rel.get("created_at") or "")[:10]
        if not latest_beta_version:
            latest_beta_version = tag
        if not latest_version and not is_pre:
            latest_version = tag
            latest_date = pub

        full_assets: list[tuple[str, int]] = []
        delta_assets: list[tuple[str, int]] = []
        for asset in rel.get("assets") or []:
            cnt = int(asset.get("download_count") or 0)
            cat, kind = classify_asset_detail(str(asset.get("name") or ""))
            if kind == "meta":
                zsync_checks += cnt
                continue
            if kind == "delta":
                delta_assets.append((cat, cnt))
            else:
                full_assets.append((cat, cnt))
        parsed_releases.append(
            {
                "tag": tag,
                "date": pub,
                "prerelease": is_pre,
                "full_assets": full_assets,
                "delta_assets": delta_assets,
            }
        )

    # Estimate empirical Linux AppImage bot offset (e.g. AppImage indexers) over recent flat releases
    linux_offset_samples: list[int] = []
    for pr in parsed_releases[:30]:
        non_l_vals = [c for cat, c in pr["full_assets"] if cat in ("android", "windows", "macArm", "macIntel")]
        l_vals = [c for cat, c in pr["full_assets"] if cat == "linux"]
        if len(non_l_vals) >= 3 and len(l_vals) == 1 and (max(non_l_vals) - min(non_l_vals) <= 1):
            linux_offset_samples.append(max(0, l_vals[0] - min(non_l_vals)))
    linux_bot_offset = (
        min(3, sorted(linux_offset_samples)[len(linux_offset_samples) // 4])
        if len(linux_offset_samples) >= 3
        else 0
    )

    def empty_window() -> dict[str, Any]:
        return {
            "total": 0,
            "full": 0,
            "delta": 0,
            "raw": 0,
            "noise": 0,
            "releases": 0,
            "stableTotal": 0,
            "betaTotal": 0,
            "stableReleases": 0,
            "betaReleases": 0,
            "platforms": {"android": 0, "windows": 0, "macArm": 0, "macIntel": 0, "linux": 0, "other": 0},
            "deltaPlatforms": {"android": 0, "windows": 0, "macArm": 0, "macIntel": 0, "linux": 0},
        }

    platforms = {"android": 0, "windows": 0, "macArm": 0, "macIntel": 0, "linux": 0, "other": 0}
    delta_platforms = {"android": 0, "windows": 0, "macArm": 0, "macIntel": 0, "linux": 0}
    est_platforms = {"android": 0, "windows": 0, "macArm": 0, "macIntel": 0, "linux": 0, "other": 0}
    est_delta_platforms = {"android": 0, "windows": 0, "macArm": 0, "macIntel": 0, "linux": 0}
    win7 = empty_window()
    win30 = empty_window()

    total = 0
    delta_total = 0
    est_total = 0
    est_delta_total = 0
    recent: list[dict[str, Any]] = []

    for pr in parsed_releases:
        tag = pr["tag"]
        pub = pr["date"]
        full_assets = pr["full_assets"]
        delta_assets = pr["delta_assets"]

        delta_floor = min(c for _, c in delta_assets) if len(delta_assets) >= 3 else 0
        non_linux_full = [c for cat, c in full_assets if cat in ("android", "windows", "macArm", "macIntel")]
        full_floor = min(non_linux_full) if len(non_linux_full) >= 3 else 0

        rel_p = {"a": 0, "w": 0, "ms": 0, "mi": 0, "l": 0}
        rel_dp = {"a": 0, "w": 0, "ms": 0, "mi": 0, "l": 0}
        rel_ep = {"a": 0, "w": 0, "ms": 0, "mi": 0, "l": 0}
        rel_edp = {"a": 0, "w": 0, "ms": 0, "mi": 0, "l": 0}
        rel_total = 0
        rel_delta = 0
        rel_est_total = 0
        rel_est_delta = 0

        for cat, cnt in full_assets:
            asset_floor = (full_floor + linux_bot_offset) if (cat == "linux" and full_floor > 0) else full_floor
            est_cnt = max(0, cnt - asset_floor)
            platforms[cat] += cnt
            est_platforms[cat] += est_cnt
            rel_total += cnt
            rel_est_total += est_cnt
            sk = short_map.get(cat)
            if sk is not None:
                rel_p[sk] += cnt
                rel_ep[sk] += est_cnt

        for cat, cnt in delta_assets:
            est_cnt = max(0, cnt - delta_floor)
            platforms[cat] += cnt
            est_platforms[cat] += est_cnt
            rel_total += cnt
            rel_delta += cnt
            rel_est_total += est_cnt
            rel_est_delta += est_cnt
            if cat in delta_platforms:
                delta_platforms[cat] += cnt
                est_delta_platforms[cat] += est_cnt
            sk = short_map.get(cat)
            if sk is not None:
                rel_p[sk] += cnt
                rel_dp[sk] += cnt
                rel_ep[sk] += est_cnt
                rel_edp[sk] += est_cnt

        total += rel_total
        delta_total += rel_delta
        est_total += rel_est_total
        est_delta_total += rel_est_delta

        for win, cutoff in ((win7, cutoff_7), (win30, cutoff_30)):
            if pub >= cutoff:
                win["releases"] += 1
                win["raw"] += rel_total
                win["total"] += rel_est_total
                win["delta"] += rel_est_delta
                win["full"] += max(0, rel_est_total - rel_est_delta)
                win["noise"] += max(0, rel_total - rel_est_total)
                if pr["prerelease"]:
                    win["betaReleases"] += 1
                    win["betaTotal"] += rel_est_total
                else:
                    win["stableReleases"] += 1
                    win["stableTotal"] += rel_est_total
                for cat, cnt in full_assets:
                    asset_floor = (full_floor + linux_bot_offset) if (cat == "linux" and full_floor > 0) else full_floor
                    win["platforms"][cat] += max(0, cnt - asset_floor)
                for cat, cnt in delta_assets:
                    est_cnt = max(0, cnt - delta_floor)
                    win["platforms"][cat] += est_cnt
                    if cat in win["deltaPlatforms"]:
                        win["deltaPlatforms"][cat] += est_cnt

        if len(recent) < RECENT_RELEASES_LIMIT:
            rel_entry: dict[str, Any] = {
                "tag": tag,
                "date": pub,
                "total": rel_total,
                "d": rel_delta,
                "p": rel_p,
                "dp": rel_dp,
                "est": rel_est_total,
                "estD": rel_est_delta,
                "bf": max(0, rel_total - rel_est_total),
                "ep": rel_ep,
                "edp": rel_edp,
            }
            if pr["prerelease"]:
                rel_entry["pre"] = True
            recent.append(rel_entry)

    published_count = len(parsed_releases)
    return {
        "total": total,
        "fullTotal": max(0, total - delta_total),
        "deltaTotal": delta_total,
        "estTotal": est_total,
        "estFullTotal": max(0, est_total - est_delta_total),
        "estDeltaTotal": est_delta_total,
        "botNoiseTotal": max(0, total - est_total),
        "linuxBotOffset": linux_bot_offset,
        "estPlatforms": est_platforms,
        "estDeltaPlatforms": est_delta_platforms,
        "estRecent7d": win7,
        "estRecent30d": win30,
        "zsyncChecks": zsync_checks,
        "releasesCount": published_count,
        "latestVersion": latest_version,
        "latestBetaVersion": latest_beta_version,
        "latestDate": latest_date,
        "platforms": platforms,
        "deltaPlatforms": delta_platforms,
        "recentReleases": recent,
    }


def fetch_repos(site_repo: str, app_repo: str, gh_token: str | None) -> dict[str, Any]:
    headers = gh_headers(gh_token)
    repos_out: dict[str, Any] = {}
    total_stars = 0
    total_forks = 0
    for key, full_name in (("site", site_repo), ("app", app_repo)):
        url = f"https://api.github.com/repos/{full_name}"
        status, body = http_json(url, headers=headers)
        if status >= 400 or not isinstance(body, dict):
            repos_out[key] = {"name": full_name, "error": f"HTTP {status}"}
            continue
        stars = int(body.get("stargazers_count") or 0)
        forks = int(body.get("forks_count") or 0)
        issues = int(body.get("open_issues_count") or 0)
        watchers = int(body.get("subscribers_count") or 0)
        total_stars += stars
        total_forks += forks
        repos_out[key] = {
            "name": full_name,
            "stars": stars,
            "forks": forks,
            "openIssues": issues,
            "watchers": watchers,
        }
    return {
        "repos": repos_out,
        "totalStars": total_stars,
        "totalForks": total_forks,
    }


def fetch_traffic(site_repo: str, traffic_token: str | None) -> tuple[dict[str, Any] | None, dict[str, Any]]:
    if not traffic_token:
        return None, {
            "ok": False,
            "note": "Set GH_TRAFFIC_TOKEN secret for 14-day GitHub views & referrers",
        }
    headers = gh_headers(traffic_token)
    base = f"https://api.github.com/repos/{site_repo}/traffic"

    st_v, views = http_json(f"{base}/views", headers=headers)
    if st_v == 403:
        return None, {
            "ok": False,
            "note": "GH_TRAFFIC_TOKEN lacks Administration: Read-only permission",
        }
    if st_v >= 400 or not isinstance(views, dict):
        return None, {"ok": False, "note": f"Traffic views API failed (HTTP {st_v})"}

    st_c, clones = http_json(f"{base}/clones", headers=headers)
    st_r, refs = http_json(f"{base}/popular/referrers", headers=headers)
    st_p, paths = http_json(f"{base}/popular/paths", headers=headers)

    daily_views = [
        {"d": str(row.get("timestamp") or "")[:10], "v": int(row.get("count") or 0), "u": int(row.get("uniques") or 0)}
        for row in (views.get("views") or [])
    ]
    top_refs = [
        {"r": str(row.get("referrer") or ""), "v": int(row.get("count") or 0), "u": int(row.get("uniques") or 0)}
        for row in (refs if st_r < 400 and isinstance(refs, list) else [])[:10]
    ]
    top_paths = [
        {
            "path": str(row.get("path") or ""),
            "title": str(row.get("title") or "")[:80],
            "v": int(row.get("count") or 0),
            "u": int(row.get("uniques") or 0),
        }
        for row in (paths if st_p < 400 and isinstance(paths, list) else [])[:10]
    ]
    data = {
        "views14d": int(views.get("count") or 0),
        "uniques14d": int(views.get("uniques") or 0),
        "clones14d": int(clones.get("count") or 0) if st_c < 400 and isinstance(clones, dict) else 0,
        "cloneUniques14d": int(clones.get("uniques") or 0) if st_c < 400 and isinstance(clones, dict) else 0,
        "dailyViews": daily_views,
        "referrers": top_refs,
        "paths": top_paths,
    }
    return data, {"ok": True, "note": f"{data['views14d']} views / 14d"}


def _gsc_query(site_url: str, token: str, body: dict[str, Any]) -> tuple[int, Any]:
    encoded = urllib.parse.quote(site_url, safe="")
    url = f"https://www.googleapis.com/webmasters/v3/sites/{encoded}/searchAnalytics/query"
    return http_json(url, method="POST", headers={"Authorization": f"Bearer {token}"}, payload=body)


def _sum_gsc_rows(rows: list[dict[str, Any]]) -> dict[str, Any]:
    clicks = sum(int(r.get("c") or 0) for r in rows)
    impr = sum(int(r.get("i") or 0) for r in rows)
    ctr = round((clicks / impr) * 100, 2) if impr > 0 else 0.0
    if impr > 0:
        pos = round(sum(float(r.get("p") or 0.0) * int(r.get("i") or 0) for r in rows) / impr, 1)
    else:
        pos = 0.0
    return {"clicks": clicks, "impressions": impr, "ctr": ctr, "position": pos}


def fetch_gsc(sa_info: dict[str, Any] | None, site_url: str, today: dt.date) -> tuple[dict[str, Any] | None, dict[str, Any]]:
    if not sa_info:
        return None, {"ok": False, "note": "No Service Account configured"}
    try:
        token = get_oauth_token(sa_info, [GSC_SCOPE])
    except Exception as e:
        return None, {"ok": False, "note": f"GSC OAuth error: {str(e)[:120]}"}

    end_date = today - dt.timedelta(days=2)  # GSC data lags ~2 days
    start90 = end_date - dt.timedelta(days=89)
    start28 = end_date - dt.timedelta(days=27)
    start7 = end_date - dt.timedelta(days=6)

    candidates = [site_url]
    alt = "sc-domain:noteelus.github.io"
    if site_url != alt:
        candidates.append(alt)

    resolved_url = ""
    daily_resp = None
    last_err = ""
    for cand in candidates:
        st, resp = _gsc_query(
            cand,
            token,
            {
                "startDate": start90.isoformat(),
                "endDate": end_date.isoformat(),
                "dimensions": ["date"],
                "rowLimit": 100,
            },
        )
        if st < 400 and isinstance(resp, dict):
            resolved_url = cand
            daily_resp = resp
            break
        if st in (403, 404):
            last_err = f"HTTP {st} for {cand}"
            continue
        return None, {"ok": False, "note": f"GSC API error ({st}): {str(resp)[:120]}"}

    if not resolved_url or daily_resp is None:
        return None, {
            "ok": False,
            "note": f"Add Service Account email to Google Search Console ({last_err})",
        }

    daily: list[dict[str, Any]] = []
    for row in daily_resp.get("rows") or []:
        keys = row.get("keys") or []
        if not keys:
            continue
        daily.append(
            {
                "d": str(keys[0]),
                "c": int(round(float(row.get("clicks") or 0))),
                "i": int(round(float(row.get("impressions") or 0))),
                "p": round(float(row.get("position") or 0.0), 1),
            }
        )
    daily.sort(key=lambda r: r["d"])

    s28 = start28.isoformat()
    s7 = start7.isoformat()
    days28 = _sum_gsc_rows([r for r in daily if r["d"] >= s28])
    days7 = _sum_gsc_rows([r for r in daily if r["d"] >= s7])

    def fetch_dim(dim: str, limit: int) -> list[dict[str, Any]]:
        st, resp = _gsc_query(
            resolved_url,
            token,
            {
                "startDate": s28,
                "endDate": end_date.isoformat(),
                "dimensions": [dim],
                "rowLimit": limit,
            },
        )
        if st >= 400 or not isinstance(resp, dict):
            return []
        return resp.get("rows") or []

    def strip_origin(u: str) -> str:
        return re.sub(r"^https?://noteelus\.github\.io", "", u) or "/"

    all_queries = [
        {
            "q": str((r.get("keys") or [""])[0])[:100],
            "c": int(round(float(r.get("clicks") or 0))),
            "i": int(round(float(r.get("impressions") or 0))),
            "ctr": round(float(r.get("ctr") or 0.0) * 100, 1),
            "p": round(float(r.get("position") or 0.0), 1),
        }
        for r in fetch_dim("query", 50)
    ]
    top_queries = all_queries[:15]
    striking = sorted(
        [q for q in all_queries if 4.0 <= q["p"] <= 20.0],
        key=lambda r: r["i"],
        reverse=True,
    )[:8]
    low_ctr = sorted(
        [q for q in all_queries if q["i"] >= 10 and q["ctr"] < 3.5],
        key=lambda r: r["i"],
        reverse=True,
    )[:8]
    opportunities = {"striking": striking, "lowCtr": low_ctr}

    # Fetch submitted sitemaps status using the same webmasters.readonly token.
    encoded_site = urllib.parse.quote(resolved_url, safe="")
    sm_status, sm_resp = http_json(
        f"https://www.googleapis.com/webmasters/v3/sites/{encoded_site}/sitemaps",
        headers={"Authorization": f"Bearer {token}"},
    )
    sitemaps: list[dict[str, Any]] = []
    if sm_status < 400 and isinstance(sm_resp, dict):
        for sm in sm_resp.get("sitemap") or []:
            submitted = 0
            indexed = 0
            for c_item in sm.get("contents") or []:
                submitted += int(c_item.get("submitted") or 0)
                indexed += int(c_item.get("indexed") or 0)
            sitemaps.append(
                {
                    "path": strip_origin(str(sm.get("path") or ""))[:80],
                    "submitted": submitted,
                    "indexed": indexed,
                    "warnings": int(sm.get("warnings") or 0),
                    "errors": int(sm.get("errors") or 0),
                    "lastDownloaded": str(sm.get("lastDownloaded") or "")[:10],
                }
            )
    top_pages = [
        {
            "url": strip_origin(str((r.get("keys") or ["/"])[0]))[:120],
            "c": int(round(float(r.get("clicks") or 0))),
            "i": int(round(float(r.get("impressions") or 0))),
            "ctr": round(float(r.get("ctr") or 0.0) * 100, 1),
            "p": round(float(r.get("position") or 0.0), 1),
        }
        for r in fetch_dim("page", 10)
    ]
    top_countries = [
        {
            "code": str((r.get("keys") or [""])[0]).upper(),
            "c": int(round(float(r.get("clicks") or 0))),
            "i": int(round(float(r.get("impressions") or 0))),
        }
        for r in fetch_dim("country", 10)
    ]
    devices = [
        {
            "dev": str((r.get("keys") or [""])[0]).lower(),
            "c": int(round(float(r.get("clicks") or 0))),
            "i": int(round(float(r.get("impressions") or 0))),
        }
        for r in fetch_dim("device", 5)
    ]

    data = {
        "siteUrl": resolved_url,
        "endDate": end_date.isoformat(),
        "days28": days28,
        "days7": days7,
        "daily": daily,
        "topQueries": top_queries,
        "topPages": top_pages,
        "topCountries": top_countries,
        "devices": devices,
        "sitemaps": sitemaps,
        "opportunities": opportunities,
    }
    return data, {"ok": True, "note": f"{days28['clicks']} clicks / {days28['impressions']} impr (28d)"}


def fetch_issues_and_prs(
    site_repo: str,
    app_repo: str,
    gh_token: str | None,
) -> tuple[dict[str, Any], dict[str, Any]]:
    headers = gh_headers(gh_token)
    open_cnt = 0
    closed_cnt = 0
    crashes = 0
    comments = 0
    prs_open = 0
    prs_closed = 0
    recent: list[dict[str, Any]] = []
    any_ok = False

    for label, full_name in (("site", site_repo), ("app", app_repo)):
        url = f"https://api.github.com/repos/{full_name}/issues?state=all&per_page=100&sort=updated&direction=desc"
        status, batch = http_json(url, headers=headers)
        if status >= 400 or not isinstance(batch, list):
            continue
        any_ok = True
        for item in batch:
            if not isinstance(item, dict):
                continue
            state = str(item.get("state") or "").lower()
            if "pull_request" in item:
                if state == "open":
                    prs_open += 1
                else:
                    prs_closed += 1
                continue
            title = str(item.get("title") or "").strip()
            is_crash = "crash" in title.lower()
            c_num = int(item.get("comments") or 0)
            if state == "open":
                open_cnt += 1
            else:
                closed_cnt += 1
            if is_crash:
                crashes += 1
            comments += c_num
            recent.append(
                {
                    "repo": label,
                    "num": int(item.get("number") or 0),
                    "state": state,
                    "title": title[:90],
                    "comments": c_num,
                    "date": str(item.get("created_at") or "")[:10],
                    "url": str(item.get("html_url") or ""),
                    "crash": is_crash,
                }
            )

    if not any_ok:
        return {
            "open": 0,
            "closed": 0,
            "total": 0,
            "crashes": 0,
            "comments": 0,
            "prsOpen": 0,
            "prsClosed": 0,
            "recent": [],
        }, {"ok": False, "note": "GitHub issues API unavailable"}

    recent.sort(key=lambda r: (r["date"], r["num"]), reverse=True)
    data = {
        "open": open_cnt,
        "closed": closed_cnt,
        "total": open_cnt + closed_cnt,
        "crashes": crashes,
        "comments": comments,
        "prsOpen": prs_open,
        "prsClosed": prs_closed,
        "recent": recent[:12],
    }
    note = f"{open_cnt} open, {closed_cnt} closed ({crashes} crashes)"
    return data, {"ok": True, "note": note}


def fetch_community(project_id: str, fs_token: str) -> tuple[dict[str, Any], dict[str, Any]]:
    base = f"{fs_base_url(project_id)}/threads"
    mask = "&".join(
        f"mask.fieldPaths={fp}" for fp in ("category", "status", "replyCount", "voteCount", "authorUid")
    )
    threads = 0
    replies = 0
    votes = 0
    authors: set[str] = set()
    by_cat = {"question": 0, "idea": 0, "bug": 0}
    by_status = {"open": 0, "answered": 0, "planned": 0, "done": 0, "closed": 0}

    page_token = ""
    for _ in range(50):
        url = f"{base}?pageSize=300&{mask}"
        if page_token:
            url += f"&pageToken={urllib.parse.quote(page_token, safe='')}"
        status, body = http_json(url, headers={"Authorization": f"Bearer {fs_token}"})
        if status == 404:
            break
        if status >= 400 or not isinstance(body, dict):
            return {
                "threads": 0,
                "replies": 0,
                "votes": 0,
                "uniqueAuthors": 0,
                "byCategory": by_cat,
                "byStatus": by_status,
            }, {"ok": False, "note": f"Community read failed (HTTP {status})"}

        for raw_doc in body.get("documents") or []:
            doc = from_fs_doc(raw_doc)
            threads += 1
            replies += int(doc.get("replyCount") or 0)
            votes += int(doc.get("voteCount") or 0)
            uid = str(doc.get("authorUid") or "")
            if uid:
                authors.add(uid)
            cat = str(doc.get("category") or "")
            if cat in by_cat:
                by_cat[cat] += 1
            st = str(doc.get("status") or "")
            if st in by_status:
                by_status[st] += 1

        page_token = str(body.get("nextPageToken") or "")
        if not page_token:
            break

    data = {
        "threads": threads,
        "replies": replies,
        "votes": votes,
        "uniqueAuthors": len(authors),
        "byCategory": by_cat,
        "byStatus": by_status,
    }
    return data, {"ok": True, "note": f"{threads} threads, {replies} replies"}


SITE_RETENTION_DAYS = 35
DAY_ID_RE = re.compile(r"^20\d{2}-\d{2}-\d{2}$")


def fetch_site_daily(
    project_id: str,
    fs_token: str,
    today_dt: dt.date,
) -> tuple[dict[str, Any] | None, dict[str, dict[str, int]], dict[str, Any]]:
    base = f"{fs_base_url(project_id)}/siteDaily"
    cutoff_prune = (today_dt - dt.timedelta(days=SITE_RETENTION_DAYS)).isoformat()
    cutoff_30 = (today_dt - dt.timedelta(days=29)).isoformat()
    cutoff_7 = (today_dt - dt.timedelta(days=6)).isoformat()
    today_str = today_dt.isoformat()

    raw_docs: list[tuple[str, dict[str, Any]]] = []
    page_token = ""
    for _ in range(10):
        url = f"{base}?pageSize=100"
        if page_token:
            url += f"&pageToken={urllib.parse.quote(page_token, safe='')}"
        status, body = http_json(url, headers={"Authorization": f"Bearer {fs_token}"})
        if status == 404:
            break
        if status >= 400 or not isinstance(body, dict):
            return None, {}, {"ok": False, "note": f"siteDaily read failed (HTTP {status})"}
        for raw_doc in body.get("documents") or []:
            name = str(raw_doc.get("name") or "")
            day_id = name.rsplit("/", 1)[-1]
            if not DAY_ID_RE.match(day_id):
                continue
            raw_docs.append((day_id, from_fs_doc(raw_doc)))
        page_token = str(body.get("nextPageToken") or "")
        if not page_token:
            break

    pruned = 0
    v30 = 0
    dl30 = 0
    v7 = 0
    dl7 = 0
    v_today = 0
    dl_today = 0
    ext_v30 = ext_dl30 = non_fr_v30 = non_fr_dl30 = eng30 = eng_ext30 = ret30 = any30 = any_ret30 = 0
    ext_v7 = ext_dl7 = non_fr_v7 = non_fr_dl7 = eng7 = eng_ext7 = ret7 = any7 = any_ret7 = 0
    ext_v_today = ext_dl_today = non_fr_v_today = non_fr_dl_today = eng_today = eng_ext_today = ret_today = any_today = any_ret_today = 0
    cc_v: dict[str, int] = {}
    cc_dl: dict[str, int] = {}
    ref_v: dict[str, int] = {}
    ref_dl: dict[str, int] = {}
    land_v: dict[str, int] = {}
    land_dl: dict[str, int] = {}
    lang_v: dict[str, int] = {}
    os_v: dict[str, int] = {}
    dl_plat = {"mac": 0, "macIntel": 0, "win": 0, "linux": 0, "android": 0}
    out30 = {"kofi": 0, "support": 0, "github": 0, "rss": 0}
    out7 = {"kofi": 0, "support": 0, "github": 0, "rss": 0}
    daily_map: dict[str, dict[str, int]] = {}

    def safe_int(val: Any, cap: int = 10_000_000) -> int:
        if isinstance(val, bool):
            return 0
        try:
            n = int(val) if isinstance(val, (int, float)) else int(str(val).strip())
        except (TypeError, ValueError):
            return 0
        return max(0, min(n, cap))

    for day_id, doc in raw_docs:
        if day_id < cutoff_prune or day_id > today_str:
            try:
                fs_delete_doc(project_id, fs_token, f"siteDaily/{day_id}")
                pruned += 1
            except Exception as e:
                print(f"WARN pruning siteDaily/{day_id}: {e}", file=sys.stderr)
            continue

        day_vis = safe_int(doc.get("visits"))
        day_dl = safe_int(doc.get("dl_total"))
        day_ext_vis = safe_int(doc.get("vis_ext")) if "vis_ext" in doc else max(0, day_vis - safe_int(doc.get("ref_direct")))
        day_ext_dl = safe_int(doc.get("dl_ext")) if "dl_ext" in doc else max(0, day_dl - safe_int(doc.get("dl_ref_direct")))
        day_non_fr_vis = max(0, day_vis - safe_int(doc.get("cc_FR")))
        day_non_fr_dl = max(0, day_dl - safe_int(doc.get("dl_cc_FR")))
        day_eng = safe_int(doc.get("engaged"))
        day_eng_ext = safe_int(doc.get("engaged_ext"))
        day_ret = safe_int(doc.get("vis_return"))
        day_any = safe_int(doc.get("anywhere_vis"))
        day_any_ret = safe_int(doc.get("anywhere_return"))
        daily_map[day_id] = {
            "vis": day_vis,
            "sDl": day_dl,
            "extV": day_ext_vis,
            "extDl": day_ext_dl,
            "eng": day_eng,
            "retV": day_ret,
            "anyV": day_any,
        }

        if day_id == today_str:
            v_today = day_vis
            dl_today = day_dl
            ext_v_today = day_ext_vis
            ext_dl_today = day_ext_dl
            non_fr_v_today = day_non_fr_vis
            non_fr_dl_today = day_non_fr_dl
            eng_today = day_eng
            eng_ext_today = day_eng_ext
            ret_today = day_ret
            any_today = day_any
            any_ret_today = day_any_ret
        if day_id >= cutoff_7:
            v7 += day_vis
            dl7 += day_dl
            ext_v7 += day_ext_vis
            ext_dl7 += day_ext_dl
            non_fr_v7 += day_non_fr_vis
            non_fr_dl7 += day_non_fr_dl
            eng7 += day_eng
            eng_ext7 += day_eng_ext
            ret7 += day_ret
            any7 += day_any
            any_ret7 += day_any_ret
            out7["kofi"] += safe_int(doc.get("out_kofi"))
            out7["support"] += safe_int(doc.get("out_support"))
            out7["github"] += safe_int(doc.get("out_github"))
            out7["rss"] += safe_int(doc.get("out_rss"))
        if day_id >= cutoff_30:
            v30 += day_vis
            dl30 += day_dl
            ext_v30 += day_ext_vis
            ext_dl30 += day_ext_dl
            non_fr_v30 += day_non_fr_vis
            non_fr_dl30 += day_non_fr_dl
            eng30 += day_eng
            eng_ext30 += day_eng_ext
            ret30 += day_ret
            any30 += day_any
            any_ret30 += day_any_ret
            dl_plat["mac"] += safe_int(doc.get("dl_mac"))
            dl_plat["macIntel"] += safe_int(doc.get("dl_mac_intel"))
            dl_plat["win"] += safe_int(doc.get("dl_win"))
            dl_plat["linux"] += safe_int(doc.get("dl_linux"))
            dl_plat["android"] += safe_int(doc.get("dl_android"))
            out30["kofi"] += safe_int(doc.get("out_kofi"))
            out30["support"] += safe_int(doc.get("out_support"))
            out30["github"] += safe_int(doc.get("out_github"))
            out30["rss"] += safe_int(doc.get("out_rss"))
            for k, val in doc.items():
                n = safe_int(val)
                if n <= 0:
                    continue
                if k.startswith("cc_"):
                    key = k[3:].upper()
                    cc_v[key] = cc_v.get(key, 0) + n
                elif k.startswith("dl_cc_"):
                    key = k[6:].upper()
                    cc_dl[key] = cc_dl.get(key, 0) + n
                elif k.startswith("ref_"):
                    key = k[4:]
                    ref_v[key] = ref_v.get(key, 0) + n
                elif k.startswith("dl_ref_"):
                    key = k[7:]
                    ref_dl[key] = ref_dl.get(key, 0) + n
                elif k.startswith("land_"):
                    key = k[5:]
                    land_v[key] = land_v.get(key, 0) + n
                elif k.startswith("dl_land_"):
                    key = k[8:]
                    land_dl[key] = land_dl.get(key, 0) + n
                elif k.startswith("lang_"):
                    key = k[5:]
                    lang_v[key] = lang_v.get(key, 0) + n
                elif k.startswith("os_"):
                    key = k[3:]
                    os_v[key] = os_v.get(key, 0) + n

    def pct(part: int, whole: int) -> float:
        return round((part / whole) * 100, 1) if whole > 0 else 0.0

    all_cc = set(cc_v) | set(cc_dl)
    by_country = sorted(
        [{"cc": c, "v": cc_v.get(c, 0), "dl": cc_dl.get(c, 0), "conv": pct(cc_dl.get(c, 0), cc_v.get(c, 0))} for c in all_cc],
        key=lambda r: (r["dl"], r["v"]),
        reverse=True,
    )[:15]

    all_ref = set(ref_v) | set(ref_dl)
    by_referrer = sorted(
        [{"ref": r, "v": ref_v.get(r, 0), "dl": ref_dl.get(r, 0), "conv": pct(ref_dl.get(r, 0), ref_v.get(r, 0))} for r in all_ref],
        key=lambda r: (r["dl"], r["v"]),
        reverse=True,
    )[:15]

    all_land = set(land_v) | set(land_dl)
    by_landing = sorted(
        [{"land": l, "v": land_v.get(l, 0), "dl": land_dl.get(l, 0), "conv": pct(land_dl.get(l, 0), land_v.get(l, 0))} for l in all_land],
        key=lambda r: (r["dl"], r["v"]),
        reverse=True,
    )[:12]

    by_lang = sorted(
        [{"lang": k, "v": v} for k, v in lang_v.items()],
        key=lambda r: r["v"],
        reverse=True,
    )[:10]

    by_os = sorted(
        [{"os": k, "v": v} for k, v in os_v.items()],
        key=lambda r: r["v"],
        reverse=True,
    )[:8]

    data = {
        "days30": {
            "visits": v30,
            "dlClicks": dl30,
            "convPct": pct(dl30, v30),
            "extVisits": ext_v30,
            "extDlClicks": ext_dl30,
            "nonFrVisits": non_fr_v30,
            "nonFrDlClicks": non_fr_dl30,
            "engaged": eng30,
            "engagedExt": eng_ext30,
            "engPct": pct(eng30, v30),
            "returning": ret30,
            "anywhereVisits": any30,
            "anywhereReturn": any_ret30,
        },
        "days7": {
            "visits": v7,
            "dlClicks": dl7,
            "convPct": pct(dl7, v7),
            "extVisits": ext_v7,
            "extDlClicks": ext_dl7,
            "nonFrVisits": non_fr_v7,
            "nonFrDlClicks": non_fr_dl7,
            "engaged": eng7,
            "engagedExt": eng_ext7,
            "engPct": pct(eng7, v7),
            "returning": ret7,
            "anywhereVisits": any7,
            "anywhereReturn": any_ret7,
        },
        "today": {
            "visits": v_today,
            "dlClicks": dl_today,
            "extVisits": ext_v_today,
            "extDlClicks": ext_dl_today,
            "nonFrVisits": non_fr_v_today,
            "nonFrDlClicks": non_fr_dl_today,
            "engaged": eng_today,
            "engagedExt": eng_ext_today,
            "engPct": pct(eng_today, v_today),
            "returning": ret_today,
            "anywhereVisits": any_today,
            "anywhereReturn": any_ret_today,
        },
        "byCountry": by_country,
        "byReferrer": by_referrer,
        "byLanding": by_landing,
        "byLang": by_lang,
        "byOs": by_os,
        "dlByPlatform30d": dl_plat,
        "outbound30d": out30,
        "outbound7d": out7,
        "prunedDocs": pruned,
    }
    note = f"{v30} visits, {dl30} site dl (30d)"
    if pruned:
        note += f", pruned {pruned}"
    return data, daily_map, {"ok": True, "note": note}


CRASH_RETENTION_DAYS = 30
CRASH_MAX_DOCS_KEEP = 500
CRASH_PLATFORMS = ("android", "macos", "windows", "linux", "ios", "web", "other")


def fetch_crash_events(
    project_id: str,
    fs_token: str,
    today_dt: dt.date,
    latest_app_version: str = "",
) -> tuple[dict[str, Any], dict[str, int], dict[str, Any]]:
    base = f"{fs_base_url(project_id)}/crashEvents"
    target_ver = latest_app_version.strip().lstrip("vV")
    cutoff_prune = (today_dt - dt.timedelta(days=CRASH_RETENTION_DAYS)).isoformat()
    cutoff_30 = (today_dt - dt.timedelta(days=29)).isoformat()
    cutoff_7 = (today_dt - dt.timedelta(days=6)).isoformat()
    today_str = today_dt.isoformat()

    raw_docs: list[tuple[str, str, dict[str, Any]]] = []
    page_token = ""
    for _ in range(10):
        url = f"{base}?pageSize=100"
        if page_token:
            url += f"&pageToken={urllib.parse.quote(page_token, safe='')}"
        status, body = http_json(url, headers={"Authorization": f"Bearer {fs_token}"})
        if status == 404:
            break
        if status >= 400 or not isinstance(body, dict):
            empty = {
                "total30d": 0,
                "total7d": 0,
                "today": 0,
                "fatal30d": 0,
                "nonFatal30d": 0,
                "fatalToday": 0,
                "nonFatalToday": 0,
                "uniqueGroups30d": 0,
                "byPlatform": {},
                "byVersion": [],
                "groups": [],
                "prunedDocs": 0,
                "targetVersion": target_ver,
            }
            return empty, {}, {"ok": False, "note": f"crashEvents read failed (HTTP {status})"}
        for raw_doc in body.get("documents") or []:
            name = str(raw_doc.get("name") or "")
            event_id = name.rsplit("/", 1)[-1]
            if not event_id:
                continue
            doc = from_fs_doc(raw_doc)
            created_at = str(doc.get("createdAt") or raw_doc.get("createTime") or "")
            raw_docs.append((created_at, event_id, doc))
        page_token = str(body.get("nextPageToken") or "")
        if not page_token:
            break

    raw_docs.sort(key=lambda item: item[0], reverse=True)

    pruned = 0
    kept_docs: list[tuple[str, str, dict[str, Any]]] = []
    for idx, (created_at, event_id, doc) in enumerate(raw_docs):
        day = created_at[:10] if len(created_at) >= 10 else ""
        doc_ver = str(doc.get("version") or "").strip().lstrip("vV")
        outdated = bool(target_ver and doc_ver != target_ver)
        too_old = bool(day and DAY_ID_RE.match(day) and day < cutoff_prune)
        over_cap = idx >= CRASH_MAX_DOCS_KEEP
        if outdated or too_old or over_cap:
            try:
                fs_delete_doc(project_id, fs_token, f"crashEvents/{event_id}")
                pruned += 1
            except Exception as e:
                print(f"WARN pruning crashEvents/{event_id}: {e}", file=sys.stderr)
            continue
        kept_docs.append((created_at, event_id, doc))

    total_30 = 0
    total_7 = 0
    total_today = 0
    fatal_30 = 0
    non_fatal_30 = 0
    fatal_today = 0
    non_fatal_today = 0
    by_platform: dict[str, int] = {}
    by_version: dict[str, int] = {}
    daily_map: dict[str, int] = {}
    groups_map: dict[str, dict[str, Any]] = {}

    for created_at, _event_id, doc in kept_docs:
        day = created_at[:10] if len(created_at) >= 10 and DAY_ID_RE.match(created_at[:10]) else today_str
        if day < cutoff_30:
            continue

        fp = str(doc.get("fingerprint") or "unknown").strip()[:16] or "unknown"
        ex = str(doc.get("exceptionClass") or "UnknownException").strip()[:180]
        is_non_fatal = ex.startswith("NonFatal.")
        kind = "nonfatal" if is_non_fatal else "fatal"

        total_30 += 1
        daily_map[day] = daily_map.get(day, 0) + 1
        if is_non_fatal:
            non_fatal_30 += 1
        else:
            fatal_30 += 1
        if day >= cutoff_7:
            total_7 += 1
        if day == today_str:
            total_today += 1
            if is_non_fatal:
                non_fatal_today += 1
            else:
                fatal_today += 1

        plat = str(doc.get("platform") or "other").lower()
        if plat not in CRASH_PLATFORMS:
            plat = "other"
        by_platform[plat] = by_platform.get(plat, 0) + 1

        ver = str(doc.get("version") or "?").strip()[:32] or "?"
        by_version[ver] = by_version.get(ver, 0) + 1

        sys_str = str(doc.get("system") or "?").strip()[:140]
        trace = str(doc.get("stackTrace") or "").strip()[:1500]
        ts = created_at or f"{day}T00:00:00Z"

        grp = groups_map.get(fp)
        if grp is None:
            groups_map[fp] = {
                "fp": fp,
                "ex": ex,
                "kind": kind,
                "count": 1,
                "firstSeen": ts,
                "lastSeen": ts,
                "versions": [ver],
                "platforms": [plat],
                "sampleSystem": sys_str,
                "sampleTrace": trace,
            }
        else:
            grp["count"] += 1
            if ts < grp["firstSeen"]:
                grp["firstSeen"] = ts
            if ts > grp["lastSeen"]:
                grp["lastSeen"] = ts
                grp["sampleSystem"] = sys_str
                if trace:
                    grp["sampleTrace"] = trace
            if ver not in grp["versions"] and len(grp["versions"]) < 6:
                grp["versions"].append(ver)
            if plat not in grp["platforms"]:
                grp["platforms"].append(plat)

    sorted_groups = sorted(
        groups_map.values(),
        key=lambda g: (g["count"], g["lastSeen"]),
        reverse=True,
    )[:40]

    version_rows = [
        {"v": v, "c": c}
        for v, c in sorted(by_version.items(), key=lambda kv: (-kv[1], kv[0]))[:10]
    ]

    data = {
        "total30d": total_30,
        "total7d": total_7,
        "today": total_today,
        "fatal30d": fatal_30,
        "nonFatal30d": non_fatal_30,
        "fatalToday": fatal_today,
        "nonFatalToday": non_fatal_today,
        "uniqueGroups30d": len(groups_map),
        "byPlatform": by_platform,
        "byVersion": version_rows,
        "groups": sorted_groups,
        "prunedDocs": pruned,
        "targetVersion": target_ver,
    }
    note = f"{total_30} events ({fatal_30} fatal, {non_fatal_30} non-fatal), {len(groups_map)} groups (30d)"
    if pruned:
        note += f", pruned {pruned}"
    return data, daily_map, {"ok": True, "note": note}


# ---------------------------------------------------------------------------
# History compaction & deltas
# ---------------------------------------------------------------------------


def merge_history(
    prior_history: list[dict[str, Any]],
    today_str: str,
    downloads: dict[str, Any],
    total_stars: int,
    threads_count: int,
    gsc: dict[str, Any] | None,
    traffic: dict[str, Any] | None,
    site_daily_map: dict[str, dict[str, int]] | None = None,
    crash_daily_map: dict[str, int] | None = None,
) -> tuple[list[dict[str, Any]], dict[str, list[dict[str, Any]]], dict[str, int], dict[str, int]]:
    by_date: dict[str, dict[str, Any]] = {}
    for item in prior_history:
        if isinstance(item, dict) and item.get("d"):
            by_date[str(item["d"])] = dict(item)

    p = downloads["platforms"]
    gsc_latest_c = 0
    gsc_latest_i = 0
    if gsc and gsc.get("daily"):
        last = gsc["daily"][-1]
        gsc_latest_c = int(last.get("c") or 0)
        gsc_latest_i = int(last.get("i") or 0)

    gh_latest_v = 0
    if traffic and traffic.get("dailyViews"):
        # Pick the most recent day with views (often yesterday UTC)
        gh_latest_v = int(traffic["dailyViews"][-1].get("v") or 0)

    site_today = (site_daily_map or {}).get(today_str, {})
    entry = {
        "d": today_str,
        "dl": int(downloads["total"]),
        "dDl": 0,
        "dlD": int(downloads.get("deltaTotal") or 0),
        "dDlD": 0,
        "eDl": int(downloads.get("estTotal") or 0),
        "dEDl": 0,
        "eDlD": int(downloads.get("estDeltaTotal") or 0),
        "dEDlD": 0,
        "p": {
            "a": int(p["android"]),
            "w": int(p["windows"]),
            "ms": int(p["macArm"]),
            "mi": int(p["macIntel"]),
            "l": int(p["linux"]),
        },
        "st": int(total_stars),
        "th": int(threads_count),
        "gscC": gsc_latest_c,
        "gscI": gsc_latest_i,
        "ghV": gh_latest_v,
        "vis": int(site_today.get("vis", 0)),
        "sDl": int(site_today.get("sDl", 0)),
        "extV": int(site_today.get("extV", 0)),
        "extDl": int(site_today.get("extDl", 0)),
        "eng": int(site_today.get("eng", 0)),
        "retV": int(site_today.get("retV", 0)),
        "anyV": int(site_today.get("anyV", 0)),
        "cr": int((crash_daily_map or {}).get(today_str, 0)),
    }
    by_date[today_str] = entry

    if site_daily_map:
        for sd, svals in site_daily_map.items():
            if sd in by_date:
                by_date[sd]["vis"] = int(svals.get("vis") or 0)
                by_date[sd]["sDl"] = int(svals.get("sDl") or 0)
                by_date[sd]["extV"] = int(svals.get("extV") or 0)
                by_date[sd]["extDl"] = int(svals.get("extDl") or 0)
                by_date[sd]["eng"] = int(svals.get("eng") or 0)
                by_date[sd]["retV"] = int(svals.get("retV") or 0)
                by_date[sd]["anyV"] = int(svals.get("anyV") or 0)

    if crash_daily_map:
        for cd, cval in crash_daily_map.items():
            if cd in by_date:
                by_date[cd]["cr"] = int(cval or 0)

    # Backfill daily GSC clicks/impressions onto matching historical dates when present.
    if gsc and gsc.get("daily"):
        for g_row in gsc["daily"]:
            gd = str(g_row.get("d") or "")
            if gd in by_date:
                by_date[gd]["gscC"] = int(g_row.get("c") or 0)
                by_date[gd]["gscI"] = int(g_row.get("i") or 0)

    if traffic and traffic.get("dailyViews"):
        for t_row in traffic["dailyViews"]:
            td = str(t_row.get("d") or "")
            if td in by_date:
                by_date[td]["ghV"] = int(t_row.get("v") or 0)

    sorted_rows = [by_date[k] for k in sorted(by_date.keys())]

    # Recompute dDl, dDlD, dEDl, and dEDlD accurately from previous entry.
    for idx, row in enumerate(sorted_rows):
        if idx == 0:
            row["dDl"] = 0
            row["dDlD"] = 0
            row["dEDl"] = 0
            row["dEDlD"] = 0
        else:
            prev_dl = int(sorted_rows[idx - 1].get("dl") or 0)
            row["dDl"] = max(0, int(row.get("dl") or 0) - prev_dl)
            if "dlD" in sorted_rows[idx - 1] and "dlD" in row:
                prev_dld = int(sorted_rows[idx - 1].get("dlD") or 0)
                row["dDlD"] = max(0, int(row.get("dlD") or 0) - prev_dld)
            else:
                row["dDlD"] = 0
            if "eDl" in sorted_rows[idx - 1] and "eDl" in row:
                prev_edl = int(sorted_rows[idx - 1].get("eDl") or 0)
                row["dEDl"] = max(0, int(row.get("eDl") or 0) - prev_edl)
            else:
                row["dEDl"] = 0
            if "eDlD" in sorted_rows[idx - 1] and "eDlD" in row:
                prev_edld = int(sorted_rows[idx - 1].get("eDlD") or 0)
                row["dEDlD"] = max(0, int(row.get("eDlD") or 0) - prev_edld)
            else:
                row["dEDlD"] = 0

    # Compute d1, d7, d30 deltas relative to today.
    cur_total = int(downloads["total"])
    cur_delta_total = int(downloads.get("deltaTotal") or 0)
    cur_est_total = int(downloads.get("estTotal") or 0)
    cur_est_delta_total = int(downloads.get("estDeltaTotal") or 0)
    today_dt = dt.date.fromisoformat(today_str)

    def delta_since(days: int, field: str, current_val: int) -> int:
        cutoff = (today_dt - dt.timedelta(days=days)).isoformat()
        ref_row = None
        for r in sorted_rows:
            if r["d"] <= cutoff:
                ref_row = r
            else:
                break
        if ref_row is None:
            # If history is shorter than window, use earliest snapshot (0 if only 1 day).
            if len(sorted_rows) >= 2 and days > 1:
                return max(0, current_val - int(sorted_rows[0].get(field) or 0))
            return 0
        return max(0, current_val - int(ref_row.get(field) or 0))

    deltas = {
        "d1": delta_since(1, "dl", cur_total),
        "d7": delta_since(7, "dl", cur_total),
        "d30": delta_since(30, "dl", cur_total),
        "deltaD1": delta_since(1, "dlD", cur_delta_total),
        "deltaD7": delta_since(7, "dlD", cur_delta_total),
        "deltaD30": delta_since(30, "dlD", cur_delta_total),
        "estD1": delta_since(1, "eDl", cur_est_total) if cur_est_total else 0,
        "estD7": delta_since(7, "eDl", cur_est_total) if cur_est_total else 0,
        "estD30": delta_since(30, "eDl", cur_est_total) if cur_est_total else 0,
        "estDeltaD1": delta_since(1, "eDlD", cur_est_delta_total) if cur_est_delta_total else 0,
        "estDeltaD7": delta_since(7, "eDlD", cur_est_delta_total) if cur_est_delta_total else 0,
        "estDeltaD30": delta_since(30, "eDlD", cur_est_delta_total) if cur_est_delta_total else 0,
    }

    def split_window(days: int) -> tuple[int, int, int, int]:
        cutoff = (today_dt - dt.timedelta(days=days - 1)).isoformat()
        new_cnt = 0
        delta_cnt = 0
        full_upd_cnt = 0
        for r in sorted_rows:
            if r["d"] < cutoff:
                continue
            s_dl = int(r.get("sDl") or 0)
            d_dl = int(r.get("dDl") or 0)
            d_delta = int(r.get("dDlD") or 0)
            new_cnt += s_dl
            delta_cnt += d_delta
            full_upd_cnt += max(0, d_dl - s_dl - d_delta)
        return new_cnt, delta_cnt + full_upd_cnt, delta_cnt, full_upd_cnt

    new7, upd7, delta7, full_upd7 = split_window(7)
    new30, upd30, delta30, full_upd30 = split_window(30)
    split = {
        "new7d": new7,
        "upd7d": upd7,
        "delta7d": delta7,
        "fullUpd7d": full_upd7,
        "new30d": new30,
        "upd30d": upd30,
        "delta30d": delta30,
        "fullUpd30d": full_upd30,
    }

    # Keep only last MAX_HISTORY_DAYS in main dashboard doc; archive older rows by year.
    archive_by_year: dict[str, list[dict[str, Any]]] = {}
    if len(sorted_rows) > MAX_HISTORY_DAYS:
        overflow = sorted_rows[:-MAX_HISTORY_DAYS]
        sorted_rows = sorted_rows[-MAX_HISTORY_DAYS:]
        for row in overflow:
            yr = str(row["d"])[:4]
            archive_by_year.setdefault(yr, []).append(row)

    return sorted_rows, archive_by_year, deltas, split


# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------


def main() -> int:
    parser = argparse.ArgumentParser(description="Sync Noteelus stats to Firestore.")
    parser.add_argument("--dry-run", action="store_true", help="Fetch GitHub stats and print JSON without writing to Firestore.")
    args = parser.parse_args()

    project_id = os.environ.get("FIREBASE_PROJECT_ID", "noteelus-community").strip() or "noteelus-community"
    site_repo = os.environ.get("SITE_REPO", "Noteelus/noteelus.github.io").strip() or "Noteelus/noteelus.github.io"
    app_repo = os.environ.get("APP_REPO", "Noteelus/Noteelus").strip() or "Noteelus/Noteelus"
    gh_token = os.environ.get("GITHUB_TOKEN", "").strip() or None
    traffic_token = os.environ.get("GH_TRAFFIC_TOKEN", "").strip() or None
    gsc_site_url = os.environ.get("GSC_SITE_URL", "https://noteelus.github.io/").strip() or "https://noteelus.github.io/"

    now_utc = dt.datetime.now(dt.timezone.utc).replace(microsecond=0)
    today_dt = now_utc.date()
    today_str = today_dt.isoformat()
    updated_at = now_utc.isoformat().replace("+00:00", "Z")

    sa_info = None if args.dry_run else load_service_account_info()
    if not args.dry_run and sa_info is None:
        print("FIREBASE_SERVICE_ACCOUNT is not configured yet; skipping Firestore sync.")
        print("See docs/STATS_FIREBASE_SETUP.md to enable daily sync.")
        return 0

    sources: dict[str, dict[str, Any]] = {}

    # 1. GitHub Releases
    try:
        downloads = fetch_releases(site_repo, gh_token, today_dt=today_dt)
        sources["releases"] = {
            "ok": True,
            "note": f"{downloads['estTotal']} est. real / {downloads['total']} raw across {downloads['releasesCount']} releases",
        }
    except Exception as e:
        print(f"ERROR fetching releases: {e}", file=sys.stderr)
        return 1

    # 2. GitHub Repos
    repos_data = fetch_repos(site_repo, app_repo, gh_token)
    sources["repos"] = {
        "ok": True,
        "note": f"{repos_data['totalStars']} stars, {repos_data['totalForks']} forks",
    }

    # 3. GitHub Traffic (optional) & Issues/PRs
    traffic_data, sources["traffic"] = fetch_traffic(site_repo, traffic_token)
    issues_data, sources["issues"] = fetch_issues_and_prs(site_repo, app_repo, gh_token)

    # 4. Firestore token + prior dashboard + Community stats
    fs_token: str | None = None
    prior_history: list[dict[str, Any]] = []
    community_data: dict[str, Any] = {
        "threads": 0,
        "replies": 0,
        "votes": 0,
        "uniqueAuthors": 0,
        "byCategory": {"question": 0, "idea": 0, "bug": 0},
        "byStatus": {"open": 0, "answered": 0, "planned": 0, "done": 0, "closed": 0},
    }

    site_data: dict[str, Any] | None = None
    site_daily_map: dict[str, dict[str, int]] = {}
    latest_app_version = str(downloads.get("latestVersion") or "").strip().lstrip("vV")
    crashes_data: dict[str, Any] = {
        "total30d": 0,
        "total7d": 0,
        "today": 0,
        "uniqueGroups30d": 0,
        "byPlatform": {},
        "byVersion": [],
        "groups": [],
        "prunedDocs": 0,
        "targetVersion": latest_app_version,
    }
    crash_daily_map: dict[str, int] = {}
    if sa_info is not None:
        fs_token = get_oauth_token(sa_info, [FIRESTORE_SCOPE])
        try:
            existing = fs_get_doc(project_id, fs_token, "adminStats/dashboard")
            if existing and isinstance(existing.get("history"), list):
                prior_history = existing["history"]
        except Exception as e:
            print(f"WARN reading existing adminStats/dashboard: {e}", file=sys.stderr)

        community_data, sources["community"] = fetch_community(project_id, fs_token)
        site_data, site_daily_map, sources["site"] = fetch_site_daily(project_id, fs_token, today_dt)
        crashes_data, crash_daily_map, sources["crashes"] = fetch_crash_events(
            project_id, fs_token, today_dt, latest_app_version=latest_app_version
        )
    else:
        sources["community"] = {"ok": False, "note": "Skipped in --dry-run (no Firestore credentials)"}
        sources["site"] = {"ok": False, "note": "Skipped in --dry-run (no Firestore credentials)"}
        sources["crashes"] = {"ok": False, "note": "Skipped in --dry-run (no Firestore credentials)"}

    # 5. Google Search Console (optional)
    if args.dry_run:
        gsc_data = None
        sources["gsc"] = {"ok": False, "note": "Skipped in --dry-run (no Service Account)"}
    else:
        gsc_data, sources["gsc"] = fetch_gsc(sa_info, gsc_site_url, today_dt)

    # 6. Merge history & compute deltas
    history, archive_by_year, deltas, split = merge_history(
        prior_history=prior_history,
        today_str=today_str,
        downloads=downloads,
        total_stars=repos_data["totalStars"],
        threads_count=community_data["threads"],
        gsc=gsc_data,
        traffic=traffic_data,
        site_daily_map=site_daily_map,
        crash_daily_map=crash_daily_map,
    )
    downloads["deltas"] = deltas
    downloads["split"] = split

    github_payload: dict[str, Any] = {
        "repos": repos_data["repos"],
        "totalStars": repos_data["totalStars"],
        "totalForks": repos_data["totalForks"],
        "traffic14d": traffic_data,
    }

    public_doc = {
        "updatedAt": updated_at,
        "downloadsTotal": downloads["total"],
        "latestVersion": downloads["latestVersion"],
        "latestAppVersion": latest_app_version,
        "releasesCount": downloads["releasesCount"],
        "platforms": {
            "android": downloads["platforms"]["android"],
            "windows": downloads["platforms"]["windows"],
            "macArm": downloads["platforms"]["macArm"],
            "macIntel": downloads["platforms"]["macIntel"],
            "linux": downloads["platforms"]["linux"],
        },
        "githubStars": repos_data["totalStars"],
        "threadsTotal": community_data["threads"],
        "repliesTotal": community_data["replies"],
        "ideasShipped": community_data["byStatus"]["done"],
        "questionsAnswered": community_data["byStatus"]["answered"],
    }

    # 6b. On-site SEO health audit + GSC sitemaps/opportunities
    seo_health: dict[str, Any] | None = None
    try:
        scripts_dir = str(pathlib.Path(__file__).resolve().parent)
        if scripts_dir not in sys.path:
            sys.path.insert(0, scripts_dir)
        import audit_seo  # type: ignore[import-not-found]
        seo_health = audit_seo.run_audit(pathlib.Path(__file__).resolve().parent.parent)
    except Exception as e:
        print(f"WARN running SEO audit: {e}", file=sys.stderr)

    seo_payload: dict[str, Any] = {
        "health": seo_health,
        "sitemaps": (gsc_data or {}).get("sitemaps") or [],
        "opportunities": (gsc_data or {}).get("opportunities") or {"striking": [], "lowCtr": []},
    }

    admin_doc: dict[str, Any] = {
        "updatedAt": updated_at,
        "sources": sources,
        "downloads": downloads,
        "history": history,
        "site": site_data,
        "gsc": gsc_data,
        "seo": seo_payload,
        "issues": issues_data,
        "github": github_payload,
        "community": community_data,
        "crashes": crashes_data,
        "meta": {"docBytes": 0, "historyDays": len(history)},
    }
    raw_size = len(json.dumps(admin_doc, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))
    admin_doc["meta"]["docBytes"] = raw_size

    pub_size = len(json.dumps(public_doc, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))

    if args.dry_run:
        print(
            json.dumps(
                {
                    "publicStats_summary": public_doc,
                    "publicStats_bytes": pub_size,
                    "adminStats_bytes": raw_size,
                    "adminStats_sources": sources,
                    "adminStats_downloads_platforms": downloads["platforms"],
                    "adminStats_recentReleases_sample": downloads["recentReleases"][:5],
                    "adminStats_history_today": history[-1] if history else None,
                    "adminStats_github": github_payload,
                    "adminStats_issues": issues_data,
                    "adminStats_crashes": crashes_data,
                    "adminStats_seo_health": seo_health,
                },
                indent=2,
                ensure_ascii=False,
            )
        )
        return 0

    assert fs_token is not None
    # Archive overflow rows (>400 days) into annual docs before writing compact dashboard doc.
    for yr, rows in archive_by_year.items():
        arch_path = f"adminStats/archive_{yr}"
        existing_arch = fs_get_doc(project_id, fs_token, arch_path) or {}
        merged: dict[str, dict[str, Any]] = {}
        for item in existing_arch.get("rows") or []:
            if isinstance(item, dict) and item.get("d"):
                merged[str(item["d"])] = item
        for item in rows:
            merged[str(item["d"])] = item
        arch_rows = [merged[k] for k in sorted(merged.keys())]
        fs_set_doc(project_id, fs_token, arch_path, {"year": yr, "updatedAt": updated_at, "rows": arch_rows})

    fs_set_doc(project_id, fs_token, "publicStats/summary", public_doc)
    fs_set_doc(project_id, fs_token, "adminStats/dashboard", admin_doc)

    print(
        f"Synced stats to Firestore ({project_id}): "
        f"downloads={downloads['total']}, releases={downloads['releasesCount']}, "
        f"crashes30d={crashes_data['total30d']}, "
        f"publicStats={pub_size}B, adminStats={raw_size}B, historyDays={len(history)}"
    )
    for k, v in sources.items():
        status_label = "OK" if v.get("ok") else "SKIP"
        print(f"  [{status_label}] {k}: {v.get('note')}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
