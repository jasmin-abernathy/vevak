#!/usr/bin/env python3
"""Check that the APK's optional France asset is real, coherent, and reproducible."""
import argparse
import gzip
import hashlib
import json
import re
import sqlite3
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument("--require", action="store_true", help="Fail if the real France asset has not been supplied")
parser.add_argument("--directory", type=Path, default=ROOT / "app/src/main/assets/cells")
args = parser.parse_args()
files = list(args.directory.glob("*.sqlite.gz"))
manifests = list(args.directory.glob("*.json"))
if args.require and not any(f.name.startswith("208-") for f in files):
    raise SystemExit("ERROR: France OpenCellID asset not supplied; cannot ship as preinstalled")
assert len(files) == len(manifests), "Expected one manifest per asset"
if not files:
    print("NOTICE: no bundled database in this build")
for asset in files:
    assert re.fullmatch(r"[0-9]{3}-[a-f0-9]{64}\.sqlite\.gz", asset.name)
    mcc = int(asset.name[:3])
    meta = json.loads((args.directory / f"{mcc}.json").read_text())
    assert asset.name == meta["asset"] and meta["mcc"] == mcc
    with tempfile.TemporaryDirectory() as work:
        file = Path(work) / "cells.sqlite"
        h = hashlib.sha256()
        total = 0
        with gzip.open(asset, "rb") as src, file.open("wb") as out:
            while chunk := src.read(65536):
                total += len(chunk)
                assert total <= 150 * 1024 * 1024
                h.update(chunk)
                out.write(chunk)
        assert h.hexdigest() == meta["sha256_uncompressed"] == asset.name[4:-10]
        assert asset.stat().st_size == meta["compressed_bytes"] and total == meta["uncompressed_bytes"]
        with sqlite3.connect(f"file:{file}?mode=ro", uri=True) as db:
            assert db.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
            count, foreign, oldest, newest = db.execute(
                "SELECT count(*),sum(mcc<>?),min(updated),max(updated) FROM cells", (mcc,)
            ).fetchone()
            assert count == meta["rows"] and count > 0 and foreign == 0
            assert oldest == meta["oldest_observation_epoch"] and newest == meta["newest_observation_epoch"]
    print(f"Verified MCC {mcc} asset: {count} cells, {asset.stat().st_size} compressed bytes")
