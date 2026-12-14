package com.mehedieh.ventorypro.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun get(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): CategoryEntity?

    @Insert suspend fun insert(c: CategoryEntity): Long
    @Update suspend fun update(c: CategoryEntity)
    @Delete suspend fun delete(c: CategoryEntity)
}

@Dao
interface ProductDao {
    /**
     * filter: 0 all, 1 out of stock, 2 low stock, 3 in stock
     * sort: 0 name, 1 qty asc, 2 qty desc, 3 newest, 4 stock value desc, 5 price desc
     */
    @Query(
        """
        SELECT p.id, p.name, p.sku, p.barcode, p.unit, p.qtyMilli, p.minStockMilli, p.sellingPrice,
               p.avgCost, p.imagePath, c.name AS categoryName,
               COALESCE((SELECT SUM(m.qtyMilli) FROM stock_movements m
                         WHERE m.productId = p.id AND m.createdAt >= :since), 0) AS recentDeltaMilli
        FROM products p LEFT JOIN categories c ON c.id = p.categoryId
        WHERE p.archived = 0
          AND (:query = '' OR p.name LIKE '%' || :query || '%' OR p.sku LIKE '%' || :query || '%'
               OR p.barcode LIKE '%' || :query || '%' OR c.name LIKE '%' || :query || '%')
          AND (:categoryId IS NULL OR p.categoryId = :categoryId)
          AND (:filter = 0
               OR (:filter = 1 AND p.qtyMilli <= 0)
               OR (:filter = 2 AND p.qtyMilli > 0 AND p.qtyMilli <= p.minStockMilli)
               OR (:filter = 3 AND p.qtyMilli > p.minStockMilli))
        ORDER BY
          CASE WHEN :sort = 0 THEN p.name END COLLATE NOCASE ASC,
          CASE WHEN :sort = 1 THEN p.qtyMilli END ASC,
          CASE WHEN :sort = 2 THEN p.qtyMilli END DESC,
          CASE WHEN :sort = 3 THEN p.createdAt END DESC,
          CASE WHEN :sort = 4 THEN p.qtyMilli * p.avgCost END DESC,
          CASE WHEN :sort = 5 THEN p.sellingPrice END DESC,
          p.id DESC
        """
    )
    fun observeList(query: String, filter: Int, sort: Int, categoryId: Long?, since: Long): Flow<List<ProductListItem>>

