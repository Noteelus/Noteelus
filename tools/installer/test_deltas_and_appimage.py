#!/usr/bin/env python3
"""Unit and real-artifact tests for deterministic JARs, AppImage metadata/.zsync, deltas, and manifest."""
from __future__ import annotations

import hashlib
import importlib.util
import json
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile
import unittest
import zipfile

REPO_ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
INSTALLER_DIR = REPO_ROOT / "tools" / "installer"
MANIFEST_SCRIPT = REPO_ROOT / "site" / "scripts" / "build_update_manifest.py"
SYNC_STATS_SCRIPT = REPO_ROOT / "site" / "scripts" / "sync_stats.py"
DIST_DIR = REPO_ROOT / "dist"


def _load_module(name: str, path: pathlib.Path):
    spec = importlib.util.spec_from_file_location(name, path)
    assert spec is not None and spec.loader is not None
    mod = importlib.util.module_from_spec(spec)
    sys.modules[name] = mod
    spec.loader.exec_module(mod)
    return mod


normalize_jars = _load_module("normalize_jars", INSTALLER_DIR / "normalize_jars.py")
embed_appimage = _load_module("embed_appimage_update", INSTALLER_DIR / "embed_appimage_update.py")
build_deltas = _load_module("build_deltas", INSTALLER_DIR / "build_deltas.py")
prune_dist_mod = _load_module("prune_dist", INSTALLER_DIR / "prune_dist.py")
build_manifest_mod = _load_module("build_update_manifest", MANIFEST_SCRIPT)
sync_stats_mod = _load_module("sync_stats", SYNC_STATS_SCRIPT)


