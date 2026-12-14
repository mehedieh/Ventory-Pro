#!/usr/bin/env python3
"""
Ventory Pro license issuance tool (developer machine only).

  redeem  REQUEST [--name NAME] [--transfer]
          Redeem an activation request (VPR1....) sent by a customer. Marks the
          code REDEEMED in the registry, binds it to the device, prints a
          permanent license key (VPL1....) to send back.
          Re-running for the same code + device re-issues a key (reinstall).
          --transfer moves an already-redeemed code to a new device.

  issue   --device ID --plan MONTHLY|YEARLY [--days N] [--name NAME]
          Issue a time-limited subscription license after payment.

  verify  TOKEN          Check a license key's signature and print its payload.
  status  CODE|KEY_ID    Show a code's registry entry.
  export                 Rewrite activation_codes.csv/json from the registry.
"""
import argparse
import datetime as dt
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "licensing" / "tools"))
import ventory_license as vl  # noqa: E402

PLAN_DAYS = {"MONTHLY": 31, "YEARLY": 366}


def find_entry(reg: dict, code_or_id: str) -> dict:
    for e in reg["codes"]:
        if e["key_id"] == code_or_id.upper():
            return e
    h = vl.code_hash(code_or_id)
    for e in reg["codes"]:
        if e["code_hash"] == h:
            return e
    raise SystemExit("Code not found in registry — it was never issued.")


def cmd_redeem(a) -> None:
    code, device = vl.parse_request(a.request)
    reg = vl.load_registry()
    e = find_entry(reg, code)
    if e["status"] == "REVOKED":
        sys.exit(f"{e['key_id']} is REVOKED.")
    if e["status"] == "REDEEMED" and e["device_id"] != device and not a.transfer:
        sys.exit(f"{e['key_id']} was already redeemed on device {e['device_id']} at {e['redeemed_at']}.\n"
                 "Use --transfer only if you have confirmed the customer replaced their phone.")
    key = vl.load_private_key()
    payload = vl.make_payload("LIFETIME", device, e["key_id"], None, a.name)
    token = vl.sign_token(key, payload)
    if e["status"] == "UNUSED" or e["device_id"] != device:
        e["previous_devices"] = e.get("previous_devices", []) + ([e["device_id"]] if e["device_id"] else [])
        e["status"] = "REDEEMED"
        e["redeemed_at"] = vl.iso(vl.now_utc())
        e["device_id"] = device
    e["license_id"] = payload["lid"]
    vl.save_registry(reg)
    vl.export_distribution_lists(reg, vl.read_plaintext_codes())
    print(f"{e['key_id']} -> device {device} (LIFETIME)\n")
    print(token)


def cmd_issue(a) -> None:
    if len(a.device) != 16 or any(c not in vl.ALPHABET for c in a.device.upper()):
        sys.exit("Device id must be the 16-symbol id shown on the customer's Activation screen")
    days = a.days or PLAN_DAYS[a.plan]
    key = vl.load_private_key()
    payload = vl.make_payload(a.plan, a.device.upper(), None, days, a.name)
    token = vl.sign_token(key, payload)
    reg = vl.load_registry()
    reg.setdefault("subscriptions", []).append({
        "license_id": payload["lid"], "plan": a.plan, "device_id": payload["dev"],
        "issued_at": vl.iso(vl.now_utc()),
        "expires_at": vl.iso(dt.datetime.fromtimestamp(payload["exp"], dt.timezone.utc)),
        "name": a.name or "",
    })
    vl.save_registry(reg)
    print(f"{a.plan} for {days} days -> device {payload['dev']}\n")
    print(token)


def cmd_verify(a) -> None:
    try:
        p = vl.verify_token(a.token)
    except Exception as ex:  # noqa: BLE001
        sys.exit(f"INVALID: {ex}")
    print("VALID signature")
    for k, v in p.items():
        if k in ("iat", "exp") and v:
            v = f"{v} ({dt.datetime.fromtimestamp(v, dt.timezone.utc).isoformat()})"
        print(f"  {k}: {v}")


def cmd_status(a) -> None:
    e = find_entry(vl.load_registry(), a.code)
    for k, v in e.items():
        print(f"  {k}: {v}")


def cmd_export(_a) -> None:
    vl.export_distribution_lists(vl.load_registry(), vl.read_plaintext_codes())
    print(f"Wrote {vl.CODES_CSV} and {vl.CODES_JSON}")


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    r = sub.add_parser("redeem"); r.add_argument("request"); r.add_argument("--name"); r.add_argument("--transfer", action="store_true")
    i = sub.add_parser("issue"); i.add_argument("--device", required=True); i.add_argument("--plan", choices=["MONTHLY", "YEARLY"], required=True); i.add_argument("--days", type=int); i.add_argument("--name")
    v = sub.add_parser("verify"); v.add_argument("token")
    s = sub.add_parser("status"); s.add_argument("code")
    sub.add_parser("export")
    a = ap.parse_args()
    {"redeem": cmd_redeem, "issue": cmd_issue, "verify": cmd_verify, "status": cmd_status, "export": cmd_export}[a.cmd](a)


if __name__ == "__main__":
    main()
