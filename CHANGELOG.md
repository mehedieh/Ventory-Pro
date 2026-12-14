# Changelog

## 1.1.0
### Fixed
- The app no longer closes when you open an invoice or purchase that has a payment, or right after saving a new sale. Item and payment rows shared the same list keys.
- The customer "Call" button no longer crashes on devices without a phone app.

### Added
- POS receipt printing: Print button on every invoice with POS receipt (58 mm or 80 mm thermal paper), A4 invoice, or Share POS receipt for printer apps such as RawBT. Preferences → Receipt printing sets paper width, footer message and optional auto-print after each sale.
- Add Product: the top card is split into Product Image (Camera or Files) and Barcode (Scan), side by side.
- WhatsApp contact on the Premium screen (01799-453540): "Contact on WhatsApp" opens a chat with the plan and Device ID filled in, and "Send on WhatsApp" sends the activation request directly.
- Crash report: if the app ever closes unexpectedly, the next launch offers to send the error report to the developer. Nothing is sent automatically, and it contains no business data.
- Automatic releases: every version tag builds a signed APK, checks its signature and publishes it on GitHub Releases.

### Changed
- Correct singular wording ("1 invoice", "1 product").

## 1.0.0 (initial release)
### Added
- Offline inventory: products with images, categories, SKU/barcode (unique), units, prices, low-stock thresholds, search/filter/sort, barcode scanning.
- Stock ledger with full audit trail: opening, purchase, sale, returns, cancellations, add/remove/damaged/returned/count adjustments.
- Sales with discount, tax, payments (paid/partial/unpaid), customer linking, prorated returns and refunds, cancellation, PDF invoices.
- Purchases with landed-cost allocation, supplier linking, payments, returns, cancellation.
- Customers & suppliers with balances and history; expenses with categories.
- Dashboard (stat cards, stacked stock-flow chart, period performance, dues, recent activity) matching the reference design.
- Reports: sales, purchases, expenses, P&L (weighted-average COGS), inventory valuation, stock movement, low stock, product performance; CSV & PDF export.
- Versioned ZIP backup with manifest/checksums, journalled restore with safety backup, optional Google Drive (appDataFolder) backup.
- Free/Premium plans, Ed25519 device-bound activation and subscription licenses, 100 initial activation codes, developer tooling.
- Settings: business profile, currency (BDT default), date format, theme, inventory rules, notifications, about, privacy, terms.
- GitHub Actions: tests, debug + signed release APKs, artifacts, tagged releases.
