# Changelog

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
