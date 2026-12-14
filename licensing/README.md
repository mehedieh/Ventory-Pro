# licensing/

| File | Purpose | In git |
|---|---|---|
| `license_public_key.txt` | Ed25519 public key compiled into the app (`BuildConfig.LICENSE_PUBLIC_KEY`) | ✅ |
| `tools/ventory_license.py` | Shared library: code format, checksums, request parsing, token signing/verification, registry I/O | ✅ |
| `tools/generate_activation_codes.py` | Generates unique codes into the hashed registry + plaintext lists | ✅ |
| `private/license_signing_key.pem` | **Private** signing key | ❌ never |
| `private/registry.json` | Issuance registry: SHA-256 of each code, status, device, dates | ❌ never |
| `activation_codes.csv` / `.json` | Plaintext codes for you to distribute | ❌ never |

The 100 initial codes, registry and private key were generated once and delivered to the developer privately; they are not in this public repository. Place them in `licensing/private/` and `licensing/` on your own machine to use `scripts/sign_license.py`.

See [../LICENSING.md](../LICENSING.md) for the full workflow.
