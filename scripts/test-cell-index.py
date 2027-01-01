#!/usr/bin/env python3
"""Exercise the bundle builder with synthetic fixtures only, never package fixture data."""
import importlib.util
import subprocess
import sys
import tempfile
from pathlib import Path
HERE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("builder", HERE / "build-cell-index.py")
builder = importlib.util.module_from_spec(spec)
spec.loader.exec_module(builder)
with tempfile.TemporaryDirectory() as work:
    path = Path(work)
    source = path / "208.csv"
    # Same CID for two different networks; invalid/old row must not appear.
    source.write_text("LTE,208,1,123,456,0,4.0,49.0,250,5,1,1700000000,1700000100,0\n"
                      "LTE,208,2,123,456,0,5.0,48.0,500,3,1,1700000000,1700000101,0\n"
                      "GSM,208,1,123,7,0,4,49,250,1,1,1700000000,1700000100,0\n")
    output = path / "assets"
    meta = builder.build(source, output, 1700000200)
    assert meta["rows"] == 2
    assert builder.build(source, output, 1700000200)["asset"] == meta["asset"]
    subprocess.run([sys.executable, str(HERE / "check-cell-index.py"), "--require", "--directory", str(output)], check=True)
    source.write_text("LTE,310,1,123,456,0,4.0,49.0,250,5,1,1700000000,1700000100,0\n")
    try:
        builder.build(source, output, 1700000200)
    except ValueError:
        pass
    else:
        raise AssertionError("foreign MCC accepted")
    assert (output / meta["asset"]).exists()
    us = builder.build(source, output, 1700000200, 310)
    assert us["rows"] == 1 and (output / meta["asset"]).exists()
    subprocess.run([sys.executable, str(HERE / "check-cell-index.py"), "--require", "--directory", str(output)], check=True)
print("Cell-index synthetic tests passed (no production asset generated).")
