"""
STARK BioGen RAM Optimizer & Intelligent Data-Handling Manager.

Provides deterministic memory management and adaptive dataset loading for
bioinformatics, omics, and QSAR workloads on constrained laptops, Android/Termux,
and Docker containers:
  1. Cross-platform RAM telemetry (psutil -> Linux /proc -> Windows ctypes).
  2. Loss-aware pandas DataFrame dtype downcasting & categorical compression
     (typically 50-80% RAM reduction).
  3. Adaptive loading strategy router:
       - in_memory_optimized  (< 50 MB & healthy RAM)
       - chunked_streaming    (50-250 MB or moderate/high RAM pressure)
       - sqlite_disk_spill    (> 250 MB or critical RAM pressure; constant RAM)
  4. Byte-bounded LRU cache with automatic eviction under memory pressure.
  5. Active RAM reclamation (cache sweep + gc.collect + glibc malloc_trim).
"""
from __future__ import annotations

import ctypes
import gc
import io
import os
import platform
import sqlite3
import sys
import tempfile
import threading
import time
from collections import OrderedDict
from dataclasses import dataclass, asdict
from pathlib import Path
from typing import Any, Iterator

import numpy as np
import pandas as pd


# ---------------------------------------------------------------------------
# 1. Cross-Platform RAM Telemetry (zero mandatory external deps)
# ---------------------------------------------------------------------------

def get_ram_snapshot() -> dict[str, Any]:
    """Return process RSS and system memory metrics without requiring psutil."""
    total_mb = 0.0
    avail_mb = 0.0
    process_rss_mb = 0.0

    # Try psutil first if installed
    try:
        import psutil  # type: ignore

        vm = psutil.virtual_memory()
        total_mb = vm.total / (1024 * 1024)
        avail_mb = vm.available / (1024 * 1024)
        process_rss_mb = psutil.Process(os.getpid()).memory_info().rss / (1024 * 1024)
    except Exception:
        sys_name = platform.system().lower()
        if sys_name == "linux":
            try:
                meminfo: dict[str, int] = {}
                with open("/proc/meminfo", "r", encoding="utf-8") as fh:
                    for line in fh:
                        parts = line.split()
                        if len(parts) >= 2:
                            meminfo[parts[0].rstrip(":")] = int(parts[1])
                total_mb = meminfo.get("MemTotal", 0) / 1024.0
                avail_mb = meminfo.get("MemAvailable", meminfo.get("MemFree", 0)) / 1024.0
            except Exception:
                pass
            try:
                with open("/proc/self/status", "r", encoding="utf-8") as fh:
                    for line in fh:
                        if line.startswith("VmRSS:"):
                            process_rss_mb = int(line.split()[1]) / 1024.0
                            break
            except Exception:
                pass
        elif sys_name == "windows":
            try:
                class MEMORYSTATUSEX(ctypes.Structure):
                    _fields_ = [
                        ("dwLength", ctypes.c_ulong),
                        ("dwMemoryLoad", ctypes.c_ulong),
                        ("ullTotalPhys", ctypes.c_ulonglong),
                        ("ullAvailPhys", ctypes.c_ulonglong),
                        ("ullTotalPageFile", ctypes.c_ulonglong),
                        ("ullAvailPageFile", ctypes.c_ulonglong),
                        ("ullTotalVirtual", ctypes.c_ulonglong),
                        ("ullAvailVirtual", ctypes.c_ulonglong),
                        ("sullAvailExtendedVirtual", ctypes.c_ulonglong),
                    ]

                stat = MEMORYSTATUSEX()
                stat.dwLength = ctypes.sizeof(MEMORYSTATUSEX)
                ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(stat))
                total_mb = stat.ullTotalPhys / (1024 * 1024)
                avail_mb = stat.ullAvailPhys / (1024 * 1024)
            except Exception:
                pass

    used_pct = round(((total_mb - avail_mb) / total_mb) * 100.0, 1) if total_mb > 0 else 0.0
    if used_pct >= 88.0 or (avail_mb > 0 and avail_mb < 512):
        pressure = "CRITICAL"
    elif used_pct >= 75.0 or (avail_mb > 0 and avail_mb < 1024):
        pressure = "HIGH"
    elif used_pct >= 60.0:
        pressure = "MODERATE"
    else:
        pressure = "LOW"

    return {
        "system_total_mb": round(total_mb, 1),
        "system_available_mb": round(avail_mb, 1),
        "system_used_pct": used_pct,
        "process_rss_mb": round(process_rss_mb, 2),
        "pressure": pressure,
    }


