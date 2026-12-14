#!/usr/bin/env python3
"""
Generate the Ed25519 license-signing key pair.

  private key -> licensing/private/license_signing_key.pem   (git-ignored, keep offline!)
  public key  -> licensing/license_public_key.txt            (committed, compiled into the APK)

Rotating the key invalidates every license token signed with the old key, so the
script refuses to overwrite an existing key unless --force is given.
"""
import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "licensing" / "tools"))
import ventory_license as vl  # noqa: E402
from cryptography.hazmat.primitives import serialization  # noqa: E402
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey  # noqa: E402


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--force", action="store_true", help="overwrite an existing key (invalidates old licenses)")
    args = ap.parse_args()

    if vl.PRIVATE_KEY_PATH.exists() and not args.force:
        sys.exit(f"{vl.PRIVATE_KEY_PATH} already exists. Use --force to rotate (old licenses stop verifying).")

    key = Ed25519PrivateKey.generate()
    vl.PRIVATE.mkdir(parents=True, exist_ok=True)
    vl.PRIVATE_KEY_PATH.write_bytes(key.private_bytes(
        serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption()))
    vl.PRIVATE_KEY_PATH.chmod(0o600)
    vl.PUBLIC_KEY_PATH.write_text(vl.public_key_b64(key) + "\n")
    print(f"Private key : {vl.PRIVATE_KEY_PATH}  (back it up offline, never commit)")
    print(f"Public key  : {vl.PUBLIC_KEY_PATH}  (commit this, then rebuild the app)")


if __name__ == "__main__":
    main()
