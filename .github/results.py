"""Prints each phone test with its result. Fails if fewer ran than expected, so that an empty run can't look like a pass."""
import glob, sys
import xml.etree.ElementTree as ET

EXPECTED = 8
ran = bad = 0
for path in glob.glob("probe/build/outputs/androidTest-results/**/*.xml", recursive=True):
    for case in ET.parse(path).getroot().iter("testcase"):
        kinds = {child.tag for child in case}
        result = "FAILED" if kinds & {"failure", "error"} else "skipped" if "skipped" in kinds else "ok"
        ran += result != "skipped"
        bad += result == "FAILED"
        print(f"{result:8}{case.get('name')} ({case.get('time')} s)")
print(f"{ran} ran, {bad} failed")
sys.exit(ran < EXPECTED or bad > 0)
