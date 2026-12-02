#!/usr/bin/env python3
"""Shared private artifact helpers for transcription experiments."""

import hashlib
import json
import os
from pathlib import Path


def sha256(path):
    with Path(path).open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def save_inventory(inventory, output, repo):
    output, repo = Path(output).resolve(), Path(repo).resolve()
    if output.is_relative_to(repo):
        raise ValueError("Private inventory must be outside the repository")
    output.parent.mkdir(parents=True, exist_ok=True)
    descriptor = os.open(output, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(descriptor, "w", encoding="utf-8") as stream:
        json.dump(inventory, stream, indent=2, ensure_ascii=False, sort_keys=True)
        stream.write("\n")