    @Query("SELECT * FROM products WHERE id = :id")
    fun observe(id: Long): Flow<ProductEntity?>

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun get(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE archived = 0 ORDER BY name COLLATE NOCASE")
    suspend fun allActive(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE archived = 0 ORDER BY name COLLATE NOCASE")
    fun observeActive(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE sku = :sku COLLATE NOCASE LIMIT 1")
    suspend fun findBySku(sku: String): ProductEntity?

    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    suspend fun findByBarcode(barcode: String): ProductEntity?

    @Query("SELECT COUNT(*) FROM products WHERE archived = 0")
    suspend fun activeCount(): Int

    @Query("SELECT COUNT(*) FROM products WHERE archived = 0")
    fun observeActiveCount(): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) AS productCount,
               COALESCE(SUM(CASE WHEN qtyMilli > 0 THEN qtyMilli ELSE 0 END), 0) AS totalQtyMilli,
               COALESCE(SUM(CASE WHEN qtyMilli > 0 THEN qtyMilli * avgCost ELSE 0 END), 0) / 1000 AS stockValue,
               COALESCE(SUM(CASE WHEN qtyMilli > 0 THEN qtyMilli * sellingPrice ELSE 0 END), 0) / 1000 AS retailValue,
               COALESCE(SUM(CASE WHEN qtyMilli <= 0 THEN 1 ELSE 0 END), 0) AS outCount,
               COALESCE(SUM(CASE WHEN qtyMilli > 0 AND qtyMilli <= minStockMilli THEN 1 ELSE 0 END), 0) AS lowCount
        FROM products WHERE archived = 0
        """
    )
    fun observeTotals(): Flow<InventoryTotals>

    @Query("SELECT * FROM products WHERE archived = 0 AND qtyMilli <= minStockMilli ORDER BY qtyMilli ASC")
    fun observeAttention(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE archived = 0 AND qtyMilli <= minStockMilli ORDER BY qtyMilli ASC")
    suspend fun attention(): List<ProductEntity>

    @Query("SELECT MAX(id) FROM products")
    suspend fun maxId(): Long?

    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(p: ProductEntity): Long
    @Update suspend fun update(p: ProductEntity)
    @Query("DELETE FROM products WHERE id = :id") suspend fun deleteById(id: Long)
}

@Dao
interface MovementDao {
    @Insert suspend fun insert(m: StockMovementEntity): Long

    @Query("SELECT COUNT(*) FROM stock_movements WHERE productId = :productId AND type != 'OPENING'")
    suspend fun nonOpeningCount(productId: Long): Int

    @Query("DELETE FROM stock_movements WHERE productId = :productId")
    suspend fun deleteForProduct(productId: Long)

    @Query(
        """
        SELECT m.id, m.productId, p.name AS productName, p.unit, m.type, m.qtyMilli, m.unitCost,
               m.balanceAfterMilli, m.refType, m.refId, m.note, m.createdAt
        FROM stock_movements m JOIN products p ON p.id = m.productId
        WHERE (:productId IS NULL OR m.productId = :productId)
          AND m.createdAt >= :start AND m.createdAt < :end
        ORDER BY m.createdAt DESC, m.id DESC LIMIT :limit
        """
    )
    fun observe(productId: Long?, start: Long, end: Long, limit: Int): Flow<List<MovementRow>>

    @Query(
        """
        SELECT m.id, m.productId, p.name AS productName, p.unit, m.type, m.qtyMilli, m.unitCost,
               m.balanceAfterMilli, m.refType, m.refId, m.note, m.createdAt
        FROM stock_movements m JOIN products p ON p.id = m.productId
        WHERE m.createdAt >= :start AND m.createdAt < :end
        ORDER BY m.createdAt ASC, m.id ASC
        """
    )
    suspend fun inRange(start: Long, end: Long): List<MovementRow>

    @Query("SELECT * FROM stock_movements WHERE createdAt >= :start AND createdAt < :end")
    fun observeRaw(start: Long, end: Long): Flow<List<StockMovementEntity>>

    @Query(
        """
        SELECT type, COALESCE(SUM(qtyMilli),0) AS qtyMilli, COALESCE(SUM(qtyMilli * unitCost),0) AS costTimesMilli
        FROM stock_movements WHERE createdAt >= :start AND createdAt < :end GROUP BY type
        """
    )
    suspend fun costByType(start: Long, end: Long): List<MovementCostAgg>

    @Query(
        """
        SELECT type, COALESCE(SUM(qtyMilli),0) AS qtyMilli, COALESCE(SUM(qtyMilli * unitCost),0) AS costTimesMilli
        FROM stock_movements WHERE createdAt >= :start AND createdAt < :end GROUP BY type
        """
    )
    fun observeCostByType(start: Long, end: Long): Flow<List<MovementCostAgg>>
}

@Dao
interface PartyDao {
    @Query("SELECT * FROM customers ORDER BY name COLLATE NOCASE") fun observeCustomers(): Flow<List<CustomerEntity>>
    @Query("SELECT * FROM suppliers ORDER BY name COLLATE NOCASE") fun observeSuppliers(): Flow<List<SupplierEntity>>
    @Query("SELECT * FROM customers WHERE id = :id") fun observeCustomer(id: Long): Flow<CustomerEntity?>
    @Query("SELECT * FROM suppliers WHERE id = :id") fun observeSupplier(id: Long): Flow<SupplierEntity?>
    @Query("SELECT * FROM customers WHERE id = :id") suspend fun customer(id: Long): CustomerEntity?
    @Query("SELECT * FROM suppliers WHERE id = :id") suspend fun supplier(id: Long): SupplierEntity?
    @Query("SELECT * FROM suppliers WHERE name = :name COLLATE NOCASE LIMIT 1") suspend fun findSupplierByName(name: String): SupplierEntity?
    @Query("SELECT * FROM customers WHERE name = :name COLLATE NOCASE LIMIT 1") suspend fun findCustomerByName(name: String): CustomerEntity?

    @Insert suspend fun insertCustomer(c: CustomerEntity): Long
    @Update suspend fun updateCustomer(c: CustomerEntity)
    @Delete suspend fun deleteCustomer(c: CustomerEntity)
    @Insert suspend fun insertSupplier(s: SupplierEntity): Long
    @Update suspend fun updateSupplier(s: SupplierEntity)
    @Delete suspend fun deleteSupplier(s: SupplierEntity)

    @Query(
        """
        SELECT c.id, c.name, c.phone,
               (SELECT COUNT(*) FROM sales s WHERE s.customerId = c.id AND s.status = 'ACTIVE') AS docCount,
               COALESCE((SELECT SUM(s.total - s.returnedAmount) FROM sales s WHERE s.customerId = c.id AND s.status = 'ACTIVE'), 0) AS totalAmount,
               COALESCE((SELECT SUM(MAX(s.total - s.returnedAmount - s.paid, 0)) FROM sales s WHERE s.customerId = c.id AND s.status = 'ACTIVE'), 0) AS due
        FROM customers c
        WHERE (:query = '' OR c.name LIKE '%' || :query || '%' OR c.phone LIKE '%' || :query || '%')
        ORDER BY c.name COLLATE NOCASE
        """
    )
    fun observeCustomerBalances(query: String): Flow<List<PartyBalance>>

    @Query(
        """
        SELECT s.id, s.name, s.phone,
               (SELECT COUNT(*) FROM purchases p WHERE p.supplierId = s.id AND p.status = 'ACTIVE') AS docCount,
               COALESCE((SELECT SUM(p.total - p.returnedAmount) FROM purchases p WHERE p.supplierId = s.id AND p.status = 'ACTIVE'), 0) AS totalAmount,
               COALESCE((SELECT SUM(MAX(p.total - p.returnedAmount - p.paid, 0)) FROM purchases p WHERE p.supplierId = s.id AND p.status = 'ACTIVE'), 0) AS due
        FROM suppliers s
        WHERE (:query = '' OR s.name LIKE '%' || :query || '%' OR s.phone LIKE '%' || :query || '%')
        ORDER BY s.name COLLATE NOCASE
        """
    )
    fun observeSupplierBalances(query: String): Flow<List<PartyBalance>>

    @Query("SELECT COUNT(*) FROM sales WHERE customerId = :id") suspend fun customerSaleCount(id: Long): Int
    @Query("SELECT COUNT(*) FROM purchases WHERE supplierId = :id") suspend fun supplierPurchaseCount(id: Long): Int
}

@Dao
interface SaleDao {
    @Insert suspend fun insert(s: SaleEntity): Long
    @Update suspend fun update(s: SaleEntity)
    @Insert suspend fun insertItems(items: List<SaleItemEntity>): List<Long>
    @Update suspend fun updateItem(item: SaleItemEntity)

    @Query("SELECT * FROM sales WHERE id = :id") suspend fun get(id: Long): SaleEntity?
    @Query("SELECT * FROM sales WHERE id = :id") fun observe(id: Long): Flow<SaleEntity?>
    @Query("SELECT * FROM sale_items WHERE saleId = :saleId ORDER BY id") suspend fun items(saleId: Long): List<SaleItemEntity>
    @Query("SELECT * FROM sale_items WHERE saleId = :saleId ORDER BY id") fun observeItems(saleId: Long): Flow<List<SaleItemEntity>>
    @Query("SELECT * FROM sale_items WHERE id = :id") suspend fun item(id: Long): SaleItemEntity?
    @Query("SELECT COALESCE(MAX(id), 0) FROM sales") suspend fun maxId(): Long
    @Query("SELECT COUNT(*) FROM sales WHERE invoiceNo = :no") suspend fun countInvoice(no: String): Int

    @Query(
        """
        SELECT * FROM sales WHERE date >= :start AND date < :end
          AND (:customerId IS NULL OR customerId = :customerId)
          AND (:query = '' OR invoiceNo LIKE '%' || :query || '%' OR customerName LIKE '%' || :query || '%')
        ORDER BY date DESC, id DESC
        """
    )
    fun observeList(start: Long, end: Long, customerId: Long?, query: String): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales WHERE date >= :start AND date < :end ORDER BY date ASC, id ASC")
    suspend fun inRange(start: Long, end: Long): List<SaleEntity>

    @Query("SELECT * FROM sales ORDER BY date DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<SaleEntity>>

    @Query(
        """
        SELECT COUNT(*) AS count, COALESCE(SUM(subtotal - discount),0) AS netSales, COALESCE(SUM(total),0) AS gross,
               COALESCE(SUM(tax),0) AS tax, COALESCE(SUM(cogs),0) AS cogs, COALESCE(SUM(paid),0) AS paid, COALESCE(SUM(discount),0) AS discount
        FROM sales WHERE status = 'ACTIVE' AND date >= :start AND date < :end
        """
    )
    suspend fun aggregate(start: Long, end: Long): SalesAgg

    @Query(
        """
        SELECT COUNT(*) AS count, COALESCE(SUM(subtotal - discount),0) AS netSales, COALESCE(SUM(total),0) AS gross,
               COALESCE(SUM(tax),0) AS tax, COALESCE(SUM(cogs),0) AS cogs, COALESCE(SUM(paid),0) AS paid, COALESCE(SUM(discount),0) AS discount
        FROM sales WHERE status = 'ACTIVE' AND date >= :start AND date < :end
        """
    )
    fun observeAggregate(start: Long, end: Long): Flow<SalesAgg>

    @Query(
        """
        SELECT i.productId, i.productName, i.unit,
               SUM(i.qtyMilli - i.returnedQtyMilli) AS qtyMilli,
               SUM(i.lineTotal) AS revenue,
               SUM((i.qtyMilli - i.returnedQtyMilli) * i.unitCost) / 1000 AS cost
        FROM sale_items i JOIN sales s ON s.id = i.saleId
        WHERE s.status = 'ACTIVE' AND s.date >= :start AND s.date < :end
        GROUP BY i.productId ORDER BY revenue DESC
        """
    )
    suspend fun productPerformance(start: Long, end: Long): List<ProductPerformance>

    @Query("SELECT COALESCE(SUM(MAX(total - returnedAmount - paid, 0)),0) FROM sales WHERE status = 'ACTIVE'")
    fun observeReceivable(): Flow<Long>
}

@Dao
interface PurchaseDao {
    @Insert suspend fun insert(p: PurchaseEntity): Long
    @Update suspend fun update(p: PurchaseEntity)
    @Insert suspend fun insertItems(items: List<PurchaseItemEntity>): List<Long>
    @Update suspend fun updateItem(item: PurchaseItemEntity)

    @Query("SELECT * FROM purchases WHERE id = :id") suspend fun get(id: Long): PurchaseEntity?
    @Query("SELECT * FROM purchases WHERE id = :id") fun observe(id: Long): Flow<PurchaseEntity?>
    @Query("SELECT * FROM purchase_items WHERE purchaseId = :id ORDER BY id") suspend fun items(id: Long): List<PurchaseItemEntity>
    @Query("SELECT * FROM purchase_items WHERE purchaseId = :id ORDER BY id") fun observeItems(id: Long): Flow<List<PurchaseItemEntity>>
    @Query("SELECT * FROM purchase_items WHERE id = :id") suspend fun item(id: Long): PurchaseItemEntity?
    @Query("SELECT COALESCE(MAX(id), 0) FROM purchases") suspend fun maxId(): Long
    @Query("SELECT COUNT(*) FROM purchases WHERE refNo = :ref") suspend fun countRef(ref: String): Int

    @Query(
        """
        SELECT * FROM purchases WHERE date >= :start AND date < :end
          AND (:supplierId IS NULL OR supplierId = :supplierId)
          AND (:query = '' OR refNo LIKE '%' || :query || '%' OR supplierName LIKE '%' || :query || '%')
        ORDER BY date DESC, id DESC
        """
    )
    fun observeList(start: Long, end: Long, supplierId: Long?, query: String): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM purchases WHERE date >= :start AND date < :end ORDER BY date ASC, id ASC")
    suspend fun inRange(start: Long, end: Long): List<PurchaseEntity>

    @Query("SELECT * FROM purchases ORDER BY date DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<PurchaseEntity>>

    @Query("SELECT COALESCE(SUM(total),0) FROM purchases WHERE status = 'ACTIVE' AND date >= :start AND date < :end")
    suspend fun total(start: Long, end: Long): Long

    @Query("SELECT COALESCE(SUM(total),0) FROM purchases WHERE status = 'ACTIVE' AND date >= :start AND date < :end")
    fun observeTotal(start: Long, end: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(MAX(total - returnedAmount - paid, 0)),0) FROM purchases WHERE status = 'ACTIVE'")
    fun observePayable(): Flow<Long>
}

@Dao
interface ReturnDao {
    @Insert suspend fun insert(r: ReturnEntity): Long

    @Query("SELECT COALESCE(SUM(amount),0) AS amount, COALESCE(SUM(revenueAmount),0) AS revenue, COALESCE(SUM(cost),0) AS cost FROM returns WHERE kind = :kind AND date >= :start AND date < :end")
    suspend fun aggregate(kind: String, start: Long, end: Long): ReturnsAgg

    @Query("SELECT COALESCE(SUM(amount),0) AS amount, COALESCE(SUM(revenueAmount),0) AS revenue, COALESCE(SUM(cost),0) AS cost FROM returns WHERE kind = :kind AND date >= :start AND date < :end")
    fun observeAggregate(kind: String, start: Long, end: Long): Flow<ReturnsAgg>

    @Query("SELECT * FROM returns WHERE kind = :kind AND refId = :refId ORDER BY date DESC")
    fun observeFor(kind: String, refId: Long): Flow<List<ReturnEntity>>
}

@Dao
interface PaymentDao {
    @Insert suspend fun insert(p: PaymentEntity): Long

    @Query("SELECT * FROM payments WHERE refType = :refType AND refId = :refId ORDER BY date DESC, id DESC")
    fun observeFor(refType: String, refId: Long): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE partyType = :partyType AND partyId = :partyId ORDER BY date DESC, id DESC")
    fun observeForParty(partyType: String, partyId: Long): Flow<List<PaymentEntity>>
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expense_categories ORDER BY name COLLATE NOCASE") fun observeCategories(): Flow<List<ExpenseCategoryEntity>>
    @Query("SELECT * FROM expense_categories WHERE name = :name COLLATE NOCASE LIMIT 1") suspend fun findCategory(name: String): ExpenseCategoryEntity?
    @Insert suspend fun insertCategory(c: ExpenseCategoryEntity): Long
    @Delete suspend fun deleteCategory(c: ExpenseCategoryEntity)

    @Insert suspend fun insert(e: ExpenseEntity): Long
    @Update suspend fun update(e: ExpenseEntity)
    @Query("DELETE FROM expenses WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM expenses WHERE id = :id") suspend fun get(id: Long): ExpenseEntity?

    @Query(
        """
        SELECT e.id, e.categoryId, c.name AS categoryName, e.amount, e.description, e.date, e.paymentMethod
        FROM expenses e LEFT JOIN expense_categories c ON c.id = e.categoryId
        WHERE e.date >= :start AND e.date < :end ORDER BY e.date DESC, e.id DESC
        """
    )
    fun observeList(start: Long, end: Long): Flow<List<ExpenseRow>>

    @Query(
        """
        SELECT e.id, e.categoryId, c.name AS categoryName, e.amount, e.description, e.date, e.paymentMethod
        FROM expenses e LEFT JOIN expense_categories c ON c.id = e.categoryId
        WHERE e.date >= :start AND e.date < :end ORDER BY e.date ASC, e.id ASC
        """
    )
    suspend fun inRange(start: Long, end: Long): List<ExpenseRow>

    @Query("SELECT COALESCE(SUM(amount),0) FROM expenses WHERE date >= :start AND date < :end")
    suspend fun total(start: Long, end: Long): Long

    @Query("SELECT COALESCE(SUM(amount),0) FROM expenses WHERE date >= :start AND date < :end")
    fun observeTotal(start: Long, end: Long): Flow<Long>

    @Query(
        """
        SELECT c.name AS name, SUM(e.amount) AS total FROM expenses e LEFT JOIN expense_categories c ON c.id = e.categoryId
        WHERE e.date >= :start AND e.date < :end GROUP BY e.categoryId ORDER BY total DESC
        """
    )
    suspend fun byCategory(start: Long, end: Long): List<CategoryTotal>

    @Query("SELECT * FROM expenses ORDER BY date DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ExpenseEntity>>
}
