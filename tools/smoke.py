"""설치 파일을 설치하고 켜 본 뒤 지우는 검사.

앱은 임시 홈 폴더로 켜고 새 버전 확인은 끔. macOS는 dmg 안의 앱을 임시 폴더에 복사하고,
Windows는 사용자 영역에 설치하므로 CI처럼 버려도 되는 컴퓨터에서만 실행.
"""

import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
from pathlib import Path

WAIT_SECONDS = 30
# 앱이 설정을 다시 쓰면 모르는 항목이 사라지는 것으로 저장을 확인.
SEED = {"checkUpdates": False, "smoke": True}


def run(*command):
    subprocess.run([str(part) for part in command], check=True)


def settings_folder(home):
    if sys.platform == "win32":
        return home / "AppData" / "Roaming" / "DawnExpedition"
    return home / "Library" / "Application Support" / "DawnExpedition"


def check_shortcut(mount):
    link = mount / "Applications"
    if not link.is_symlink() or os.readlink(link) != "/Applications":
        raise SystemExit("dmg에 Applications 바로가기가 없음")


def check_notices(resources, runtime):
    """설치한 앱 폴더의 라이선스와 함께 담은 Java 런타임의 것."""
    needed = [resources / "licenses" / name for name in ("LICENSE", "NOTICE", "THIRD-PARTY-NOTICES.txt")]
    needed += [runtime / "legal" / "java.base" / name for name in ("LICENSE", "ASSEMBLY_EXCEPTION")]
    missing = [path.name for path in needed if not path.is_file() or path.stat().st_size == 0]
    if missing:
        raise SystemExit(f"라이선스 파일이 없음: {', '.join(missing)}")


def check_signature(app):
    """createDistributable이 하는 서명(임시 서명과 hardened runtime)인지 확인."""
    run("codesign", "--verify", "--deep", "--strict", app)
    shown = subprocess.run(["codesign", "-d", "--verbose=2", str(app)], check=True, capture_output=True, text=True)
    if "(adhoc,runtime)" not in shown.stderr:
        raise SystemExit(f"앱의 서명이 다름: {shown.stderr}")


def check_launch(executable, home):
    folder = settings_folder(home)
    folder.mkdir(parents=True)
    settings = folder / "settings.json"
    settings.write_text(json.dumps(SEED), encoding="utf-8")
    environment = dict(
        os.environ,
        HOME=str(home),
        APPDATA=str(home / "AppData" / "Roaming"),
        JAVA_TOOL_OPTIONS=f'-Duser.home="{home}"',
    )
    process = subprocess.Popen([str(executable)], env=environment)
    try:
        time.sleep(WAIT_SECONDS)
        if process.poll() is not None:
            raise SystemExit(f"앱이 끝남: {process.returncode}")
        if "smoke" in json.loads(settings.read_text(encoding="utf-8")):
            raise SystemExit("앱이 설정을 쓰지 않음")
        if not (folder / "app.lock").is_file():
            raise SystemExit("앱 폴더를 쓰지 않음")
        # 새 버전 확인은 묻기 전에 update.json을 남김.
        if (folder / "update.json").exists():
            raise SystemExit("앱이 새 버전을 확인함")
    finally:
        if sys.platform == "win32":
            # 실행 파일이 Java 프로세스를 하나 더 띄움.
            subprocess.run(["taskkill", "/T", "/F", "/PID", str(process.pid)], check=False)
        else:
            process.terminate()
        process.wait(timeout=30)


def smoke_mac(installer, work):
    mount = work / "mount"
    installed = work / "Applications" / "DawnExpedition.app"
    mount.mkdir()
    run("hdiutil", "attach", installer, "-nobrowse", "-readonly", "-mountpoint", mount)
    try:
        check_shortcut(mount)
        check_signature(mount / "DawnExpedition.app")
        run("ditto", mount / "DawnExpedition.app", installed)
    finally:
        run("hdiutil", "detach", mount)
    check_signature(installed)
    check_notices(installed / "Contents/app/resources", installed / "Contents/runtime/Contents/Home")
    executable = installed / "Contents" / "MacOS" / "DawnExpedition"
    build = subprocess.run(["vtool", "-show-build", executable], check=True, capture_output=True, text=True)
    sdk = re.search(r"sdk (\d+)", build.stdout)
    # macOS 26보다 낮은 SDK 표시면 Liquid Glass 모양이 나오지 않음.
    if sdk is None or int(sdk.group(1)) < 26:
        raise SystemExit(f"실행 파일의 SDK 표시가 낮음: {build.stdout}")
    check_launch(executable, work / "home")
    shutil.rmtree(installed)


def smoke_windows(installer, work):
    log = work / "msi.log"
    run("msiexec", "/i", installer, "/qn", "/norestart", "/l*v", log)
    executable = Path(os.environ["LOCALAPPDATA"]) / "DawnExpedition" / "DawnExpedition.exe"
    try:
        if not executable.is_file():
            raise SystemExit(f"설치한 실행 파일이 없음: {executable}")
        check_notices(executable.parent / "app" / "resources", executable.parent / "runtime")
        check_launch(executable, work / "home")
    finally:
        run("msiexec", "/x", installer, "/qn", "/norestart")
    if executable.exists():
        raise SystemExit("지운 뒤에도 실행 파일이 남음")


if __name__ == "__main__":
    package = Path(sys.argv[1]).resolve()
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as folder:
        smoke = smoke_windows if sys.platform == "win32" else smoke_mac
        smoke(package, Path(folder).resolve())
    print("smoke ok")