def _try_malloc_trim() -> bool:
    """Ask Linux glibc to return freed heap arenas to the OS."""
    if platform.system().lower() != "linux":
        return False
    try:
        libc = ctypes.CDLL("libc.so.6")
        libc.malloc_trim(0)
        return True
    except Exception:
        return False


# ---------------------------------------------------------------------------
# 2. DataFrame Memory Compression Engine
# ---------------------------------------------------------------------------

def optimize_dataframe_memory(
    df: pd.DataFrame,
    categorical_threshold: float = 0.5,
    downcast_floats: bool = True,
) -> tuple[pd.DataFrame, dict[str, Any]]:
    """Downcast numeric columns and convert low-cardinality strings to category."""
    before_bytes = int(df.memory_usage(deep=True).sum())
    out = df.copy()
    n_rows = len(out)

    for col in out.columns:
        ser = out[col]
        dtype = ser.dtype

        if pd.api.types.is_integer_dtype(dtype):
            c_min, c_max = ser.min(), ser.max()
            if pd.notna(c_min) and pd.notna(c_max):
                if c_min >= np.iinfo(np.int8).min and c_max <= np.iinfo(np.int8).max:
                    out[col] = ser.astype(np.int8)
                elif c_min >= np.iinfo(np.int16).min and c_max <= np.iinfo(np.int16).max:
                    out[col] = ser.astype(np.int16)
                elif c_min >= np.iinfo(np.int32).min and c_max <= np.iinfo(np.int32).max:
                    out[col] = ser.astype(np.int32)
        elif downcast_floats and pd.api.types.is_float_dtype(dtype):
            c_min, c_max = ser.min(), ser.max()
            if pd.notna(c_min) and pd.notna(c_max):
                if c_min >= np.finfo(np.float32).min and c_max <= np.finfo(np.float32).max:
                    out[col] = ser.astype(np.float32)
        elif (pd.api.types.is_object_dtype(dtype) or pd.api.types.is_string_dtype(dtype)) and n_rows > 0:
            n_unique = ser.nunique(dropna=True)
            if n_unique > 0 and (n_unique / n_rows) <= categorical_threshold:
                out[col] = ser.astype("category")

    after_bytes = int(out.memory_usage(deep=True).sum())
    saved_bytes = max(0, before_bytes - after_bytes)
    reduction_pct = round((saved_bytes / before_bytes) * 100.0, 1) if before_bytes > 0 else 0.0

    report = {
        "rows": n_rows,
        "columns": len(out.columns),
        "before_mb": round(before_bytes / (1024 * 1024), 4),
        "after_mb": round(after_bytes / (1024 * 1024), 4),
        "saved_mb": round(saved_bytes / (1024 * 1024), 4),
        "reduction_pct": reduction_pct,
    }
    return out, report


# ---------------------------------------------------------------------------
# 3. Byte-Bounded LRU Cache with Pressure Eviction
# ---------------------------------------------------------------------------

class BoundedDataCache:
    """Thread-safe LRU cache bounded by memory footprint and TTL."""

    def __init__(self, max_mb: float = 256.0, ttl_sec: int = 1800):
        self.max_bytes = int(max_mb * 1024 * 1024)
        self.ttl_sec = ttl_sec
        self._lock = threading.Lock()
        self._store: OrderedDict[str, tuple[Any, int, float]] = OrderedDict()
        self._current_bytes = 0

    def _estimate_size(self, value: Any) -> int:
        if isinstance(value, pd.DataFrame):
            return int(value.memory_usage(deep=True).sum())
        if isinstance(value, (bytes, bytearray)):
            return len(value)
        return sys.getsizeof(value)

    def put(self, key: str, value: Any) -> None:
        size = self._estimate_size(value)
        now = time.time()
        with self._lock:
            if key in self._store:
                _, old_sz, _ = self._store.pop(key)
                self._current_bytes -= old_sz
            # Evict expired or oldest until within budget
            self._evict_expired_locked(now)
            while self._store and (self._current_bytes + size > self.max_bytes):
                _, (_, old_sz, _) = self._store.popitem(last=False)
                self._current_bytes -= old_sz
            if size <= self.max_bytes:
                self._store[key] = (value, size, now)
                self._current_bytes += size

    def get(self, key: str) -> Any | None:
        now = time.time()
        with self._lock:
            item = self._store.get(key)
            if not item:
                return None
            val, sz, ts = item
            if now - ts > self.ttl_sec:
                self._store.pop(key, None)
                self._current_bytes -= sz
                return None
            self._store.move_to_end(key)
            return val

    def _evict_expired_locked(self, now: float) -> int:
        evicted = 0
        for k in list(self._store.keys()):
            _, sz, ts = self._store[k]
            if now - ts > self.ttl_sec:
                self._store.pop(k, None)
                self._current_bytes -= sz
                evicted += 1
        return evicted

    def clear(self) -> int:
        with self._lock:
            count = len(self._store)
            self._store.clear()
            self._current_bytes = 0
            return count

    def stats(self) -> dict[str, Any]:
        with self._lock:
            return {
                "items": len(self._store),
                "used_mb": round(self._current_bytes / (1024 * 1024), 3),
                "budget_mb": round(self.max_bytes / (1024 * 1024), 1),
            }


