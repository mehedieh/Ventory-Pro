# Architecture & Reference Analysis

## 1. Reference analysis (UI video + still)

**Screens observed**
1. **Onboarding**: huge condensed uppercase headline "PRECISION / INVENTORY (lavender) / FOR / GROWING / BUSINESSES", grey body copy, full-width lavender "Explore Inventory" button.
2. **Dashboard**: avatar + "☀ GOOD MORNING! ^-^" + name 👋, white "Chat" pill, bell with red badge. 2×2 stat cards (Total Stock Value: lavender fill, white icon circle; Total Stock: green icon; Out of Stock: red; Low Stock: yellow), each with "Weekly ⌄" chip and ↗ arrow. **Stock Flow** card: "+18% Rise in Total Inventory Units", "Last 7 days ⌄", stacked pastel bars (lavender/mint/yellow/pink) with translucent bands between bars and % labels above, weekday labels.
3. **Inventory**: "Inventory" title + white "Add Product" pill; search circle + chips *Total Stock* (selected, lavender tint) / *Out of Stock* / *Low Stock*; cards with square image, name, "SKU: …", "8 in Stock | ↓12%" and status pill (Low=amber, In=green, Out=red); pressed card turns solid lavender with white text.
4. **Add Product**: back circle, centred title, pencil; "Upload Product Image" card with "Choose File" button; fields Product Name, Category | SKU, Quantity [0] + green *Add Stock* / red *Remove Stock*, Supplier Name, Selling Price; lavender "Save Product".
5. **Product Details**: large image, name + rating, SKU line, key/value rows (Quantity, Category, Selling Price, Purchase Price), outline *Add Stock* + solid red *Remove Stock*.
6. **Bottom navigation**: Home, Inventory, Analytics, Settings; selected icon in a lavender rounded square.

**Design tokens adopted**: background `#F3F3F6`, cards white radius 22dp, fields white radius 12dp without borders, primary lavender `#A594F2` (deep `#7C6BE0`, soft `#E7E1FD`), status green `#2DAF68`, amber `#E9A10F`, red `#E5194A`, chart pastels pink `#F5A3B7` / yellow `#FCE3A6` / mint `#CFE2DE`. Type: Plus Jakarta Sans (UI) and Bebas Neue (display). Dark theme mirrors the palette.

**Deliberate deviations (truthfulness over decoration)**
* "Chat" pill → **Sell** (no chat feature exists in an offline app). Bell → stock alerts.
* Rating star on product details → stock status pill (inventory has no ratings).
* "Weekly" chips on snapshot cards (stock value, counts) were omitted because those values have no period; the period selector drives the Performance section instead.
* Stock Flow series = Purchased / Sold / Returned / Adjusted units per day; % labels = share of the busiest day.

Only the UI video was provided (no separate functionality video); workflows follow the written specification.

## 2. Layers

```
UI (Compose screens) ──► ViewModels (Hilt, StateFlow, BaseViewModel error→snackbar)
        │
        ▼
Repositories ── ProductRepository · SalesRepository · PurchaseRepository · PartyRepository
        │        ExpenseRepository · ReportRepository        (all multi-step writes in db.withTransaction)
        ▼
StockLedger ── the only code that changes quantities; writes product + StockMovement atomically
        ▼
Room (SQLite, WAL) ── entities, DAOs with indexed SQL aggregates
Domain (pure Kotlin) ── Costing (weighted average, landed cost), SaleMath, ProfitAndLoss
Cross-cutting ── SettingsRepository (DataStore), LicenseManager (FeaturePolicy), StockNotifier (StockAlertSink),
                 BackupManager/RestoreJournal/DriveBackupService, ReportBuilder/ExportService
```

## 3. Schema (v1)

| Table | Key columns | Notes |
|---|---|---|
| categories | name UNIQUE | |
| suppliers / customers | name, phone, email, address | FK targets SET NULL on delete; documents snapshot names |
| products | sku UNIQUE, barcode UNIQUE, categoryId, supplierId, unit, purchasePrice, sellingPrice, **avgCost**, **qtyMilli**, minStockMilli, imagePath, archived | archived instead of deleted when history exists |
| stock_movements | productId, type, qtyMilli (signed), unitCost, balanceAfterMilli, refType/refId, note, createdAt | audit trail |
| sales | invoiceNo UNIQUE, customerId, date, subtotal, discount, taxRateBp, tax, total, paid, paymentMethod, **cogs**, returnedAmount, status | |
| sale_items | saleId CASCADE, productId, qtyMilli, unitPrice, **unitCost**, lineTotal, returnedQtyMilli | |
| purchases | refNo UNIQUE, supplierId, subtotal, extraCost, total, paid, returnedAmount, status | |
| purchase_items | purchaseId CASCADE, unitCost, **landedUnitCost**, returnedQtyMilli | |
| returns | kind (SALE/PURCHASE), refId, itemId, qtyMilli, amount, revenueAmount, cost, date | drives P&L |
| payments | partyType, partyId, refType, refId, amount (negative = refund), method, date | |
| expense_categories / expenses | amount, description, date, paymentMethod | |

Money = Long minor units; quantity = Long milli-units; rates = basis points.

## 4. Business rules
* Weighted-average cost on every receipt (purchase, sale return/cancel, add stock); negative on-hand carries no cost basis.
* Sale: stock checked unless negative stock is allowed; COGS = Σ qty × avgCost at sale time.
* Sale return: credit prorated for invoice discount and tax; overpayment refunded automatically; goods return at their original cost.
* Purchase return: goods leave at average cost; supplier credit at invoice price; difference is a stock loss/gain.
* Cancellation reverses remaining (unreturned) quantities and records refunds.
* P&L: see README "Accounting rules".

## 5. Navigation
Bottom tabs: Home · Inventory · Analytics · Settings. Sub-routes: product, product edit, sales/sale/new sale, purchases/purchase/new purchase, customers/suppliers (list, detail, edit), expenses, stock history, stock alerts, categories, reports, backup, premium, business, preferences, about, legal. Deep links: `ventorypro://activate?license=…`; notifications open the product or stock alerts.
