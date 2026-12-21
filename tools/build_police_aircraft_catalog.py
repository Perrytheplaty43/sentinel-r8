"""Builds app/src/main/assets/police_aircraft.csv.

Sources:
  1. sdr-enthusiasts/plane-alert-db (plane-alert-db.csv, ODbL 1.0): US rows in Category
     "Police Forces", plus the state/local LE operators filed under "Papers Please".
  2. FAA Releasable Aircraft Registry (MASTER.txt + ACFTREF.txt, US public domain): government
     registrants whose name says police / sheriff / highway or state patrol / public safety /
     trooper / law enforcement. Fills gaps plane-alert-db leaves (King County, Snohomish, OSP...).

usage: python -I build_police_aircraft_catalog.py <plane-alert-db.csv> <MASTER.txt> <ACFTREF.txt> <out.csv>

The app splits rows on commas (it also understands RFC 4180 quotes), so every field is
written plain: commas, quotes and line breaks are replaced by spaces.
"""
import csv
import re
import sys
from datetime import date

if len(sys.argv) != 5:
    sys.exit(__doc__)
pad_path, master_path, ref_path, out_path = sys.argv[1:5]

US_LO, US_HI = 0xA00001, 0xADF7C7
HEX6 = re.compile(r"^[0-9A-F]{6}$")


def us_hex(s):
    """'a3323a ' -> 'A3323A' when it is a 6-digit hex in the US block, else None."""
    h = (s or "").strip().upper()
    if not HEX6.match(h) or not (US_LO <= int(h, 16) <= US_HI):
        return None
    return h


def plain(s):
    """One CSV-safe field: no commas, quotes or line breaks, single spaces."""
    return re.sub(r"\s+", " ", re.sub(r'[,"\r\n]', " ", s or "")).strip()


LE_KW = re.compile(
    r"POLICE|SHERIFF|SHERRIF|HIGHWAY PATROL|STATE PATROL|PUBLIC SAFETY|TROOPER|LAW ENFORCEMENT|"
    r"STATE POLICE|AIR SUPPORT UNIT", re.I)
NOT_LE = re.compile(
    r"POLICE JURY|MOSQUITO|FIRE PREVENTION|FIRE AND RESCUE|POLICE SCIENCE|POLICE FACILITY|"
    r"PILOTS ASSOC|AERO SQUADRON|UNIVERSITY POLICE|COLLEGE POLICE|STATE UNIVERSITY", re.I)
PAD_EXTRA_OPERATORS = {
    "Texas Department of Public Safety", "Florida Highway Patrol", "Pinal County Sheriff's Office",
}
PAD_EXCLUDE_OPERATORS = {"US Department of the Interior", "Jet Rider LLC"}
DRONE_MFR = re.compile(
    r"DJI|SKYDIO|YUNEEC|AUTEL|AERYON|BRINC|LEADING EDGE|DRAGANFLY|WALKERA|LOCKHEED|PHYSICAL SCIENCES|"
    r"LEPTRON|AERIAL IMAGERY|PARROT|TELEDYNE|FLIR|INSTANTEYE|JETSON", re.I)

