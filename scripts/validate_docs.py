#!/usr/bin/env python3
"""Validate TaxOS documentation baseline.

Checks: required files exist, internal Markdown links resolve,
and no obvious secret patterns in Markdown. It does NOT check TODO/placeholder markers, and its regex secret checks are a lightweight local aid only — repository-wide secret scanning (e.g. gitleaks over full history) runs in CI.
Exits non-zero on any failure. No third-party dependencies.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

REQUIRED = [
    "README.md",
    "AGENTS.md",
    "SECURITY.md",
    ".gitignore",
    "docs/project-progress.md",
    "docs/requirements.md",
    "docs/architecture/overview.md",
    "docs/architecture/module-ownership.md",
    "docs/architecture/data-model.md",
    "docs/architecture/blackcoat-integration.md",
    "docs/security/threat-model.md",
    "docs/security/security-and-privacy.md",
    "docs/roadmap.md",
    "docs/testing-strategy.md",
    "docs/traceability-matrix.md",
    "docs/adr/README.md",
    "docs/technical-debt.md",
    "docs/lessons-learned.md",
    "docs/operations/runbook.md",
]

SECRET_PATTERNS = [
    re.compile(r"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----"),
    re.compile(r"\bAKIA[0-9A-Z]{16}\b"),
    re.compile(r"\bgh[pousr]_[A-Za-z0-9]{20,}\b"),
    re.compile(r"\bsk-[A-Za-z0-9]{20,}\b"),
    re.compile(r"(?i)\b(?:api[_-]?key|password|secret)\s*[:=]\s*['\"][^'\"]{8,}['\"]"),
]

LINK_RE = re.compile(r"\[[^\]]*\]\(([^)]+)\)")


def main() -> int:
    errors: list[str] = []

    for rel in REQUIRED:
        if not (ROOT / rel).is_file():
            errors.append(f"missing required file: {rel}")

    excluded = {"node_modules", "target", "dist", ".git"}
    md_files = sorted(
        path for path in ROOT.rglob("*.md")
        if not excluded.intersection(path.relative_to(ROOT).parts)
    )
    for path in md_files:
        text = path.read_text(encoding="utf-8")
        rel = path.relative_to(ROOT)
        for pattern in SECRET_PATTERNS:
            if pattern.search(text):
                errors.append(f"possible secret pattern in {rel}: {pattern.pattern}")
        for target in LINK_RE.findall(text):
            target = target.strip().split("#", 1)[0]
            if not target or "://" in target or target.startswith("mailto:"):
                continue
            if not (path.parent / target).resolve().exists():
                errors.append(f"broken link in {rel}: {target}")

    if errors:
        print("Documentation validation FAILED:")
        for error in errors:
            print(f"  - {error}")
        return 1

    print(f"Documentation validation passed: {len(REQUIRED)} required files, "
          f"{len(md_files)} markdown files, links and secret patterns clean.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
