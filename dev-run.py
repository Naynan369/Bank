#!/usr/bin/env python3
"""Restart the JavaFX app after source, stylesheet, or Maven changes."""

from __future__ import annotations

import os
import signal
import subprocess
import sys
import time
from pathlib import Path


ROOT = Path(__file__).resolve().parent
WATCHED_SUFFIXES = {".java", ".css", ".fxml"}
POLL_SECONDS = 0.4
QUIET_SECONDS = 0.8


def snapshot() -> tuple[tuple[str, int, int], ...]:
    files: list[tuple[str, int, int]] = []
    for base in (ROOT / "src/main/java", ROOT / "src/main/resources"):
        if not base.exists():
            continue
        for path in base.rglob("*"):
            if path.is_file() and path.suffix in WATCHED_SUFFIXES:
                stat = path.stat()
                files.append((str(path.relative_to(ROOT)), stat.st_mtime_ns, stat.st_size))
    pom = ROOT / "pom.xml"
    if pom.exists():
        stat = pom.stat()
        files.append(("pom.xml", stat.st_mtime_ns, stat.st_size))
    return tuple(sorted(files))


def start_app() -> subprocess.Popen[bytes]:
    print("Starting Bank Simulation Studio with Maven…", flush=True)
    return subprocess.Popen(
        ["mvn", "javafx:run"],
        cwd=ROOT,
        start_new_session=True,
    )


def stop_app(process: subprocess.Popen[bytes]) -> None:
    if process.poll() is not None:
        return
    try:
        os.killpg(process.pid, signal.SIGINT)
        process.wait(timeout=8)
    except (ProcessLookupError, subprocess.TimeoutExpired):
        try:
            os.killpg(process.pid, signal.SIGTERM)
            process.wait(timeout=4)
        except (ProcessLookupError, subprocess.TimeoutExpired):
            try:
                os.killpg(process.pid, signal.SIGKILL)
            except ProcessLookupError:
                pass


def main() -> int:
    previous = snapshot()
    process: subprocess.Popen[bytes] | None = start_app()
    last_change: float | None = None
    try:
        while True:
            time.sleep(POLL_SECONDS)
            current = snapshot()
            now = time.monotonic()
            if current != previous:
                previous = current
                last_change = now
            if last_change is not None and now - last_change >= QUIET_SECONDS:
                print("Source change detected; restarting the app…", flush=True)
                if process is not None:
                    stop_app(process)
                process = start_app()
                last_change = None
            elif process is not None and process.poll() is not None:
                print(
                    f"App exited with status {process.returncode}. Waiting for a file change; "
                    "press Ctrl+C to stop the watcher.",
                    flush=True,
                )
                process = None
    except KeyboardInterrupt:
        print("Stopping the watcher…", flush=True)
        if process is not None:
            stop_app(process)
        return 0


if __name__ == "__main__":
    sys.exit(main())
