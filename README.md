# Ventory Pro

**Precision inventory for growing businesses.** An offline-first Android inventory, sales, purchase and profit tracker for shops, retailers, warehouses and individuals.

Developed by **Mehedi Ackerman** · [GitHub @mehedieh](https://github.com/mehedieh) · [www.mehedieh.cv](https://www.mehedieh.cv) · [Instagram @mehedhk](https://www.instagram.com/mehedhk)

---

## What it does

Everything below works **without internet**. Data lives in a local Room (SQLite) database on the phone.

| Area | Features |
|---|---|
| Dashboard | Stock value, total units, out-of-stock / low-stock counts, stacked **Stock Flow** chart, sales / purchases / expenses / estimated profit by period, receivables & payables, recent transactions |
| Products | Add/edit/delete (archive when history exists), images, categories, SKU (auto or custom, unique), barcode (unique, camera scan), units (pcs, kg, litre…), purchase & selling price, low-stock threshold, search, filter, sort |
| Stock | Add, remove, damaged, returned, stock count; every change writes an audit movement; low/out-of-stock notifications |
| Sales | Multi-item invoices, discount, tax %, payment method, paid / partial / unpaid, customers, partial returns (prorated refunds), cancellation with stock reconciliation, PDF invoice sharing |
| Purchases | Supplier, items, unit cost, additional costs (allocated into product cost), payments, returns, cancellation |
| Customers & suppliers | Profiles, history, outstanding balances, payments |
| Expenses | Categories, payment method, period summaries |
| Reports | Sales, purchases, expenses, profit & loss, inventory valuation, stock movement, low stock, product performance — today / week / month / year / custom range — export **CSV** and **PDF** |
| Backup | Versioned ZIP (database + images + settings + license) with SHA-256 manifest; save to any file location; **optional** Google Drive backup to the private app-data folder; validated, journalled restore with safety backup |
| Licensing | Free tier + Premium (lifetime activation codes or monthly/yearly), Ed25519-signed device-bound licenses verified offline |

### Accounting rules
* Money is stored as integer minor units (paisa), quantities as integer milli-units — no floating point.
* **Weighted-average cost**. Purchase additional costs are capitalised into the landed unit cost.
* **Profit & loss** = (gross sales − discounts − sales returns) − cost of goods sold − stock losses (damaged/removed, purchase-return shortfall) − expenses. Tax collected is excluded from revenue. Purchases are inventory, not expenses.

## Getting the APK

Every push to `main` runs **Actions → Android Build**:

1. Open the repository's **Actions** tab → latest *Android Build* run.
2. Download the **VentoryPro-x.y.z** artifact (zip) → it contains `VentoryPro-x.y.z.apk` (signed release, when signing secrets are set), a debug APK, and `build-info.txt` with SHA-256 checksums.
3. Push a tag like `v1.0.0` to publish a GitHub Release with the signed APK.

See **[BUILDING.md](BUILDING.md)** for signing setup and local builds.

## Documentation

* [BUILDING.md](BUILDING.md): CI, signing secrets, local builds, tests
* [LICENSING.md](LICENSING.md): free/premium model, activation codes, issuing licenses
* [BACKUP_AND_RESTORE.md](BACKUP_AND_RESTORE.md): backup format, restore safety, Google Drive setup
* [SECURITY.md](SECURITY.md): threat model and data handling
* [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): reference analysis, architecture, schema
* [CHANGELOG.md](CHANGELOG.md)

## Tech

Kotlin · Jetpack Compose (Material 3, custom design system) · Room · Coroutines/Flow · Hilt · DataStore · WorkManager · Coil · Tink (Ed25519) · ZXing · OkHttp (Drive REST) · Google Identity authorization API.

`minSdk 26` (Android 8.0) · `targetSdk 35`.

## Project layout

```
app/src/main/java/com/mehedieh/ventorypro/
  core/         money, quantity, dates, image storage
  data/db/      Room entities, DAOs, database
  data/repo/    transactional repositories (stock ledger, sales, purchases, reports)
  data/prefs/   DataStore settings
  domain/       costing, sale maths, profit & loss
  licensing/    offline license verification, Keystore storage, plan config
  backup/       backup format, restore journal, Google Drive service
  export/       report builder, CSV, PDF, invoices
  notify/       stock alerts, daily summary worker
  ui/           theme, components, navigation, screens
licensing/      developer licensing tools + public key (no secrets)
scripts/        generate_keys.py, sign_license.py
```

© Mehedi Ackerman. All rights reserved.
