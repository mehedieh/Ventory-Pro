"""
Ventory Pro licensing library (developer-side only — never shipped in the APK).

Formats
-------
Activation code : VENT-PRO-XXXX-XXXX-XXXX-XXXX
                  16 symbols from ALPHABET (no 0/O/1/I). The first 15 are random
                  (75 bits, from `secrets`), the 16th is a checksum so the app can
                  catch typos offline. The app cannot tell whether a code is genuine
                  or unused — only the developer registry can.
Activation req. : VPR1.<16-char code body>.<16-char device id>.<check>
                  Produced by the app, sent by the user to the developer.
License token   : VPL1.<base64url(payload JSON)>.<base64url(Ed25519 signature)>
                  Signature covers the ASCII bytes "VPL1.<payload b64>".
                  The app verifies it offline with the embedded public key.
"""
from __future__ import annotations

import base64
import csv
import datetime as dt
import hashlib
import json
import os
import secrets
import uuid
from pathlib import Path

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import (
    Ed25519PrivateKey,
    Ed25519PublicKey,
)

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"  # 32 symbols, no O/0/I/1
CODE_PREFIX = "VENT-PRO-"
REQUEST_PREFIX = "VPR1"
TOKEN_PREFIX = "VPL1"

ROOT = Path(__file__).resolve().parents[2]
LICENSING = ROOT / "licensing"
PRIVATE = LICENSING / "private"
PRIVATE_KEY_PATH = PRIVATE / "license_signing_key.pem"
PUBLIC_KEY_PATH = LICENSING / "license_public_key.txt"
REGISTRY_PATH = PRIVATE / "registry.json"
CODES_CSV = LICENSING / "activation_codes.csv"
CODES_JSON = LICENSING / "activation_codes.json"

PLANS = ("LIFETIME", "MONTHLY", "YEARLY")


# ---------------------------------------------------------------- helpers
def now_utc() -> dt.datetime:
    return dt.datetime.now(dt.timezone.utc).replace(microsecond=0)


def iso(t: dt.datetime | None) -> str:
    return t.isoformat().replace("+00:00", "Z") if t else ""


