package com.mehedieh.ventorypro.data.repo

import com.mehedieh.ventorypro.data.db.CustomerEntity
import com.mehedieh.ventorypro.data.db.ExpenseCategoryEntity
import com.mehedieh.ventorypro.data.db.ExpenseEntity
import com.mehedieh.ventorypro.data.db.PartyType
import com.mehedieh.ventorypro.data.db.SupplierEntity
import com.mehedieh.ventorypro.data.db.VentoryDatabase
import javax.inject.Inject
import javax.inject.Singleton

private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

@Singleton
class PartyRepository @Inject constructor(private val db: VentoryDatabase) {
    private val dao get() = db.partyDao()

    fun observeCustomers() = dao.observeCustomers()
    suspend fun supplier(id: Long) = dao.supplier(id)
    suspend fun customer(id: Long) = dao.customer(id)
    fun observeSuppliers() = dao.observeSuppliers()
    fun observeCustomer(id: Long) = dao.observeCustomer(id)
    fun observeSupplier(id: Long) = dao.observeSupplier(id)
    fun observeCustomerBalances(q: String) = dao.observeCustomerBalances(q.trim())
    fun observeSupplierBalances(q: String) = dao.observeSupplierBalances(q.trim())
    fun observeCustomerPayments(id: Long) = db.paymentDao().observeForParty(PartyType.CUSTOMER, id)
    fun observeSupplierPayments(id: Long) = db.paymentDao().observeForParty(PartyType.SUPPLIER, id)

    suspend fun saveCustomer(c: CustomerEntity): Long {
        validate(c.name, c.email)
        return if (c.id == 0L) dao.insertCustomer(c.copy(name = c.name.trim())) else { dao.updateCustomer(c.copy(name = c.name.trim())); c.id }
    }

    suspend fun saveSupplier(s: SupplierEntity): Long {
        validate(s.name, s.email)
        return if (s.id == 0L) dao.insertSupplier(s.copy(name = s.name.trim())) else { dao.updateSupplier(s.copy(name = s.name.trim())); s.id }
    }

    /** Parties referenced by documents keep their history: deletion only unlinks them (FK SET NULL, names are snapshotted). */
    suspend fun deleteCustomer(c: CustomerEntity) = dao.deleteCustomer(c)
    suspend fun deleteSupplier(s: SupplierEntity) = dao.deleteSupplier(s)
    suspend fun customerSaleCount(id: Long) = dao.customerSaleCount(id)
    suspend fun supplierPurchaseCount(id: Long) = dao.supplierPurchaseCount(id)

    private fun validate(name: String, email: String) {
        if (name.isBlank()) throw VentoryException("Name is required")
        if (email.isNotBlank() && !EMAIL.matches(email.trim())) throw VentoryException("Email address looks invalid")
    }
}

@Singleton
class ExpenseRepository @Inject constructor(private val db: VentoryDatabase) {
    private val dao get() = db.expenseDao()

    fun observeList(start: Long, end: Long) = dao.observeList(start, end)
    fun observeCategories() = dao.observeCategories()
    suspend fun get(id: Long) = dao.get(id)

    suspend fun save(id: Long, categoryName: String, amount: Long, description: String, date: Long, method: String): Long {
        if (amount <= 0) throw VentoryException("Amount must be greater than zero")
        if (description.isBlank() && categoryName.isBlank()) throw VentoryException("Add a category or description")
        val catId = categoryName.trim().takeIf { it.isNotEmpty() }?.let { n ->
            dao.findCategory(n)?.id ?: dao.insertCategory(ExpenseCategoryEntity(name = n))
        }
        val e = ExpenseEntity(id = id, categoryId = catId, amount = amount, description = description.trim(), date = date, paymentMethod = method)
        return if (id == 0L) dao.insert(e) else { dao.update(e); id }
    }

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun ensureDefaultCategories() {
        listOf("Rent", "Utilities", "Salaries", "Transport", "Marketing", "Maintenance", "Other").forEach { n ->
            if (dao.findCategory(n) == null) dao.insertCategory(ExpenseCategoryEntity(name = n))
        }
    }
}