def sha256_hex(path: pathlib.Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest().lower()


class InstallerDeltaAndAppImageTest(unittest.TestCase):
    def test_normalize_jars_is_deterministic_and_skips_signed(self) -> None:
        with tempfile.TemporaryDirectory() as tmp_str:
            tmp = pathlib.Path(tmp_str)
            j1 = tmp / "a.jar"
            j2 = tmp / "b.jar"
            signed = tmp / "signed.jar"

            with zipfile.ZipFile(j1, "w") as z:
                zi = zipfile.ZipInfo("b.class", date_time=(2024, 5, 1, 10, 20, 30))
                z.writestr(zi, b"class-b", compress_type=zipfile.ZIP_DEFLATED)
                zi = zipfile.ZipInfo("install/Noteelus.apk.bin", date_time=(2024, 5, 1, 10, 20, 31))
                z.writestr(zi, b"fake-apk-bytes", compress_type=zipfile.ZIP_DEFLATED)
                zi = zipfile.ZipInfo("a.class", date_time=(2024, 5, 1, 10, 20, 32))
                z.writestr(zi, b"class-a", compress_type=zipfile.ZIP_DEFLATED)

            with zipfile.ZipFile(j2, "w") as z:
                zi = zipfile.ZipInfo("a.class", date_time=(2026, 12, 22, 1, 2, 4))
                z.writestr(zi, b"class-a", compress_type=zipfile.ZIP_DEFLATED)
                zi = zipfile.ZipInfo("install/Noteelus.apk.bin", date_time=(2026, 12, 22, 1, 2, 5))
                z.writestr(zi, b"fake-apk-bytes", compress_type=zipfile.ZIP_DEFLATED)
                zi = zipfile.ZipInfo("b.class", date_time=(2026, 12, 22, 2, 3, 4))
                z.writestr(zi, b"class-b", compress_type=zipfile.ZIP_DEFLATED)

            with zipfile.ZipFile(signed, "w") as z:
                z.writestr("META-INF/TEST.SF", b"sig")
                z.writestr("a.class", b"signed-class")
            signed_before = signed.read_bytes()

            self.assertNotEqual(sha256_hex(j1), sha256_hex(j2))
            self.assertTrue(normalize_jars.normalize_jar(j1))
            self.assertTrue(normalize_jars.normalize_jar(j2))
            self.assertFalse(normalize_jars.normalize_jar(signed))
            self.assertEqual(sha256_hex(j1), sha256_hex(j2))
            self.assertEqual(signed_before, signed.read_bytes())

            with zipfile.ZipFile(j1, "r") as z:
                self.assertEqual(zipfile.ZIP_STORED, z.getinfo("install/Noteelus.apk.bin").compress_type)
                self.assertEqual(zipfile.ZIP_DEFLATED, z.getinfo("a.class").compress_type)

    def test_embed_appimage_update_info_and_preserve_magic(self) -> None:
        runtime_bin = INSTALLER_DIR / "cache" / "type2-runtime-20251108-x86_64"
        if not runtime_bin.is_file():
            self.skipTest("Cached type2-runtime not present")
        with tempfile.TemporaryDirectory() as tmp_str:
            copy_bin = pathlib.Path(tmp_str) / "test.AppImage"
            shutil.copyfile(runtime_bin, copy_bin)
            magic_before = copy_bin.read_bytes()[:16]
            upd = "gh-releases-zsync|Noteelus|noteelus.github.io|latest|Noteelus-*-linux-x86_64.AppImage.zsync"
            embed_appimage.embed_upd_info(copy_bin, upd)
            self.assertEqual(upd, embed_appimage.read_upd_info(copy_bin))
            self.assertEqual(magic_before, copy_bin.read_bytes()[:16])

            # Over-length update info must fail
            with self.assertRaises(ValueError):
                embed_appimage.embed_upd_info(copy_bin, "x" * 2048)

    def test_zsyncmake_generates_valid_control_file(self) -> None:
        zsyncmake = shutil.which("zsyncmake") or (
            "/opt/homebrew/bin/zsyncmake" if pathlib.Path("/opt/homebrew/bin/zsyncmake").is_file() else None
        )
        self.assertIsNotNone(zsyncmake, "zsyncmake must be installed")
        with tempfile.TemporaryDirectory() as tmp_str:
            tmp = pathlib.Path(tmp_str)
            bin_file = tmp / "Noteelus-1.0.266-linux-x86_64.AppImage"
            bin_file.write_bytes(os.urandom(128 * 1024))
            zsync_file = tmp / "Noteelus-1.0.266-linux-x86_64.AppImage.zsync"
            subprocess.run([zsyncmake, "-u", bin_file.name, "-o", str(zsync_file), str(bin_file)], check=True)
            raw_before = zsync_file.read_bytes()
            body_before = raw_before.split(b"\n\n", 1)[1]
            self.assertTrue(embed_appimage.ensure_zsync_sha1(bin_file, zsync_file))
            # Running a second time is a no-op
            self.assertFalse(embed_appimage.ensure_zsync_sha1(bin_file, zsync_file))

            raw = zsync_file.read_bytes()
            header_bytes, body_after = raw.split(b"\n\n", 1)
            header = header_bytes.decode("ascii", errors="replace")
            header_lower = header.lower()
            expected_sha1 = hashlib.sha1(bin_file.read_bytes()).hexdigest().lower()
            self.assertEqual(body_before, body_after)
            self.assertTrue(header.startswith("zsync:"))
            self.assertIn(f"URL: {bin_file.name}", header)
            self.assertIn(f"sha-1: {expected_sha1}", header_lower)

    def test_apply_ntd1_rejects_escaping_symlink(self) -> None:
        with tempfile.TemporaryDirectory() as tmp_str:
            tmp = pathlib.Path(tmp_str)
            old_dir = tmp / "old"
            old_dir.mkdir()
            out_dir = tmp / "out"
            evil_zip = tmp / "evil.ndelta"
            manifest = {
                "format": "NTD1",
                "entries": [
                    {"path": "sub/escape", "op": "symlink", "target": "../../etc/passwd"},
                ],
            }
            with zipfile.ZipFile(evil_zip, "w") as zf:
                zf.writestr("manifest.json", json.dumps(manifest))
            with self.assertRaises(ValueError):
                build_deltas.apply_ntd1(old_dir, evil_zip, out_dir)

    def test_nbdz_roundtrip_and_rejects_bad_hash(self) -> None:
        if build_deltas.find_zstd_bin() is None:
            self.skipTest("zstd CLI not installed")
        with tempfile.TemporaryDirectory() as tmp_str:
            tmp = pathlib.Path(tmp_str)
            shared = os.urandom(120_000)
            old_b = shared + b"OLD" * 2000
            new_b = shared[:40_000] + b"MID" * 300 + shared[40_000:] + b"NEW" * 2000
            old_p = tmp / "old.bin"
            patch_p = tmp / "patch.ndelta"
            out_p = tmp / "out.bin"
            old_p.write_bytes(old_b)

            sz = build_deltas.create_nbdz(old_b, new_b, patch_p)
            self.assertLess(sz, len(new_b) // 4)
            _o_sz, o_sha, n_sz, n_sha = build_deltas.read_nbd1_header(patch_p)
            self.assertEqual(hashlib.sha256(old_b).hexdigest(), o_sha)
            self.assertEqual(len(new_b), n_sz)
            self.assertEqual(hashlib.sha256(new_b).hexdigest(), n_sha)

            build_deltas.apply_patch(old_p, patch_p, out_p, expected_new_sha256=n_sha)
            self.assertEqual(new_b, out_p.read_bytes())

            # Reject bad expected hash and delete output
            out_p.unlink()
            with self.assertRaises(ValueError):
                build_deltas.apply_patch(old_p, patch_p, out_p, expected_new_sha256="f" * 64)
            self.assertFalse(out_p.exists())

            # Reject bad baseline SHA-256
            bad_old = tmp / "bad-old.bin"
            bad_old.write_bytes(b"X" * len(old_b))
            with self.assertRaises(ValueError):
                build_deltas.apply_patch(bad_old, patch_p, out_p)
            self.assertFalse(out_p.exists())

    def test_depth_3_discovery_and_ratio_guard(self) -> None:
        with tempfile.TemporaryDirectory() as tmp_str:
            tmp = pathlib.Path(tmp_str)
            dist = tmp / "dist"
            dist.mkdir()
            # Create 4 identical-size random old APKs and 1 random new APK (delta > 85% -> discarded)
            for ver in ("1.0.10", "1.0.11", "1.0.12", "1.0.13", "1.0.14"):
                (dist / f"Noteelus-{ver}-android.apk").write_bytes(os.urandom(100_000))
            created = build_deltas.generate_deltas(
                target_version="1.0.14",
                depth=3,
                dist_dir=dist,
                platforms=["android"],
                from_versions=["1.0.13", "1.0.12", "1.0.11", "1.0.10"],
                offline=True,
                max_ratio=0.85,
            )
            self.assertEqual([], created)

            # Now make v1.0.11..v1.0.13 share 95% of bytes with v1.0.14 -> only top 3 kept
            shared = os.urandom(200_000)
            for ver, suffix in (("1.0.10", b"0"), ("1.0.11", b"1"), ("1.0.12", b"2"), ("1.0.13", b"3"), ("1.0.14", b"4")):
                (dist / f"Noteelus-{ver}-android.apk").write_bytes(shared + suffix * 5000)
            created = build_deltas.generate_deltas(
                target_version="1.0.14",
                depth=3,
                dist_dir=dist,
                platforms=["android"],
                from_versions=["1.0.13", "1.0.12", "1.0.11", "1.0.10"],
                offline=True,
                verify=True,
                max_ratio=0.85,
            )
            names = sorted(p.name for p in created)
            self.assertEqual(
                [
                    "Noteelus-delta-1.0.11-to-1.0.14-android.ndelta",
                    "Noteelus-delta-1.0.12-to-1.0.14-android.ndelta",
                    "Noteelus-delta-1.0.13-to-1.0.14-android.ndelta",
                ],
                names,
            )

    def test_real_artifact_roundtrips_1_0_262_to_1_0_266(self) -> None:
        v_old, v_new = "1.0.262", "1.0.266"
        required = [
            DIST_DIR / f"Noteelus-{v_old}-android.apk",
            DIST_DIR / f"Noteelus-{v_new}-android.apk",
            DIST_DIR / f"Noteelus-{v_old}-linux-x86_64.AppImage",
            DIST_DIR / f"Noteelus-{v_new}-linux-x86_64.AppImage",
            DIST_DIR / f"Noteelus-{v_old}-mac-apple-silicon.pkg",
            DIST_DIR / f"Noteelus-{v_new}-mac-apple-silicon.pkg",
            DIST_DIR / f"Noteelus-{v_old}-windows.exe",
            DIST_DIR / f"Noteelus-{v_new}-windows.exe",
        ]
        if not all(p.is_file() for p in required):
            self.skipTest("Historical v1.0.262 / v1.0.266 artifacts not all present in dist/")

        with tempfile.TemporaryDirectory() as tmp_str:
            tmp = pathlib.Path(tmp_str)
            # Symlink just the needed files into a scratch dist directory so real dist/ stays clean.
            scratch_dist = tmp / "dist"
            scratch_dist.mkdir()
            for p in required:
                os.symlink(p, scratch_dist / p.name)

            created = build_deltas.generate_deltas(
                target_version=v_new,
                depth=1,
                dist_dir=scratch_dist,
                platforms=["android", "linux-x64", "mac-apple-silicon", "windows"],
                from_versions=[v_old],
                offline=True,
                verify=True,
                max_ratio=0.85,
            )
            created_by_name = {p.name: p for p in created}
            self.assertIn(f"Noteelus-delta-{v_old}-to-{v_new}-android.ndelta", created_by_name)
            self.assertIn(f"Noteelus-delta-{v_old}-to-{v_new}-linux-x64.ndelta", created_by_name)
            self.assertIn(f"Noteelus-delta-{v_old}-to-{v_new}-mac-apple-silicon.ndelta", created_by_name)
            self.assertIn(f"Noteelus-delta-{v_old}-to-{v_new}-windows.ndelta", created_by_name)

            apk_delta = created_by_name[f"Noteelus-delta-{v_old}-to-{v_new}-android.ndelta"]
            apk_full = DIST_DIR / f"Noteelus-{v_new}-android.apk"
            self.assertLess(apk_delta.stat().st_size, apk_full.stat().st_size * 0.55)

            # Verify NBD1 header reports expected baseline SHA-256
            _old_sz, old_sha, _new_sz, new_sha = build_deltas.read_nbd1_header(apk_delta)
            self.assertEqual(sha256_hex(DIST_DIR / f"Noteelus-{v_old}-android.apk"), old_sha)
            self.assertEqual(sha256_hex(apk_full), new_sha)

    def test_build_update_manifest_includes_max_3_deltas_and_omits_when_empty(self) -> None:
        with tempfile.TemporaryDirectory() as tmp_str:
            tmp = pathlib.Path(tmp_str)
            changelog = tmp / "CHANGELOG.md"
            changelog.write_text("## [1.0.20] - 2026-12-22\n\nSummary line.\n", encoding="utf-8")
            dist = tmp / "dist"
            dist.mkdir()
            out = tmp / "update.json"

            old_b = b"BASE-" * 10_000
            new_b = b"BASE-" * 9_500 + b"NEW!!" * 500
            old_file = dist / "Noteelus-1.0.19-android.apk"
            new_file = dist / "Noteelus-1.0.20-android.apk"
            old_file.write_bytes(old_b)
            new_file.write_bytes(new_b)

            # No deltas -> "deltas" key omitted
            manifest_empty = build_manifest_mod.build_manifest(changelog, dist, out, skip_github_check=True)
            self.assertNotIn("deltas", manifest_empty["assets"]["android"])

            # Create 4 deltas -> only 3 newest retained, with fromSha256 on file deltas
            for fv in ("1.0.16", "1.0.17", "1.0.18", "1.0.19"):
                d_path = dist / f"Noteelus-delta-{fv}-to-1.0.20-android.ndelta"
                build_deltas.create_nbd1(old_b, new_b, d_path)
            manifest = build_manifest_mod.build_manifest(changelog, dist, out, skip_github_check=True)
            deltas = manifest["assets"]["android"]["deltas"]
            self.assertEqual(["1.0.19", "1.0.18", "1.0.17"], [d["fromVersion"] for d in deltas])
            self.assertEqual("file", deltas[0]["kind"])
            self.assertEqual(hashlib.sha256(old_b).hexdigest(), deltas[0]["fromSha256"])

    def test_sync_stats_classifies_deltas_and_excludes_zsync(self) -> None:
        self.assertEqual(("android", "full"), sync_stats_mod.classify_asset_detail("Noteelus-1.0.266-android.apk"))
        self.assertEqual(("macArm", "delta"), sync_stats_mod.classify_asset_detail("Noteelus-delta-1.0.265-to-1.0.266-mac-apple-silicon.ndelta"))
        self.assertEqual(("macIntel", "delta"), sync_stats_mod.classify_asset_detail("Noteelus-delta-1.0.265-to-1.0.266-mac-intel.ndelta"))
        self.assertEqual(("windows", "delta"), sync_stats_mod.classify_asset_detail("Noteelus-delta-1.0.265-to-1.0.266-windows.ndelta"))
        self.assertEqual(("linux", "delta"), sync_stats_mod.classify_asset_detail("Noteelus-delta-1.0.265-to-1.0.266-linux-x64.ndelta"))
        self.assertEqual(("android", "delta"), sync_stats_mod.classify_asset_detail("Noteelus-delta-1.0.265-to-1.0.266-android.ndelta"))
        self.assertEqual(("other", "meta"), sync_stats_mod.classify_asset_detail("Noteelus-1.0.266-linux-x86_64.AppImage.zsync"))

        # Test fetch_releases aggregation via stubbed http_json
        orig_http = sync_stats_mod.http_json
        try:
            sync_stats_mod.http_json = lambda *args, **kwargs: (
                200,
                [
                    {
                        "tag_name": "v1.0.267",
                        "published_at": "2026-12-22T00:00:00Z",
                        "draft": False,
                        "prerelease": False,
                        "assets": [
                            {"name": "Noteelus-1.0.267-android.apk", "download_count": 4},
                            {"name": "Noteelus-delta-1.0.266-to-1.0.267-android.ndelta", "download_count": 6},
                            {"name": "Noteelus-1.0.267-linux-x86_64.AppImage", "download_count": 2},
                            {"name": "Noteelus-1.0.267-linux-x86_64.AppImage.zsync", "download_count": 15},
                            {"name": "Noteelus-delta-1.0.266-to-1.0.267-windows.ndelta", "download_count": 5},
                        ],
                    }
                ],
            )
            dl = sync_stats_mod.fetch_releases("Noteelus/noteelus.github.io", None)
        finally:
            sync_stats_mod.http_json = orig_http

        self.assertEqual(17, dl["total"])
        self.assertEqual(11, dl["deltaTotal"])
        self.assertEqual(6, dl["fullTotal"])
        self.assertEqual(15, dl["zsyncChecks"])
        self.assertEqual(10, dl["platforms"]["android"])
        self.assertEqual(6, dl["deltaPlatforms"]["android"])
        self.assertEqual(5, dl["deltaPlatforms"]["windows"])
        self.assertEqual(11, dl["recentReleases"][0]["d"])
        self.assertEqual(6, dl["recentReleases"][0]["dp"]["a"])
        self.assertEqual(5, dl["recentReleases"][0]["dp"]["w"])

        # Test merge_history 3-way split (new vs delta vs full upd/GH)
        prior = [
            {"d": "2026-12-21", "dl": 100, "dDl": 0, "dlD": 10, "dDlD": 0, "sDl": 0},
        ]
        dl_today = {
            "total": 130,
            "deltaTotal": 22,
            "platforms": {"android": 50, "windows": 40, "macArm": 20, "macIntel": 15, "linux": 5},
        }
        hist, _arch, deltas, split = sync_stats_mod.merge_history(
            prior_history=prior,
            today_str="2026-12-22",
            downloads=dl_today,
            total_stars=3,
            threads_count=2,
            gsc=None,
            traffic=None,
            site_daily_map={"2026-12-22": {"vis": 40, "sDl": 8}},
        )
        self.assertEqual(30, hist[-1]["dDl"])
        self.assertEqual(12, hist[-1]["dDlD"])
        self.assertEqual(12, deltas["deltaD1"])
        self.assertEqual(8, split["new7d"])
        self.assertEqual(12, split["delta7d"])
        self.assertEqual(10, split["fullUpd7d"])
        self.assertEqual(22, split["upd7d"])

    def test_prune_dist_keeps_recent_releases_and_cleans_cache(self) -> None:
        with tempfile.TemporaryDirectory() as tmp_str:
            tmp = pathlib.Path(tmp_str)
            dist = tmp / "dist"
            cache = tmp / "prev-releases"
            social = dist / "social"
            social.mkdir(parents=True)
            cache.mkdir(parents=True)
            (social / "keep.png").write_bytes(b"img")

            for ver in ("1.0.10", "1.0.11", "1.0.12", "1.0.13", "1.0.14", "1.0.15"):
                (dist / f"Noteelus-{ver}-android.apk").write_bytes(b"a" * 100)
                (dist / f"Noteelus-{ver}-linux-x86_64.AppImage.zsync").write_bytes(b"z" * 10)
            # Deltas: 1.0.15 references baselines 1.0.14, 1.0.12, and 1.0.11 -> keep those 3 + 1.0.15 (prune orphan 1.0.13 & older 1.0.10)
            (dist / "Noteelus-delta-1.0.11-to-1.0.15-android.ndelta").write_bytes(b"d")
            (dist / "Noteelus-delta-1.0.12-to-1.0.15-android.ndelta").write_bytes(b"d")
            (dist / "Noteelus-delta-1.0.14-to-1.0.15-android.ndelta").write_bytes(b"d")
            (dist / "Noteelus-delta-1.0.13-to-1.0.14-android.ndelta").write_bytes(b"d")

            # Cache: old version and duplicate of kept dist file should be removed; unique kept baseline stays
            (cache / "Noteelus-1.0.10-android.apk").write_bytes(b"c")
            (cache / "Noteelus-1.0.14-android.apk").write_bytes(b"c")
            (cache / "Noteelus-1.0.14-windows.exe").write_bytes(b"c")

            prune_dist_mod.prune_dist(dist_dir=dist, cache_dir=cache, keep_releases=4)

            remaining_dist = sorted(p.name for p in dist.iterdir() if p.is_file())
            self.assertEqual(
                [
                    "Noteelus-1.0.11-android.apk",
                    "Noteelus-1.0.12-android.apk",
                    "Noteelus-1.0.14-android.apk",
                    "Noteelus-1.0.15-android.apk",
                    "Noteelus-1.0.15-linux-x86_64.AppImage.zsync",
                    "Noteelus-delta-1.0.11-to-1.0.15-android.ndelta",
                    "Noteelus-delta-1.0.12-to-1.0.15-android.ndelta",
                    "Noteelus-delta-1.0.14-to-1.0.15-android.ndelta",
                ],
                remaining_dist,
            )
            self.assertTrue((social / "keep.png").is_file())
            self.assertEqual(["Noteelus-1.0.14-windows.exe"], sorted(p.name for p in cache.iterdir()))

    def test_fetch_crash_events_groups_counts_and_prunes(self) -> None:
        import datetime as dt

        def make_doc(event_id: str, created_at: str, fp: str, ex: str, plat: str, ver: str) -> dict:
            return {
                "name": f"projects/noteelus-community/databases/(default)/documents/crashEvents/{event_id}",
                "fields": {
                    "fingerprint": {"stringValue": fp},
                    "version": {"stringValue": ver},
                    "platform": {"stringValue": plat},
                    "system": {"stringValue": f"{plat} test"},
                    "exceptionClass": {"stringValue": ex},
                    "stackTrace": {"stringValue": f"{ex}\n\tat Foo.bar(Foo.kt:1)"},
                    "createdAt": {"timestampValue": created_at},
                },
            }

        docs = [
            make_doc("evt_today_1_000001", "2026-12-22T05:00:00Z", "0123456789abcdef", "java.lang.IllegalStateException", "macos", "1.0.266"),
            make_doc("evt_today_2_000002", "2026-12-22T04:00:00Z", "0123456789abcdef", "java.lang.IllegalStateException", "windows", "1.0.266"),
            make_doc("evt_week_1_0000003", "2026-12-18T10:00:00Z", "fedcba9876543210", "java.io.IOException", "android", "1.0.265"),
            make_doc("evt_old_1_00000004", "2026-11-10T10:00:00Z", "1111222233334444", "java.lang.RuntimeException", "linux", "1.0.200"),
        ]
        # Add 500 more recent docs to verify >500 cap pruning as well
        for i in range(499):
            docs.append(
                make_doc(
                    f"evt_cap_{i:04d}_000000",
                    f"2026-12-10T12:{i % 60:02d}:{i % 60:02d}Z",
                    f"{i:016x}",
                    "java.lang.NullPointerException",
                    "android",
                    "1.0.260",
                )
            )

        deleted: list[str] = []
        orig_http = sync_stats_mod.http_json
        orig_del = sync_stats_mod.fs_delete_doc
        try:
            sync_stats_mod.http_json = lambda *args, **kwargs: (200, {"documents": docs})
            sync_stats_mod.fs_delete_doc = lambda _proj, _tok, path: deleted.append(path)
            data, daily, status = sync_stats_mod.fetch_crash_events("noteelus-community", "tok", dt.date(2026, 12, 22))
        finally:
            sync_stats_mod.http_json = orig_http
            sync_stats_mod.fs_delete_doc = orig_del

        self.assertTrue(status["ok"])
        self.assertEqual(3, data["prunedDocs"])
        self.assertIn("crashEvents/evt_old_1_00000004", deleted)
        self.assertEqual(500, data["total30d"])
        self.assertEqual(3, data["total7d"])
        self.assertEqual(2, data["today"])
        self.assertEqual(2, daily["2026-12-22"])
        self.assertEqual(1, daily["2026-12-18"])
        self.assertEqual("0123456789abcdef", data["groups"][0]["fp"])
        self.assertEqual(2, data["groups"][0]["count"])
        self.assertEqual(["macos", "windows"], data["groups"][0]["platforms"])
        self.assertEqual({"v": "1.0.260", "c": 497}, data["byVersion"][0])
        self.assertEqual({"v": "1.0.266", "c": 2}, data["byVersion"][1])

        hist, _arch, _deltas, _split = sync_stats_mod.merge_history(
            prior_history=[{"d": "2026-12-18", "dl": 100, "dDl": 0}],
            today_str="2026-12-22",
            downloads={"total": 110, "deltaTotal": 0, "platforms": {"android": 40, "windows": 30, "macArm": 20, "macIntel": 15, "linux": 5}},
            total_stars=1,
            threads_count=1,
            gsc=None,
            traffic=None,
            crash_daily_map=daily,
        )
        self.assertEqual(1, hist[0]["cr"])
        self.assertEqual(2, hist[-1]["cr"])

        # Verify latest_app_version filters and prunes older versions
        ver_deleted: list[str] = []
        orig_http = sync_stats_mod.http_json
        orig_del = sync_stats_mod.fs_delete_doc
        try:
            sync_stats_mod.http_json = lambda *args, **kwargs: (200, {"documents": docs[:4]})
            sync_stats_mod.fs_delete_doc = lambda _proj, _tok, path: ver_deleted.append(path)
            vdata, _vdaily, vstatus = sync_stats_mod.fetch_crash_events(
                "noteelus-community", "tok", dt.date(2026, 12, 22), latest_app_version="v1.0.266"
            )
        finally:
            sync_stats_mod.http_json = orig_http
            sync_stats_mod.fs_delete_doc = orig_del

        self.assertTrue(vstatus["ok"])
        self.assertEqual("1.0.266", vdata["targetVersion"])
        self.assertEqual(2, vdata["total30d"])
        self.assertEqual(2, vdata["prunedDocs"])
        self.assertIn("crashEvents/evt_week_1_0000003", ver_deleted)
        self.assertIn("crashEvents/evt_old_1_00000004", ver_deleted)

    def test_fetch_site_daily_sanitizes_poisoned_values_and_prunes_future_days(self) -> None:
        import datetime as dt

        docs = [
            {
                "name": "projects/noteelus-community/databases/(default)/documents/siteDaily/2026-12-22",
                "fields": {
                    "visits": {"stringValue": "not-a-number"},
                    "dl_total": {"integerValue": "999999999999"},
                    "cc_FR": {"integerValue": "-42"},
                    "cc_US": {"integerValue": "7"},
                    "out_kofi": {"booleanValue": True},
                },
            },
            {
                "name": "projects/noteelus-community/databases/(default)/documents/siteDaily/2099-01-01",
                "fields": {
                    "visits": {"integerValue": "500"},
                },
            },
        ]
        deleted: list[str] = []
        orig_http = sync_stats_mod.http_json
        orig_del = sync_stats_mod.fs_delete_doc
        try:
            sync_stats_mod.http_json = lambda *args, **kwargs: (200, {"documents": docs})
            sync_stats_mod.fs_delete_doc = lambda _proj, _tok, path: deleted.append(path)
            data, daily, status = sync_stats_mod.fetch_site_daily("noteelus-community", "tok", dt.date(2026, 12, 22))
        finally:
            sync_stats_mod.http_json = orig_http
            sync_stats_mod.fs_delete_doc = orig_del

        self.assertTrue(status["ok"])
        self.assertIn("siteDaily/2099-01-01", deleted)
        self.assertEqual(0, data["today"]["visits"])
        self.assertEqual(10_000_000, data["today"]["dlClicks"])
        self.assertEqual(0, data["outbound30d"]["kofi"])
        self.assertEqual([{"cc": "US", "v": 7, "dl": 0, "conv": 0.0}], data["byCountry"])
        self.assertEqual({"vis": 0, "sDl": 10_000_000}, daily["2026-12-22"])
        self.assertNotIn("2099-01-01", daily)


if __name__ == "__main__":
    unittest.main()