def b64u(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()


def b64u_dec(s: str) -> bytes:
    return base64.urlsafe_b64decode(s + "=" * (-len(s) % 4))


def check_symbol(body: str, domain: str) -> str:
    digest = hashlib.sha256(f"{domain}|{body}".encode()).digest()
    return ALPHABET[digest[0] % 32]


# ---------------------------------------------------------------- codes
def new_code() -> str:
    body = "".join(secrets.choice(ALPHABET) for _ in range(15))
    body += check_symbol(body, "VENT-PRO")
    return CODE_PREFIX + "-".join(body[i:i + 4] for i in range(0, 16, 4))


def normalize_code(raw: str) -> str:
    """Return canonical VENT-PRO-XXXX-XXXX-XXXX-XXXX or raise ValueError."""
    s = "".join(ch for ch in raw.upper() if ch.isalnum())
    if s.startswith("VENTPRO"):
        s = s[7:]
    if len(s) != 16 or any(ch not in ALPHABET for ch in s):
        raise ValueError("Activation code must be 16 symbols from the Ventory alphabet")
    if check_symbol(s[:15], "VENT-PRO") != s[15]:
        raise ValueError("Activation code checksum mismatch (typo?)")
    return CODE_PREFIX + "-".join(s[i:i + 4] for i in range(0, 16, 4))


def code_hash(code: str) -> str:
    return hashlib.sha256(normalize_code(code).encode()).hexdigest()


# ---------------------------------------------------------------- requests
def parse_request(req: str) -> tuple[str, str]:
    parts = req.strip().split(".")
    if len(parts) != 4 or parts[0] != REQUEST_PREFIX:
        raise ValueError("Not a Ventory Pro activation request (expected VPR1.….….…)")
    _, body, device, chk = parts
    code = normalize_code(body)
    if len(device) != 16 or any(c not in ALPHABET for c in device):
        raise ValueError("Malformed device id in request")
    if check_symbol(f"{body.replace('-', '')}.{device}", "VPR1") != chk:
        raise ValueError("Activation request checksum mismatch (incomplete copy?)")
    return code, device


# ---------------------------------------------------------------- keys
def load_private_key() -> Ed25519PrivateKey:
    path = Path(os.environ.get("VENTORY_SIGNING_KEY", PRIVATE_KEY_PATH))
    if not path.exists():
        raise SystemExit(f"Signing key not found at {path}. Run scripts/generate_keys.py first.")
    key = serialization.load_pem_private_key(path.read_bytes(), password=None)
    if not isinstance(key, Ed25519PrivateKey):
        raise SystemExit("Signing key is not an Ed25519 key")
    return key


def public_key_b64(key: Ed25519PrivateKey) -> str:
    raw = key.public_key().public_bytes(
        serialization.Encoding.Raw, serialization.PublicFormat.Raw
    )
    return base64.b64encode(raw).decode()


def load_public_key() -> Ed25519PublicKey:
    raw = base64.b64decode(PUBLIC_KEY_PATH.read_text().strip())
    return Ed25519PublicKey.from_public_bytes(raw)


# ---------------------------------------------------------------- tokens
def sign_token(key: Ed25519PrivateKey, payload: dict) -> str:
    body = b64u(json.dumps(payload, separators=(",", ":"), sort_keys=True).encode())
    signed = f"{TOKEN_PREFIX}.{body}"
    return f"{signed}.{b64u(key.sign(signed.encode()))}"


def verify_token(token: str, pub: Ed25519PublicKey | None = None) -> dict:
    pub = pub or load_public_key()
    parts = token.strip().split(".")
    if len(parts) != 3 or parts[0] != TOKEN_PREFIX:
        raise ValueError("Not a Ventory Pro license token")
    pub.verify(b64u_dec(parts[2]), f"{parts[0]}.{parts[1]}".encode())
    return json.loads(b64u_dec(parts[1]))


def make_payload(plan: str, device: str, key_id: str | None, days: int | None,
                 licensee: str | None) -> dict:
    if plan not in PLANS:
        raise ValueError(f"plan must be one of {PLANS}")
    issued = now_utc()
    exp = 0 if plan == "LIFETIME" else int((issued + dt.timedelta(days=days or 0)).timestamp())
    payload = {
        "v": 1,
        "lid": "L-" + uuid.uuid4().hex[:12].upper(),
        "plan": plan,
        "dev": device,
        "iat": int(issued.timestamp()),
        "exp": exp,
    }
    if key_id:
        payload["kid"] = key_id
    if licensee:
        payload["name"] = licensee[:60]
    return payload


# ---------------------------------------------------------------- registry
def load_registry() -> dict:
    if not REGISTRY_PATH.exists():
        raise SystemExit(f"Registry not found at {REGISTRY_PATH}. Generate codes first.")
    return json.loads(REGISTRY_PATH.read_text())


def save_registry(reg: dict) -> None:
    PRIVATE.mkdir(parents=True, exist_ok=True)
    tmp = REGISTRY_PATH.with_suffix(".tmp")
    tmp.write_text(json.dumps(reg, indent=2))
    tmp.replace(REGISTRY_PATH)  # atomic on the same filesystem


CSV_FIELDS = ["serial", "activation_code", "key_id", "license_type", "status",
              "created_at", "redeemed_at", "device_id", "license_id"]


def export_distribution_lists(reg: dict, plaintext_by_key: dict[str, str]) -> None:
    """Write the developer's plaintext distribution lists (git-ignored)."""
    rows = []
    for e in reg["codes"]:
        rows.append({
            "serial": e["serial"],
            "activation_code": plaintext_by_key.get(e["key_id"], ""),
            "key_id": e["key_id"],
            "license_type": e["license_type"],
            "status": e["status"],
            "created_at": e["created_at"],
            "redeemed_at": e.get("redeemed_at", ""),
            "device_id": e.get("device_id", ""),
            "license_id": e.get("license_id", ""),
        })
    with CODES_CSV.open("w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=CSV_FIELDS)
        w.writeheader()
        w.writerows(rows)
    CODES_JSON.write_text(json.dumps({"generated_at": iso(now_utc()), "codes": rows}, indent=2))


def read_plaintext_codes() -> dict[str, str]:
    if not CODES_CSV.exists():
        return {}
    with CODES_CSV.open() as f:
        return {r["key_id"]: r["activation_code"] for r in csv.DictReader(f)}
