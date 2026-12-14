#!/usr/bin/env python3
"""
Generate one-time permanent (LIFETIME) activation codes.

Writes
  licensing/private/registry.json     hashed issuance registry (git-ignored)
  licensing/activation_codes.csv      plaintext distribution list (git-ignored)
  licensing/activation_codes.json     same, JSON (git-ignored)

Use --append to add more codes to an existing registry.
"""
import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import ventory_license as vl  # noqa: E402


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--count", type=int, default=100)
    ap.add_argument("--append", action="store_true", help="add to existing registry")
    args = ap.parse_args()
    if args.count < 1 or args.count > 10000:
        sys.exit("--count must be between 1 and 10000")

    if vl.REGISTRY_PATH.exists():
        if not args.append:
            sys.exit(f"{vl.REGISTRY_PATH} exists. Use --append to add codes; never regenerate issued codes.")
        reg = vl.load_registry()
    else:
        reg = {"format": "ventory-activation-registry", "version": 1,
               "created_at": vl.iso(vl.now_utc()), "codes": [], "subscriptions": []}

    plaintext = vl.read_plaintext_codes()
    hashes = {e["code_hash"] for e in reg["codes"]}
    start = len(reg["codes"])
    created = vl.iso(vl.now_utc())
    added = 0
    while added < args.count:
        code = vl.new_code()
        h = vl.code_hash(code)
        if h in hashes:  # astronomically unlikely, but uniqueness is guaranteed
            continue
        hashes.add(h)
        serial = start + added + 1
        key_id = f"VPK-{serial:04d}"
        reg["codes"].append({
            "serial": serial, "key_id": key_id, "code_hash": h, "code_hint": code[-4:],
            "license_type": "LIFETIME", "status": "UNUSED", "created_at": created,
            "redeemed_at": "", "device_id": "", "license_id": "",
        })
        plaintext[key_id] = code
        added += 1

    vl.save_registry(reg)
    vl.export_distribution_lists(reg, plaintext)
    print(f"Generated {added} codes (total {len(reg['codes'])}).")
    print(f"Registry : {vl.REGISTRY_PATH}")
    print(f"CSV/JSON : {vl.CODES_CSV}, {vl.CODES_JSON}")


if __name__ == "__main__":
    main()