# FAA (manufacturer, model) -> ICAO type designator, for the common LE fleet.
ICAO_RULES = [
    (r"\b407", "B407"), (r"\b429", "B429"), (r"\b412", "B412"), (r"\b505", "B505"), (r"\b430", "B430"),
    (r"OH-?58|TH-57|\b206L|206-L", "B06"), (r"\b206[ABC]?\b", "B06"),
    (r"UH-1|HH-1|\b205|\b212", "UH1"),
    (r"AS ?350|H125", "AS50"), (r"AS ?355", "AS55"), (r"EC ?120", "EC20"), (r"EC ?130|H130", "EC30"),
    (r"EC ?135|H135", "EC35"), (r"EC ?145|H145|BK ?117 ?C-2|BK117 ?D|BK 117 D", "EC45"),
    (r"BK ?117", "BK17"), (r"AS ?332", "AS32"), (r"AW ?139", "A139"), (r"AW ?119", "A119"),
    (r"AW ?109|A109", "A109"), (r"UH-60|S-70", "H60"), (r"S-76", "S76"),
    (r"369|500N|OH-6|MH-6|\b500\b|\b530", "H500"), (r"600N", "MD60"), (r"900|902", "EXPL"),
    (r"R44", "R44"), (r"R66", "R66"), (r"R22", "R22"), (r"269C|300C", "H269"), (r"480B", "EN48"),
    (r"T?U?206|TU206", "C206"), (r"T?182|R182", "C182"), (r"172|T41", "C172"), (r"T?210", "C210"),
    (r"\b208B?\b", "C208"), (r"A?185", "C185"), (r"\b188", "C188"), (r"414", "C414"), (r"310", "C310"),
    (r"525B", "C25B"), (r"680A", "C68A"),
    (r"GA8", "GA8"), (r"KODIAK", "KODI"), (r"PC-12", "PC12"), (r"SR22", "SR22"),
    (r"PA-18", "PA18"), (r"PA-32", "PA32"), (r"PA-31", "PA31"), (r"B200|A200|C-12|200GT", "BE20"),
    (r"B300", "B350"), (r"C90|E-90|65-A90", "BE9L"), (r"G58", "BE58"), (r"TBM", "TBM7"),
    (r"DA 62", "DA62"), (r"P 68", "P68"), (r"35A", "LJ35"), (r"8GCBC", "BL8"), (r"A-1B", "HUSK"),
]
MFR_HINT = {"B407": "BELL", "B429": "BELL", "B412": "BELL", "B505": "BELL", "B430": "BELL", "B06": "BELL",
            "UH1": "BELL", "C206": "CESSNA|TEXTRON", "C182": "CESSNA|TEXTRON", "C172": "CESSNA|TEXTRON", "C210": "CESSNA|TEXTRON",
            "C208": "CESSNA|TEXTRON", "C185": "CESSNA|TEXTRON", "C188": "CESSNA", "C414": "CESSNA",
            "C310": "CESSNA", "C25B": "TEXTRON|CESSNA", "C68A": "TEXTRON|CESSNA",
            "H500": "MD |HUGHES|MCDONNELL", "R44": "ROBINSON", "R66": "ROBINSON", "R22": "ROBINSON"}


def icao_type(mfr, model):
    for pat, code in ICAO_RULES:
        if re.search(pat, model, re.I):
            hint = MFR_HINT.get(code)
            if hint and not re.search(hint, mfr, re.I):
                continue
            return code
    return re.sub(r"[^A-Z0-9 -]", "", model.upper()).strip()[:12]


ABBREV = [
    (r"\bSHERIFF'?S? (OFFICE|DEPARTMENT|DEPT|OFFFICE)\b", "Sheriff"), (r"\bSHERRIFS OFFICE\b", "Sheriff"),
    (r"\bPOLICE (DEPARTMENT|DEPT|DEP)\b", "Police"), (r"\bDEPARTMENT\b", "Dept"), (r"\bDEPT\b", "Dept"),
    (r"\bCOUNTY\b", "County"), (r"\bCO\b", "County"),
]
LOWER = {"of", "and", "the", "for"}
KEEP_UPPER = {"DPS", "NYPD", "LAPD", "DC", "NJ", "MN", "MO", "NC", "MI", "MD", "DNR", "LA", "JPA", "II"}


def title(s):
    out = []
    for i, w in enumerate(s.split()):
        if w.upper() in KEEP_UPPER:
            out.append(w.upper())
        elif i > 0 and w.lower() in LOWER:
            out.append(w.lower())
        else:
            out.append("-".join(x[:1].upper() + x[1:].lower() for x in w.split("-")))
    return " ".join(out)


STATES = {"AL": "Alabama", "AK": "Alaska", "AZ": "Arizona", "AR": "Arkansas", "CA": "California",
          "CO": "Colorado", "CT": "Connecticut", "DE": "Delaware", "DC": "DC", "FL": "Florida", "GA": "Georgia",
          "HI": "Hawaii", "ID": "Idaho", "IL": "Illinois", "IN": "Indiana", "IA": "Iowa", "KS": "Kansas",
          "KY": "Kentucky", "LA": "Louisiana", "ME": "Maine", "MD": "Maryland", "MA": "Massachusetts",
          "MI": "Michigan", "MN": "Minnesota", "MS": "Mississippi", "MO": "Missouri", "MT": "Montana",
          "NE": "Nebraska", "NV": "Nevada", "NH": "New Hampshire", "NJ": "New Jersey", "NM": "New Mexico",
          "NY": "New York", "NC": "North Carolina", "ND": "North Dakota", "OH": "Ohio", "OK": "Oklahoma",
          "OR": "Oregon", "PA": "Pennsylvania", "RI": "Rhode Island", "SC": "South Carolina",
          "SD": "South Dakota", "TN": "Tennessee", "TX": "Texas", "UT": "Utah", "VT": "Vermont",
          "VA": "Virginia", "WA": "Washington", "WV": "West Virginia", "WI": "Wisconsin", "WY": "Wyoming",
          "PR": "Puerto Rico"}
