"""Print failing JUnit test cases as Markdown list items (used in the CI failure summary)."""
import sys
import xml.etree.ElementTree as ET

for path in sys.argv[1:]:
    try:
        root = ET.parse(path).getroot()
    except ET.ParseError:
        continue
    for case in root.iter("testcase"):
        failure = case.find("failure")
        if failure is None:
            continue
        message = (failure.get("message") or "").strip().splitlines()
        first = message[0][:200] if message else ""
        print("- `%s.%s`: %s" % (case.get("classname"), case.get("name"), first))
