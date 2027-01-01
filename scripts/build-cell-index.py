#!/usr/bin/env python3
"""Convert a licensed OpenCellID full country export into VeVak's reproducible France asset.

No network, no token, no user observations. Source CSV is supplied by the maintainer.
"""
import argparse
import csv
import gzip
import hashlib
import json
import math
import re
import shutil
import sqlite3
import tempfile
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets/cells"
SCHEMA = """CREATE TABLE cells (
radio TEXT, mcc INTEGER, mnc INTEGER, area INTEGER, cid INTEGER,
lat REAL, lon REAL, radius INTEGER, samples INTEGER, updated INTEGER,
PRIMARY KEY(radio,mcc,mnc,area,cid)) WITHOUT ROWID"""
PATTERN = re.compile(r"208-[a-f0-9]{64}\.sqlite\.gz")
MAX_UNCOMPRESSED = 150 * 1024 * 1024

def parse(row, now):
    if len(row) != 14:
        return None
    try:
        radio = row[0].strip()
        mcc, mnc, area, cid = map(int, row[1:5])
        lon, lat = map(float, row[6:8])
        radius, samples, updated = int(row[8]), int(row[9]), int(row[12])
        if radio not in ("GSM", "UMTS", "LTE", "NR"):
            return None
        if not (100 <= mcc <= 999 and 0 <= mnc <= 999):
            return None
        if not (0 <= area <= (16777215 if radio in ("LTE", "NR") else 65535)):
            return None
        if not (1 <= cid <= {"NR": 68719476735, "GSM": 65535}.get(radio, 268435455)):
            return None
        if not (math.isfinite(lat) and math.isfinite(lon) and -90 <= lat <= 90 and -180 <= lon <= 180 and (lat or lon)):
            return None
        if not (1 <= radius <= 100000 and samples >= 2 and now - 548 * 86400 <= updated <= now):
            return None
        return (radio, mcc, mnc, area, cid, lat, lon, radius, samples, updated)
    except (ValueError, OverflowError):
        return None

def build(source, destination, now):
    destination.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=destination) as temp:
        temp = Path(temp)
        db_path = temp / "cells.sqlite"
        with sqlite3.connect(db_path) as db:
            db.execute(SCHEMA)
            open_source = gzip.open if source.suffix == ".gz" else open
            input_rows = 0
            with open_source(source, "rt", encoding="utf-8-sig", newline="") as stream:
                for row in csv.reader(stream):
                    input_rows += 1
                    if input_rows > 3_000_000:
                        raise ValueError("Expected a single country export")
                    # Reject any foreign country even if the row is otherwise low quality.
                    if len(row) == 14 and row[1].isdigit() and int(row[1]) != 208:
                        raise ValueError("Expected MCC 208 country export only")
                    record = parse(row, now)
                    if record:
                        db.execute("INSERT INTO cells VALUES (?,?,?,?,?,?,?,?,?,?) "
                                   "ON CONFLICT(radio,mcc,mnc,area,cid) DO UPDATE SET "
                                   "lat=excluded.lat,lon=excluded.lon,radius=excluded.radius,"
                                   "samples=excluded.samples,updated=excluded.updated "
                                   "WHERE excluded.updated >= cells.updated", record)
            count, oldest, newest = db.execute("SELECT COUNT(*),MIN(updated),MAX(updated) FROM cells").fetchone()
            if not count:
                raise ValueError("No current usable French cells")
            db.commit()
            db.execute("VACUUM")
            assert db.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
        if db_path.stat().st_size > MAX_UNCOMPRESSED:
            raise ValueError("Bundled index exceeds runtime extraction budget")
        with db_path.open("rb") as src:
            digest = hashlib.file_digest(src, "sha256").hexdigest()
        filename = f"208-{digest}.sqlite.gz"
        archive = temp / filename
        with db_path.open("rb") as src, archive.open("wb") as target:
            with gzip.GzipFile(filename="", mode="wb", fileobj=target, compresslevel=9, mtime=0) as encoded:
                shutil.copyfileobj(src, encoded)
        meta = {
            "dataset": "OpenCellID France (MCC 208)",
            "source": "https://opencellid.org/downloads",
            "license": "https://creativecommons.org/licenses/by-sa/4.0/",
            "changes": "Filtered invalid, stale and weak records; indexed selected source columns; deduplicated by full radio identity.",
            "asset": filename, "sha256_uncompressed": digest, "rows": count,
            "oldest_observation_epoch": oldest, "newest_observation_epoch": newest,
            "selection_epoch": now,
            "compressed_bytes": archive.stat().st_size, "uncompressed_bytes": db_path.stat().st_size,
        }
        archive.replace(destination / filename)
        (temp / "208.json").write_text(json.dumps(meta, indent=2) + "\n", encoding="utf-8")
        (temp / "208.json").replace(destination / "208.json")
        for old in destination.iterdir():
            if PATTERN.fullmatch(old.name) and old.name != filename:
                old.unlink()
        return meta

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="Official full MCC 208 CSV or CSV.GZ")
    parser.add_argument("--destination", type=Path, default=ASSETS)
    parser.add_argument("--as-of", type=int, default=int(time.time()), help="Epoch seconds for reproducible freshness filtering")
    args = parser.parse_args()
    print(json.dumps(build(args.source, args.destination, args.as_of), indent=2))
