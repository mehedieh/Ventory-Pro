# Licensing: Free, Premium and Activation Codes

## Plans

Configured in `app/src/main/assets/plans.json`. Edit prices, the free product limit, free features and grace period there, without code changes.

| | Free | Premium |
|---|---|---|
| Products | up to `freeMaxProducts` (default 50) | unlimited |
| Inventory, stock, sales, purchases, customers, suppliers, expenses, invoices | ✓ | ✓ |
| Local backup & restore | ✓ | ✓ |
| Reports: sales, inventory valuation, low stock | ✓ | ✓ |
| Reports: P&L, purchases, expenses, stock movement, product performance | – | ✓ |
| Custom date ranges | – | ✓ |
| CSV export | ✓ (listed in `freeFeatures`) | ✓ |
| PDF report export | – | ✓ |
| Google Drive backup | – | ✓ |

Data is **never** locked: if Premium ends, everything stays readable and editable; only premium features pause.

## How licenses work

```
Developer machine                                         Customer phone (offline)
─────────────────                                         ─────────────────────────
private key (Ed25519)                                     public key (compiled into APK)
registry.json (SHA-256 of codes, status, device)          
                                                          1. enters VENT-PRO-XXXX-XXXX-XXXX-XXXX
                                                          2. app shows activation request
      ◄──────── VPR1.<code>.<deviceId>.<check> ─────────  3. "Send to developer"
4. sign_license.py redeem <request>
   - checks code hash in registry
   - refuses if already used on another device
   - marks REDEEMED + binds device
   - prints license key
      ───────── VPL1.<payload>.<signature> ──────────►    5. pastes key (or opens ventorypro://activate?license=…)
                                                          6. verifies signature + device → Premium
                                                          7. stores key encrypted (Android Keystore AES-GCM)
```

* **License key payload**: `{v, lid, plan, dev, iat, exp, kid?, name?}`, signed with Ed25519. The app checks the signature, the device ID and the plan on **every launch, offline**. Premium state is never a stored boolean; it is derived from a valid signature.
* **Device ID**: 16 symbols derived from Android's `ANDROID_ID`. It is stable across reinstalls of the *same signed app* and changes after a factory reset or if the app is signed with a different key.
* **Reinstall**: the same license key still works (same device ID). The key is also included in backups and restored automatically if it is valid for the device.
* **New phone**: run `sign_license.py redeem <new request> --transfer` after confirming with the customer.
* **Subscriptions** (`MONTHLY`, `YEARLY`): license keys with an expiry (`exp`). After expiry there is a grace period (`subscriptionGraceDays`). The app keeps a Keystore-protected time watermark so winding the clock back doesn't extend a subscription. Renewal means issuing a new key after payment.

### Why there is a developer step

One-time codes cannot be made truly single-use without a party that remembers which codes were used. Ventory Pro has no server, so **you** are that party: the registry on your machine records redemptions, and only your private key can produce a license key the app accepts. A leaked plaintext code is only a risk until it is redeemed, and a redeemed code cannot be redeemed on another device without `--transfer`.

If you later want instant self-service activation, deploy a small HTTPS endpoint that performs exactly what `sign_license.py redeem` does (hash lookup, mark redeemed, sign) and point the app at it. The token format and verification do not change.

### Limitations (be aware)
* A determined attacker who modifies and re-signs the APK can remove any client-side check; that is true of every offline app. Release builds are minified with R8 to raise the effort. The goal is to stop casual sharing and tampering, not reverse engineering.
* `ANDROID_ID` resets on factory reset, so re-issue with `--transfer`.
* Subscription expiry relies on the device clock (with rollback protection), not a server.
* Google Play Billing is not used (the app is distributed as an APK). If you publish on Play, add a `BillingClient` that, on a verified purchase, obtains a signed license key from your backend.

## Admin page (recommended)

The `admin/` folder is a private web page (Vercel + Supabase) that does everything below from your phone: give codes, redeem `VPR1` requests, issue subscriptions, verify keys. See [admin/README.md](admin/README.md). Once you use it, Supabase is the source of truth for redemptions.

## Developer tools (command line)

Requires Python 3.9+ and `pip install cryptography`.

```bash
# one-time: create signing key (private key → licensing/private/, public key → licensing/license_public_key.txt)
python3 scripts/generate_keys.py

# generate codes (first time: 100). Never regenerate issued codes; use --append for more.
python3 licensing/tools/generate_activation_codes.py --count 100
python3 licensing/tools/generate_activation_codes.py --count 50 --append

# customer sends an activation request → issue a permanent license
python3 scripts/sign_license.py redeem "VPR1.ABCD-EFGH-JKLM-NPQR.7K3M9QX2T4WZ8H5R.K" --name "Rahman Electronics"

# subscriptions
python3 scripts/sign_license.py issue --device 7K3M9QX2T4WZ8H5R --plan MONTHLY
python3 scripts/sign_license.py issue --device 7K3M9QX2T4WZ8H5R --plan YEARLY --days 366

python3 scripts/sign_license.py verify "VPL1...."
python3 scripts/sign_license.py status VPK-0001        # or the code itself
python3 scripts/sign_license.py export                 # rewrite CSV/JSON from registry
```

Send the customer the printed `VPL1…` key, or the link `ventorypro://activate?license=VPL1…` (tapping it on the phone opens the app and activates).

## Files and what must stay private

| Path | Committed? | Contents |
|---|---|---|
| `licensing/license_public_key.txt` | **yes** | Ed25519 public key, compiled into the APK |
| `licensing/tools/*.py`, `scripts/*.py` | yes | tooling |
| `licensing/private/license_signing_key.pem` | **NO** (git-ignored) | private signing key |
| `licensing/private/registry.json` | **NO** | hashed issuance registry with redemption status |
| `licensing/activation_codes.csv / .json` | **NO** | plaintext codes for distribution |

**Back up `licensing/private/` offline** (password manager, encrypted USB). If you lose the private key you cannot issue new licenses for existing APKs. If it leaks, anyone can mint licenses: rotate with `generate_keys.py --force`, commit the new public key, release a new APK, and re-issue licenses to existing customers.

Key rotation invalidates every previously issued license for apps built with the new key.
