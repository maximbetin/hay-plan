"""Score the live forecast with the app's own code and print the contradictions found."""
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
OUT = Path(tempfile.gettempdir()) / "hayplan-calculo"


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    sources = OUT / "src"
    shutil.rmtree(sources, ignore_errors=True)
    sources.mkdir(parents=True)
    shutil.copy(HERE / "Sondeo.kt", sources)
    report = OUT / "informe.txt"
    report.unlink(missing_ok=True)

    env = dict(os.environ, HAYPLAN_OUT=str(OUT), HAYPLAN_EXTRA_TESTS=str(sources))
    env.setdefault("GRADLE_USER_HOME", str(ROOT / ".gradle"))
    local_sdk = ROOT / ".gradle" / "android-sdk"
    if "ANDROID_HOME" not in env and local_sdk.is_dir():
        env["ANDROID_HOME"] = str(local_sdk)
    gradle = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    run = subprocess.run(
        [str(gradle), "--no-daemon", "--console=plain", "-I", str(HERE / "sondeo.init.gradle"),
         "testDebugUnitTest", "--rerun", "--tests", "*Sondeo"],
        cwd=ROOT, env=env, text=True, encoding="utf-8", errors="replace",
        stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if not report.exists():
        print("\n".join(run.stdout.splitlines()[-40:]))
        sys.exit("The probe did not finish.")
    print(report.read_text(encoding="utf-8"))


main()
