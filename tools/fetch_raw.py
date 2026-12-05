"""Downloads every source tools/build_interactions.py reads into <raw_dir> (default tools/raw).

Usage:  python -I tools/fetch_raw.py [raw_dir] [parts]
        parts = comma list of ddinter,tripsit,cima,invima,rxnorm,openfda (default: all)

Files already present are kept, so an interrupted run can simply be started again.
openFDA labels (~1.9 GB zipped) are reduced on the fly to the few fields the builder uses
(raw_dir/openfda/labels_NN.jsonl, ~100 MB in total); the zips are not kept.
Peru's DIGEMID registry cannot be downloaded: copy the .xlsx DIGEMID delivered into raw_dir/digemid/.
"""
import io
import json
import os
import shutil
import ssl
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
RAW = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "raw")
ALL = ["ddinter", "tripsit", "cima", "invima", "rxnorm", "openfda"]
PARTS = sys.argv[2].split(",") if len(sys.argv) > 2 else ALL
UA = {"User-Agent": "dosis-data-builder/1.0"}


def get(url, tries=4):
    for i in range(tries):
        try:
            try:
                with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=300) as r:
                    return r.read()
            except (ssl.SSLError, urllib.error.URLError) as e:
                # Some networks (antivirus TLS inspection) and some servers (CIMA) send chains Python
                # does not trust; curl uses the operating system's certificate store instead.
                if not shutil.which("curl") or "CERTIFICATE" not in str(e).upper():
                    raise
                return subprocess.run(["curl", "-sSfL", "--max-time", "900", "-A", UA["User-Agent"], url],
                                      check=True, capture_output=True).stdout
        except Exception as e:
            print("retry", url, e, flush=True)
            time.sleep(3 * (i + 1))
    raise SystemExit("failed " + url)


def save(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path + ".tmp", "wb") as f:
        f.write(data)
    os.replace(path + ".tmp", path)


if "ddinter" in PARTS:
    for c in "ABDHLPRV":
        p = os.path.join(RAW, f"ddinter_downloads_code_{c}.csv")
        if not os.path.exists(p):
            save(p, get(f"https://ddinter2.scbdd.com/static/media/download/ddinter_downloads_code_{c}.csv"))
    print("ddinter ok", flush=True)

if "tripsit" in PARTS:
    save(os.path.join(RAW, "combos.json"), get("https://raw.githubusercontent.com/TripSit/drugs/main/combos.json"))
    print("tripsit ok", flush=True)

if "cima" in PARTS:
    for kind, url, sub in (
        ("atc", "https://cima.aemps.es/cima/rest/maestras?maestra=7&codigo=A&pagina={}", "atc_{}.json"),
        ("products", "https://cima.aemps.es/cima/rest/medicamentos?pagina={}", os.path.join("products", "p_{}.json")),
    ):
        page = 1
        while True:
            p = os.path.join(RAW, "cima", sub.format(page))
            if not os.path.exists(p):
                d = get(url.format(page))
                if not json.loads(d).get("resultados"):
                    break
                save(p, d)
            page += 1
        print(f"cima {kind} ok ({page - 1} pages)", flush=True)

if "invima" in PARTS:
    for ds in ("i7cb-raxc", "vgr4-gemg", "vwwf-4ftk", "spzp-dfuc"):
        off = 0
        while True:
            p = os.path.join(RAW, "invima", f"{ds}_{off}.json")
            if not os.path.exists(p):
                q = urllib.parse.urlencode({"$select": "producto,principioactivo,atc",
                                            "$group": "producto,principioactivo,atc",
                                            "$limit": 50000, "$offset": off})
                d = get(f"https://www.datos.gov.co/resource/{ds}.json?{q}")
                if not json.loads(d):
                    break
                save(p, d)
            off += 50000
    print("invima ok", flush=True)

if "rxnorm" in PARTS:
    z = zipfile.ZipFile(io.BytesIO(get("https://download.nlm.nih.gov/rxnorm/RxNorm_full_prescribe_current.zip")))
    for n in z.namelist():
        if n.endswith(("RXNCONSO.RRF", "RXNREL.RRF")):
            save(os.path.join(RAW, "rxnorm", os.path.basename(n)), z.read(n))
    print("rxnorm ok", flush=True)

if "openfda" in PARTS:
    parts = json.loads(get("https://api.fda.gov/download.json"))["results"]["drug"]["label"]["partitions"]
    out_dir = os.path.join(RAW, "openfda")
    os.makedirs(out_dir, exist_ok=True)
    for i, part in enumerate(parts, 1):
        out = os.path.join(out_dir, f"labels_{i:02d}.jsonl")
        if os.path.exists(out):
            continue
        z = zipfile.ZipFile(io.BytesIO(get(part["file"])))
        with open(out + ".tmp", "w", encoding="utf-8") as f:
            for r in json.loads(z.read(z.namelist()[0]))["results"]:
                di = r.get("drug_interactions") or r.get("drug_interactions_table")
                if not di:
                    continue
                o = r.get("openfda") or {}
                f.write(json.dumps({"generic": o.get("generic_name") or [], "di": di,
                                    "ci": r.get("contraindications") or []}, ensure_ascii=False) + "\n")
        os.replace(out + ".tmp", out)
        print(f"openfda {i}/{len(parts)}", flush=True)
    print("openfda ok", flush=True)