# Most specific agency wording first: "OHIO STATE HIGHWAY PATROL" beats "DEPARTMENT OF PUBLIC SAFETY".
SPECIFICITY = [r"HIGHWAY PATROL|STATE PATROL|STATE POLICE|TROOPER", r"SHERIFF|SHERRIF", r"POLICE",
               r"LAW ENFORCEMENT", r"PUBLIC SAFETY"]
UNIT_SUFFIX = re.compile(r"\s*[-/]?\s*\b(AVIATION|AIRCRAFT|AIR OPERATIONS?|HELICOPTER|FLIGHT|AERO)\b.*$|"
                         r"\s+(FIELD SUPP|ACFT SECTION|A/C)\b.*$", re.I)
PLACE_PART = re.compile(r"^(STATE|CITY|COUNTY|TOWN|VILLAGE|COMMONWEALTH) OF ([A-Z .'-]+)$", re.I)
SPECIAL = {"BOARD OF POLICE COMMISSIONERS": "Kansas City Police"}


def clean_operator(parts, state):
    """'STATE OF ALASKA | DEPARTMENT OF PUBLIC SAFETY' -> 'Alaska Dept of Public Safety'."""
    parts = [re.sub(r"^C/O\s+", "", p.strip(), flags=re.I) for p in parts if p.strip()]
    name = None
    for pat in SPECIFICITY:
        hit = [p for p in parts if re.search(pat, p, re.I)]
        if hit:
            name = hit[0]
            break
    name = (name or parts[0]).upper()
    if name in SPECIAL:
        return SPECIAL[name]
    name = re.sub(r"\s*(\bATTN\b|\bPOC\b|\(CSISS\)).*$", "", name)
    name = re.sub(r"^.*?(?:DEPT|DEPARTMENT) OF (?:PUBLIC )?SAFETY\s*/?\s*(?=\S+ STATE (HIGHWAY|POLICE))", "", name)
    name = UNIT_SUFFIX.sub("", name)
    name = re.sub(r"^.*\bTHROUGH (THE )?", "", name)
    name = re.sub(r"SHERR?IF+'?S?\b", "SHERIFFS", name)
    name = re.sub(r"\s+OFFICE OF( AIR.*)?$", "", name)
    name = re.sub(r"^SHERIFFS OFFICE ([A-Z ]+ COUNTY)\b.*$", r"\1 SHERIFFS OFFICE", name)
    name = re.sub(r"^COUNTY OF ([A-Z .'-]+?) (?=(C/O |OFFICE OF THE )?(SHERIFF|POLICE|DEPT|DEPARTMENT))", r"\1 COUNTY ", name)
    name = re.sub(r"\bC/O\s+", "", name)
    name = re.sub(r"^(CITY|STATE|COMMONWEALTH|TOWN|VILLAGE) OF ", "", name)
    name = re.sub(r"\bOFFICE OF THE SHERIFFS?\b", "SHERIFFS OFFICE", name)
    name = re.sub(r" OF THE STATE OF ([A-Z ]+)$", lambda m: "", name) if name.startswith("DEPARTMENT OF PUBLIC SAFETY OF THE STATE OF") else name
    if re.match(r"^(DEPARTMENT|DEPT|DIV|DIVISION|OFFICE|POLICE|SHERIFFS?|STATE POLICE|STATE PATROL)\b", name):
        place = None
        for p in parts:
            m = PLACE_PART.match(p)
            if m:
                place = re.sub(r" (CALIFORNIA|ALABAMA|UTAH)$", "", m.group(2).upper()) + (" COUNTY" if m.group(1).upper() == "COUNTY" else "")
                break
            m = re.match(r"^([A-Z ]+ COUNTY)\b", p.upper())
            if m:
                place = m.group(1)
                break
        place = place or STATES.get(state, "").upper()
        if place:
            name = place + " " + name
    name = re.sub(r"(DEPARTMENT|DEPT|OFFICE|DIVISION|DIV) OF STATE POLICE", "STATE POLICE", name)
    name = re.sub(r"[.,]", "", name)
    name = re.sub(r"\s+", " ", name).strip()
    for pat, rep in ABBREV:
        name = re.sub(pat, rep.upper(), name)
    return title(name).replace("Sheriffs", "Sheriff").replace("Sheriff's", "Sheriff")