# ---------------------------------------------------------------------------
# 4. Intelligent Data-Handling Manager (Adaptive Tiering & Disk Spill)
# ---------------------------------------------------------------------------

@dataclass
class LoadingPlan:
    strategy: str            # "in_memory_optimized" | "chunked_streaming" | "sqlite_disk_spill"
    file_size_mb: float
    recommended_chunksize: int
    reason: str
    ram_pressure: str


class IntelligentDataManager:
    """
    Coordinates adaptive dataset loading, RAM optimization, chunked streaming,
    and SQLite WAL disk-spilling for oversized datasets.
    """

    def __init__(self, cache_budget_mb: float = 256.0, spill_dir: Path | None = None):
        self.cache = BoundedDataCache(max_mb=cache_budget_mb)
        self.spill_dir = spill_dir or (Path(tempfile.gettempdir()) / "stark_biogen_spill")
        self.spill_dir.mkdir(parents=True, exist_ok=True)

    def choose_loading_strategy(self, file_size_bytes: int) -> LoadingPlan:
        size_mb = round(file_size_bytes / (1024 * 1024), 3)
        ram = get_ram_snapshot()
        pressure = ram["pressure"]
        avail_mb = ram["system_available_mb"] or 4096.0

        # Estimate pandas expansion (~3.5x raw CSV size in RAM before downcasting)
        est_df_mb = size_mb * 3.5

        if pressure == "CRITICAL" or size_mb >= 250.0 or est_df_mb > (avail_mb * 0.45):
            return LoadingPlan(
                strategy="sqlite_disk_spill",
                file_size_mb=size_mb,
                recommended_chunksize=25_000,
                reason=f"Large payload ({size_mb} MB) or {pressure} RAM pressure; spilling to SQLite WAL for constant-RAM querying.",
                ram_pressure=pressure,
            )
        if pressure in ("HIGH", "MODERATE") or size_mb >= 50.0:
            chunk = 20_000 if pressure == "HIGH" else 50_000
            return LoadingPlan(
                strategy="chunked_streaming",
                file_size_mb=size_mb,
                recommended_chunksize=chunk,
                reason=f"Medium payload ({size_mb} MB, {pressure} pressure); streaming in {chunk:,}-row chunks.",
                ram_pressure=pressure,
            )
        return LoadingPlan(
            strategy="in_memory_optimized",
            file_size_mb=size_mb,
            recommended_chunksize=0,
            reason=f"Compact payload ({size_mb} MB, {pressure} pressure); loading in RAM with automatic dtype downcasting.",
            ram_pressure=pressure,
        )

    def stream_csv_chunks(
        self,
        source: Path | bytes,
        chunksize: int = 25_000,
        sep: str = ",",
    ) -> Iterator[pd.DataFrame]:
        """Yield dtype-optimized DataFrame chunks while keeping RAM flat."""
        reader_src = io.BytesIO(source) if isinstance(source, (bytes, bytearray)) else str(source)
        for chunk in pd.read_csv(reader_src, sep=sep, chunksize=chunksize, low_memory=True):
            opt_chunk, _ = optimize_dataframe_memory(chunk)
            yield opt_chunk
            del chunk

    def spill_csv_to_sqlite(
        self,
        source: Path | bytes,
        table_name: str = "dataset",
        chunksize: int = 25_000,
        sep: str = ",",
    ) -> dict[str, Any]:
        """Stream a large CSV directly into a SQLite WAL database on disk."""
        db_path = self.spill_dir / f"spill_{int(time.time() * 1000)}.db"
        conn = sqlite3.connect(str(db_path))
        conn.execute("PRAGMA journal_mode=WAL;")
        conn.execute("PRAGMA synchronous=NORMAL;")

        total_rows = 0
        columns: list[str] = []
        try:
            for idx, chunk in enumerate(self.stream_csv_chunks(source, chunksize=chunksize, sep=sep)):
                if idx == 0:
                    columns = list(chunk.columns)
                chunk.to_sql(table_name, conn, if_exists="append" if idx > 0 else "replace", index=False)
                total_rows += len(chunk)
                del chunk
                if idx % 5 == 0:
                    gc.collect()
            conn.commit()
        finally:
            conn.close()

        return {
            "strategy": "sqlite_disk_spill",
            "db_path": str(db_path),
            "table_name": table_name,
            "rows_indexed": total_rows,
            "columns": columns,
            "db_size_mb": round(db_path.stat().st_size / (1024 * 1024), 3),
        }

    def smart_ingest_csv(
        self,
        source: Path | bytes,
        filename: str = "dataset.csv",
        sep: str = ",",
    ) -> dict[str, Any]:
        """Automatically select the best RAM-safe ingestion strategy and return summary + savings."""
        size_bytes = len(source) if isinstance(source, (bytes, bytearray)) else Path(source).stat().st_size
        plan = self.choose_loading_strategy(size_bytes)

        if plan.strategy == "in_memory_optimized":
            reader_src = io.BytesIO(source) if isinstance(source, (bytes, bytearray)) else str(source)
            raw_df = pd.read_csv(reader_src, sep=sep, low_memory=True)
            opt_df, mem_rep = optimize_dataframe_memory(raw_df)
            del raw_df
            gc.collect()
            self.cache.put(filename, opt_df)
            return {
                "filename": filename,
                "plan": asdict(plan),
                "memory_optimization": mem_rep,
                "preview_rows": opt_df.head(5).to_dict(orient="records"),
                "ram_after": get_ram_snapshot(),
            }

        if plan.strategy == "chunked_streaming":
            total_rows = 0
            cols: list[str] = []
            null_counts: dict[str, int] = {}
            preview: list[dict[str, Any]] = []
            for idx, chunk in enumerate(self.stream_csv_chunks(source, chunksize=plan.recommended_chunksize, sep=sep)):
                if idx == 0:
                    cols = list(chunk.columns)
                    preview = chunk.head(5).to_dict(orient="records")
                total_rows += len(chunk)
                for c, n_null in chunk.isna().sum().items():
                    null_counts[str(c)] = null_counts.get(str(c), 0) + int(n_null)
                del chunk
            gc.collect()
            return {
                "filename": filename,
                "plan": asdict(plan),
                "stream_summary": {
                    "total_rows": total_rows,
                    "columns": cols,
                    "missing_values": null_counts,
                },
                "preview_rows": preview,
                "ram_after": get_ram_snapshot(),
            }

        # sqlite_disk_spill
        spill_info = self.spill_csv_to_sqlite(source, chunksize=plan.recommended_chunksize, sep=sep)
        return {
            "filename": filename,
            "plan": asdict(plan),
            "spill_info": spill_info,
            "ram_after": get_ram_snapshot(),
        }

    def optimize_ram_now(self, clear_cache: bool = True, clean_spill_older_sec: int = 3600) -> dict[str, Any]:
        """Actively reclaim RAM: evict cache, clean old spill DBs, run GC + malloc_trim."""
        before = get_ram_snapshot()
        evicted_items = self.cache.clear() if clear_cache else 0

        removed_spill_files = 0
        now = time.time()
        for f in self.spill_dir.glob("spill_*.db*"):
            try:
                if clean_spill_older_sec <= 0 or (now - f.stat().st_mtime) >= clean_spill_older_sec:
                    f.unlink(missing_ok=True)
                    removed_spill_files += 1
            except Exception:
                pass

        collected_objects = gc.collect()
        trimmed = _try_malloc_trim()
        after = get_ram_snapshot()

        return {
            "evicted_cache_items": evicted_items,
            "removed_spill_files": removed_spill_files,
            "gc_collected_objects": collected_objects,
            "os_malloc_trimmed": trimmed,
            "rss_before_mb": before["process_rss_mb"],
            "rss_after_mb": after["process_rss_mb"],
            "rss_freed_mb": round(max(0.0, before["process_rss_mb"] - after["process_rss_mb"]), 2),
            "ram_status": after,
            "cache_status": self.cache.stats(),
        }


_SINGLETON: IntelligentDataManager | None = None


def get_data_manager() -> IntelligentDataManager:
    global _SINGLETON
    if _SINGLETON is None:
        _SINGLETON = IntelligentDataManager()
    return _SINGLETON