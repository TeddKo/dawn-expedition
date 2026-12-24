"""릴리스에 올릴 설치 파일의 이름과 SHA-256 목록."""

import hashlib
import re
import shutil
import sys
from pathlib import Path

SUMS = "SHA256SUMS.txt"
# 앱의 업데이트 확인이 같은 이름을 만듦 (UpdateLogic.kt).
SUFFIXES = ("-macos-arm64.dmg", "-macos-x64.dmg", "-windows-x64.msi")


def collect(version, suffix, binaries, out):
    """binaries 아래에 하나뿐인 설치 파일을 릴리스 이름으로 복사."""
    if not re.fullmatch(r"[1-9]\d{0,2}\.\d{1,3}\.\d{1,5}", version):
        raise ValueError(f"버전 모양이 아님: {version}")
    if suffix not in SUFFIXES:
        raise ValueError(f"배포하지 않는 설치 파일: {suffix}")
    found = list(Path(binaries).rglob("*" + Path(suffix).suffix))
    if len(found) != 1:
        raise ValueError(f"설치 파일이 {len(found)}개")
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    return Path(shutil.copy(found[0], out / f"DawnExpedition-{version}{suffix}"))


def write_sums(folder):
    """folder의 파일마다 `sha256sum` 모양 한 줄."""
    folder = Path(folder)
    lines = [
        f"{hashlib.sha256(path.read_bytes()).hexdigest()}  {path.name}\n"
        for path in sorted(folder.iterdir())
        if path.is_file() and path.name != SUMS
    ]
    if not lines:
        raise ValueError("올릴 파일이 없음")
    (folder / SUMS).write_text("".join(lines), encoding="utf-8", newline="\n")


if __name__ == "__main__":
    command, *arguments = sys.argv[1:]
    if command == "collect":
        print(collect(*arguments))
    elif command == "sums":
        write_sums(*arguments)
    else:
        sys.exit(f"모르는 명령: {command}")