rows = {}

# 1. plane-alert-db (utf-8-sig: a BOM would otherwise rename the first column to "\ufeff$ICAO")
with open(pad_path, encoding="utf-8-sig", newline="") as f:
    for r in csv.DictReader(f):
        hexs = us_hex(r.get("$ICAO"))
        if hexs is None:
            continue
        op = (r.get("$Operator") or "").strip()
        cat = (r.get("Category") or "").strip()
        if op in PAD_EXCLUDE_OPERATORS or NOT_LE.search(op):
            continue
        if cat != "Police Forces" and not (cat == "Papers Please" and op in PAD_EXTRA_OPERATORS):
            continue
        rows[hexs] = dict(hex=hexs, registration=(r.get("$Registration") or "").strip(),
                          type=((r.get("$ICAO Type") or "").strip() or (r.get("$Type") or "").strip())[:12],
                          operator=op, tag="plane-alert-db")
pad_count = len(rows)

# 2. FAA registry
with open(ref_path, encoding="utf-8-sig", errors="replace", newline="") as f:
    rd = csv.reader(f)
    next(rd)
    ref = {x[0].strip(): (x[1].strip(), x[2].strip(), x[3].strip()) for x in rd if len(x) >= 4}

faa_added = 0
with open(master_path, encoding="utf-8-sig", errors="replace", newline="") as f:
    rd = csv.reader(f)
    hdr = [h.strip() for h in next(rd)]
    ix = {h: i for i, h in enumerate(hdr)}
    need = max(ix[k] for k in ("TYPE REGISTRANT", "STATUS CODE", "NAME", "OTHER NAMES(1)", "OTHER NAMES(2)",
                               "MODE S CODE HEX", "MFR MDL CODE", "N-NUMBER", "STATE"))
    for row in rd:
        if len(row) <= need:
            continue  # truncated line
        if row[ix["TYPE REGISTRANT"]].strip() != "5" or row[ix["STATUS CODE"]].strip() != "V":
            continue
        parts = [row[ix[k]].strip() for k in ("NAME", "OTHER NAMES(1)", "OTHER NAMES(2)")]
        joined = " | ".join(p for p in parts if p)
        if not LE_KW.search(joined) or NOT_LE.search(joined):
            continue
        hexs = us_hex(row[ix["MODE S CODE HEX"]])
        if hexs is None or hexs in rows:
            continue
        mfr, model, acft = ref.get(row[ix["MFR MDL CODE"]].strip(), ("", "", ""))
        if acft not in ("4", "5", "6") or DRONE_MFR.search(mfr):
            continue
        rows[hexs] = dict(hex=hexs, registration="N" + row[ix["N-NUMBER"]].strip(),
                          type=icao_type(mfr, model), operator=clean_operator(parts, row[ix["STATE"]].strip()), tag="FAA registry")
        faa_added += 1

with open(out_path, "w", encoding="utf-8", newline="\n") as f:
    f.write("# Sentinel R8 bundled US law-enforcement aircraft catalog (built %s).\n" % date.today().isoformat())
    f.write("# Sources: sdr-enthusiasts/plane-alert-db (https://github.com/sdr-enthusiasts/plane-alert-db),\n")
    f.write("#   (C) SDR-Enthusiasts, Ramon F. Kolb (kx1t) and contributors, Open Database License (ODbL) 1.0;\n")
    f.write("#   rows tagged 'FAA registry' come from the FAA Releasable Aircraft Registry (US public domain).\n")
    f.write("# This extract is itself made available under the ODbL 1.0: http://opendatacommons.org/licenses/odbl/1.0/\n")
    f.write("# %d plane-alert-db rows + %d FAA registry rows.\n" % (pad_count, faa_added))
    w = csv.writer(f, lineterminator="\n")
    w.writerow(["hex", "registration", "type", "operator", "tag"])
    for k in sorted(rows):
        r = rows[k]
        w.writerow([r["hex"], plain(r["registration"]), plain(r["type"]), plain(r["operator"]), plain(r["tag"])])

print("plane-alert-db", pad_count, "faa", faa_added, "total", len(rows))
