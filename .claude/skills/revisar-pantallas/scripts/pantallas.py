"""Render the app's screens on this computer with the live forecast and run the screen tests."""
import argparse
import os
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
OUT = Path(tempfile.gettempdir()) / "hayplan-pantallas"
SCREEN_TEST = ROOT / "app/src/androidTest/java/com/mbk/hayplan/ui/HayPlanScreenTest.kt"
SHEETS = {
    "claro": ["paseo", "playa", "detalle", "ultimo-dia", "ajustes"],
    "oscuro": ["oscuro-inicio", "oscuro-detalle"],
    "grande": ["grande-inicio", "grande-detalle"],
}
ROBOLECTRIC = """@org.junit.runner.RunWith(androidx.test.ext.junit.runners.AndroidJUnit4::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class HayPlanScreenTest"""


def prepare_sources():
    sources = OUT / "src"
    shutil.rmtree(sources, ignore_errors=True)
    sources.mkdir(parents=True)
    shutil.copy(HERE / "Capturas.kt", sources)
    original = SCREEN_TEST.read_text(encoding="utf-8")
    adapted = original.replace("class HayPlanScreenTest", ROBOLECTRIC, 1)
    if adapted == original:
        sys.exit(f"HayPlanScreenTest not found in {SCREEN_TEST}")
    (sources / SCREEN_TEST.name).write_text(adapted, encoding="utf-8")
    return sources


def report_tests():
    failed = False
    for file in sorted((ROOT / "app/build/test-results/testDebugUnitTest").glob("*.xml")):
        for case in ET.parse(file).getroot().iter("testcase"):
            problem = case.find("failure")
            failed |= problem is not None
            print(("FALLA  " if problem is not None else "ok     ") + case.get("name"))
            if problem is not None:
                print("       " + "\n       ".join((problem.text or "").strip().splitlines()[:6]))
    return failed


def build_sheets():
    from PIL import Image
    for sheet, names in SHEETS.items():
        images = [Image.open(OUT / f"{name}.png").convert("RGB") for name in names if (OUT / f"{name}.png").exists()]
        if not images:
            continue
        gap = 20
        canvas = Image.new("RGB", (sum(i.width for i in images) + gap * (len(images) + 1),
                                   max(i.height for i in images) + gap * 2), (208, 216, 214))
        x = gap
        for image in images:
            canvas.paste(image, (x, gap))
            x += image.width + gap
        canvas.resize((canvas.width * 2 // 3, canvas.height * 2 // 3)).save(OUT / f"{sheet}.png")
        print(OUT / f"{sheet}.png")


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser()
    parser.add_argument("--zona", default="GRAN_CANARIA", choices=["ASTURIAS", "GRAN_CANARIA", "SPAIN"])
    parser.add_argument("--lugar", default="")
    parser.add_argument("--hora", default="13:20")
    options = parser.parse_args()

    OUT.mkdir(parents=True, exist_ok=True)
    for old in OUT.glob("*.png"):
        old.unlink()
    env = dict(os.environ, HAYPLAN_OUT=str(OUT), HAYPLAN_EXTRA_TESTS=str(prepare_sources()),
               HAYPLAN_ZONA=options.zona, HAYPLAN_LUGAR=options.lugar, HAYPLAN_HORA=options.hora)
    env.setdefault("GRADLE_USER_HOME", str(ROOT / ".gradle"))
    local_sdk = ROOT / ".gradle" / "android-sdk"
    if "ANDROID_HOME" not in env and local_sdk.is_dir():
        env["ANDROID_HOME"] = str(local_sdk)
    gradle = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    run = subprocess.run(
        [str(gradle), "--no-daemon", "--console=plain", "-I", str(HERE / "pantallas.init.gradle"),
         "testDebugUnitTest", "--rerun", "--tests", "*Capturas", "--tests", "*HayPlanScreenTest"],
        cwd=ROOT, env=env, text=True, encoding="utf-8", errors="replace",
        stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if not any(OUT.glob("*.png")):
        print("\n".join(run.stdout.splitlines()[-40:]))
        sys.exit("No screen was rendered.")
    failed = report_tests()
    build_sheets()
    sys.exit(1 if failed else 0)


main()
