package com.example

import com.example.data.GudangBucketFilter
import com.example.data.MovementStatus
import com.example.data.MovementType
import com.example.data.ProductCategory
import com.example.data.SalesChannel
import com.example.data.StockBucket
import com.example.data.StockMovement
import com.example.data.StoreOutlet
import com.example.data.computeStoreCategoryStockRow
import com.example.data.computeStoreStockSnapshot
import com.example.data.computeWarehouseRunningBalances
import com.example.data.computeWarehouseStockSnapshot
import com.example.data.filterWarehouseMovements
import com.example.data.isWarehouseMovement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun warehouseSnapshot_computesFormulaAndIgnoresStoreToStoreMovements() {
        val movements = listOf(
            // Stok Awal Gudang entry (+100)
            StockMovement(
                id = "m_init",
                storeId = "HO",
                storeName = "Gudang HO (Pusat Distribusi)",
                dateKey = "2026-12-01",
                type = MovementType.STOK_AWAL.name,
                sku = "SKU-001",
                productCategory = ProductCategory.SP.name,
                stockBucket = StockBucket.REGULAR.name,
                qty = 100L
            ),
            // Supplier receipt into HO (+120)
            StockMovement(
                id = "m_sup",
                storeId = "HO",
                storeName = "Gudang HO (Pusat Distribusi)",
                dateKey = "2026-12-01",
                type = MovementType.IN_NEW.name,
                sku = "SKU-001",
                productCategory = ProductCategory.NEW_PRODUCT.name,
                stockBucket = StockBucket.NEW.name,
                qty = 120L,
                counterpartStoreId = "SUPPLIER",
                counterpartStoreName = "Pabrik A"
            ),
            // Outbound shipment HO -> R21 (-45)
            StockMovement(
                id = "m_ship",
                storeId = "HO",
                storeName = "Gudang HO (Pusat Distribusi)",
                dateKey = "2026-12-02",
                type = MovementType.TRANSFER_OUT.name,
                qty = 45L,
                counterpartStoreId = "R21",
                counterpartStoreName = "R. 21 BEKASI"
            ),
            // Paired store receipt (TRANSFER_IN on R21) - must NOT affect warehouse stock
            StockMovement(
                id = "m_mirror_in",
                storeId = "R21",
                storeName = "R. 21 BEKASI",
                dateKey = "2026-12-02",
                type = MovementType.TRANSFER_IN.name,
                qty = 45L,
                counterpartStoreId = "HO",
                counterpartStoreName = "Gudang HO (Pusat Distribusi)"
            ),
            // Return from store R21 -> HO (-15 per formula: Awal + Supplier - Kirim - Retur)
            StockMovement(
                id = "m_ret",
                storeId = "R21",
                storeName = "R. 21 BEKASI",
                dateKey = "2026-12-03",
                type = MovementType.RETURN_OLD.name,
                qty = 15L,
                counterpartStoreId = "HO",
                counterpartStoreName = "Gudang HO (Pusat Distribusi)"
            ),
            // Store-to-store SPG transfer (R21 -> R22) - must NOT affect warehouse stock
            StockMovement(
                id = "m_spg_tr",
                storeId = "R21",
                storeName = "R. 21 BEKASI",
                dateKey = "2026-12-04",
                type = MovementType.TRANSFER_OUT.name,
                qty = 10L,
                counterpartStoreId = "R22",
                counterpartStoreName = "R22 Cirebon"
            ),
            // Store SPG receipt without SUPPLIER/HO - must NOT affect warehouse stock
            StockMovement(
                id = "m_spg_in",
                storeId = "R21",
                storeName = "R. 21 BEKASI",
                dateKey = "2026-12-05",
                type = MovementType.IN_REGULAR.name,
                qty = 30L
            )
        )

        assertTrue(isWarehouseMovement(movements[0]))
        assertTrue(isWarehouseMovement(movements[1]))
        assertTrue(isWarehouseMovement(movements[2]))
        assertFalse(isWarehouseMovement(movements[3]))
        assertTrue(isWarehouseMovement(movements[4]))
        assertFalse(isWarehouseMovement(movements[5]))
        assertFalse(isWarehouseMovement(movements[6]))

        val snapshot = computeWarehouseStockSnapshot(initialStock = 500L, movements = movements)
        assertEquals(500L, snapshot.baseProfileInitialStock)
        assertEquals(100L, snapshot.stokAwalEntriesTotal)
        assertEquals(600L, snapshot.initialStock)
        assertEquals(120L, snapshot.supplierIn)
        assertEquals(15L, snapshot.returnFromStores)
        assertEquals(45L, snapshot.transferOutToStores)
        // 600 + 120 - 45 - 15 = 660
        assertEquals(660L, snapshot.currentStock)

        val balances = computeWarehouseRunningBalances(initialStock = 500L, movements = movements)
        assertEquals(4, balances.size)
        // m_init sorts before m_sup on 2026-12-01
        assertEquals(600L, balances["m_init"])
        assertEquals(720L, balances["m_sup"])
        assertEquals(675L, balances["m_ship"])
        assertEquals(660L, balances["m_ret"])

        // Filter by SKU, category, bucket, and period
        val warehouseOnly = movements.filter(::isWarehouseMovement)
        val skuFiltered = filterWarehouseMovements(warehouseOnly, skuFilter = "SKU-001")
        assertEquals(2, skuFiltered.size)
        val skuSnapshot = computeWarehouseStockSnapshot(initialStock = 0L, movements = skuFiltered)
        assertEquals(100L, skuSnapshot.initialStock)
        assertEquals(120L, skuSnapshot.supplierIn)
        assertEquals(220L, skuSnapshot.currentStock)

        val newBucketFiltered = filterWarehouseMovements(
            warehouseOnly,
            monthPrefixFilter = "2026-12",
            bucketFilter = GudangBucketFilter.NEW,
            categoryFilter = ProductCategory.NEW_PRODUCT
        )
        assertEquals(1, newBucketFiltered.size)
        assertEquals("m_sup", newBucketFiltered.first().id)

        // Zero qty STOK_AWAL is valid and contributes 0
        val zeroInit = movements + StockMovement(
            id = "m_zero",
            storeId = "HO",
            dateKey = "2026-12-01",
            type = MovementType.STOK_AWAL.name,
            qty = 0L
        )
        assertEquals(660L, computeWarehouseStockSnapshot(initialStock = 500L, movements = zeroInit).currentStock)
    }

    @Test
    fun storeSnapshot_respectsPendingConfirmedDisputedRejectedAndLegacyDocs() {
        val store = StoreOutlet(
            id = "R21",
            channel = SalesChannel.RAMAYANA.name,
            name = "R. 21 BEKASI",
            initialStockRegular = 100L,
            initialStockNew = 20L
        )
        val movements = listOf(
            // PENDING regular incoming -> must NOT add stock, counts toward pending badge
            StockMovement(
                id = "pend_1",
                storeId = "R21",
                type = MovementType.TRANSFER_IN.name,
                stockBucket = StockBucket.REGULAR.name,
                qty = 30L,
                status = MovementStatus.PENDING.name,
                quantitySent = 30L,
                quantityReceived = 0L
            ),
            // PENDING new incoming -> must NOT add stock, counts toward pending badge
            StockMovement(
                id = "pend_2",
                storeId = "R21",
                type = MovementType.IN_NEW.name,
                stockBucket = StockBucket.NEW.name,
                qty = 15L,
                status = MovementStatus.PENDING.name,
                quantitySent = 15L,
                quantityReceived = 0L
            ),
            // REJECTED incoming -> must add 0 stock and not count as pending
            StockMovement(
                id = "rej_1",
                storeId = "R21",
                type = MovementType.TRANSFER_IN.name,
                stockBucket = StockBucket.REGULAR.name,
                qty = 40L,
                status = MovementStatus.REJECTED.name,
                quantitySent = 40L,
                quantityReceived = 0L
            ),
            // CONFIRMED incoming regular (+25)
            StockMovement(
                id = "conf_1",
                storeId = "R21",
                type = MovementType.IN_REGULAR.name,
                stockBucket = StockBucket.REGULAR.name,
                qty = 25L,
                status = MovementStatus.CONFIRMED.name,
                quantitySent = 25L,
                quantityReceived = 25L
            ),
            // DISPUTED incoming new: 20 sent, 14 actually received -> adds 14
            StockMovement(
                id = "disp_1",
                storeId = "R21",
                type = MovementType.IN_NEW.name,
                stockBucket = StockBucket.NEW.name,
                qty = 14L,
                status = MovementStatus.DISPUTED.name,
                quantitySent = 20L,
                quantityReceived = 14L
            ),
            // Legacy doc (no status / quantityReceived) -> backward compatible CONFIRMED (+10 regular)
            StockMovement(
                id = "legacy_1",
                storeId = "R21",
                type = MovementType.TRANSFER_IN.name,
                stockBucket = StockBucket.REGULAR.name,
                qty = 10L
            )
        )

        assertEquals(MovementStatus.CONFIRMED, MovementStatus.fromRaw(""))
        assertEquals(MovementStatus.CONFIRMED, MovementStatus.fromRaw(null))

        val snap = computeStoreStockSnapshot(store = store, entries = emptyList(), movements = movements)
        // initReg(100) + conf_1(25) + legacy_1(10) = 135 (pend_1 & rej_1 ignored)
        assertEquals(135L, snap.remainingReg)
        // initNew(20) + disp_1(14) = 34 (pend_2 ignored)
        assertEquals(34L, snap.remainingNew)
        assertEquals(169L, snap.remainingTotal)
        assertEquals(2, snap.pendingIncomingCount)
        assertEquals(45L, snap.pendingIncomingQty)
    }

    @Test
    fun stockRecap_computesPerCategoryRemainingAndCsvGrandTotal() {
        val storeA = StoreOutlet(
            id = "R21",
            channel = SalesChannel.RAMAYANA.name,
            name = "R. 21 BEKASI",
            initialStockRegular = 100L,
            initialStockNew = 20L
        )
        val storeB = StoreOutlet(
            id = "R05",
            channel = SalesChannel.RAMAYANA.name,
            name = "R. 05 BOGOR",
            initialStockRegular = 30L,
            initialStockNew = 10L
        )
        val movements = listOf(
            StockMovement(
                id = "m1",
                storeId = "R21",
                type = MovementType.TRANSFER_IN.name,
                productCategory = ProductCategory.SP.name,
                stockBucket = StockBucket.REGULAR.name,
                qty = 40L,
                status = MovementStatus.CONFIRMED.name,
                quantitySent = 40L,
                quantityReceived = 40L
            ),
            StockMovement(
                id = "m2",
                storeId = "R21",
                type = MovementType.TRANSFER_IN.name,
                productCategory = ProductCategory.H1.name,
                stockBucket = StockBucket.REGULAR.name,
                qty = 25L,
                status = MovementStatus.PENDING.name,
                quantitySent = 25L,
                quantityReceived = 0L
            ),
            StockMovement(
                id = "m3",
                storeId = "R21",
                type = MovementType.IN_NEW.name,
                productCategory = ProductCategory.NEW_PRODUCT.name,
                stockBucket = StockBucket.NEW.name,
                qty = 15L,
                status = MovementStatus.CONFIRMED.name,
                quantitySent = 15L,
                quantityReceived = 15L
            ),
            StockMovement(
                id = "m4",
                storeId = "R05",
                type = MovementType.RETURN_OLD.name,
                productCategory = ProductCategory.COUNTER.name,
                stockBucket = StockBucket.REGULAR.name,
                qty = 5L
            )
        )
        val entries = listOf(
            com.example.data.DailySaleEntry(
                id = "e1",
                storeId = "R21",
                productCategory = ProductCategory.SP.name,
                stockBucket = StockBucket.REGULAR.name,
                qty = 12L
            ),
            com.example.data.DailySaleEntry(
                id = "e2",
                storeId = "R21",
                productCategory = ProductCategory.COUNTER.name,
                stockBucket = StockBucket.REGULAR.name,
                qty = 10L
            )
        )

        val rowA = computeStoreCategoryStockRow(storeA, entries, movements)
        val rowB = computeStoreCategoryStockRow(storeB, entries, movements)

        // R21: SP = 40 - 12 = 28; H1 = 0 (PENDING ignored); COUNTER = 100 - 10 = 90; NEW = 20 + 15 = 35
        assertEquals(28L, rowA.remainingFor(ProductCategory.SP))
        assertEquals(0L, rowA.remainingFor(ProductCategory.H1))
        assertEquals(90L, rowA.remainingFor(ProductCategory.COUNTER))
        assertEquals(35L, rowA.remainingFor(ProductCategory.NEW_PRODUCT))
        assertEquals(rowA.stockSnapshot.remainingTotal, rowA.totalFor(ProductCategory.entries))
        assertEquals(153L, rowA.totalFor(ProductCategory.entries))

        // R05: COUNTER = 30 - 5 = 25; NEW = 10
        assertEquals(25L, rowB.remainingFor(ProductCategory.COUNTER))
        assertEquals(10L, rowB.remainingFor(ProductCategory.NEW_PRODUCT))
        assertEquals(35L, rowB.totalFor(ProductCategory.entries))

        val csv = com.example.data.buildStockRecapCsvText(
            channel = SalesChannel.RAMAYANA,
            rows = listOf(rowB, rowA),
            categories = ProductCategory.entries
        )
        assertTrue(csv.contains("TOKO / CABANG,ID,SP,1H,Counter,New Produk,TOTAL STOK"))
        assertTrue(csv.contains("\"R. 05 BOGOR\",R05,0,0,25,10,35"))
        assertTrue(csv.contains("\"R. 21 BEKASI\",R21,28,0,90,35,153"))
        assertTrue(csv.contains("GT (GRAND TOTAL),,28,0,115,45,188"))
    }

    @Test
    fun dailySaleItemDraft_computesSubtotalDiscountAndNetTotal() {
        val draft = com.example.data.DailySaleItemDraft(
            category = ProductCategory.SP,
            bucket = StockBucket.REGULAR,
            discount = com.example.data.DiscountPreset.D50_20,
            qtyText = "3",
            priceText = "100000"
        )
        assertEquals(3L, draft.qty)
        assertEquals(100_000L, draft.unitPrice)
        assertEquals(300_000L, draft.subtotal)
        // 50+20% off 300,000 => 300,000 * 0.5 * 0.8 = 120,000 net, 180,000 discount
        assertEquals(180_000L, draft.discountAmount)
        assertEquals(120_000L, draft.netTotal)
    }

    @Test
    fun monthlyStockRollups_separatesChannelsAndExportsCsvTurnoverColumns() {
        val ramStore = StoreOutlet(
            id = "R21",
            channel = SalesChannel.RAMAYANA.name,
            name = "R. 21 BEKASI",
            initialStockRegular = 80L,
            initialStockNew = 20L
        )
        val matStore = StoreOutlet(
            id = "M01",
            channel = SalesChannel.MATAHARI.name,
            name = "MDS GRAND",
            initialStockRegular = 50L,
            initialStockNew = 0L
        )
        val movements = listOf(
            // Confirmed incoming for R21 in Dec 2026 (+30)
            StockMovement(
                id = "mv1",
                storeId = "R21",
                year = 2026L,
                monthIndex = 12L,
                type = MovementType.IN_NEW.name,
                stockBucket = StockBucket.NEW.name,
                qty = 30L,
                status = MovementStatus.CONFIRMED.name,
                quantitySent = 30L,
                quantityReceived = 30L
            ),
            // PENDING incoming for R21 in Dec 2026 -> must NOT be counted
            StockMovement(
                id = "mv_pend",
                storeId = "R21",
                year = 2026L,
                monthIndex = 12L,
                type = MovementType.TRANSFER_IN.name,
                qty = 99L,
                status = MovementStatus.PENDING.name,
                quantitySent = 99L,
                quantityReceived = 0L
            ),
            // Return from R21 in Dec 2026 (-10)
            StockMovement(
                id = "mv_ret",
                storeId = "R21",
                year = 2026L,
                monthIndex = 12L,
                type = MovementType.RETURN_OLD.name,
                qty = 10L
            ),
            // Matahari movement in Dec 2026 (+40) -> must NOT affect Ramayana
            StockMovement(
                id = "mv_mat",
                storeId = "M01",
                year = 2026L,
                monthIndex = 12L,
                type = MovementType.IN_REGULAR.name,
                qty = 40L,
                status = MovementStatus.CONFIRMED.name,
                quantitySent = 40L,
                quantityReceived = 40L
            )
        )
        val entries = listOf(
            com.example.data.DailySaleEntry(
                id = "e_ram",
                channel = SalesChannel.RAMAYANA.name,
                storeId = "R21",
                year = 2026L,
                monthIndex = 12L,
                qty = 25L,
                revenue = 2_500_000L
            ),
            com.example.data.DailySaleEntry(
                id = "e_mat",
                channel = SalesChannel.MATAHARI.name,
                storeId = "M01",
                year = 2026L,
                monthIndex = 12L,
                qty = 15L,
                revenue = 1_500_000L
            )
        )

        val ramRows = com.example.data.buildDisplayMonthlyRows(SalesChannel.RAMAYANA, emptyList())
        val ramRollups = com.example.data.computeMonthlyStockRollups(
            channel = SalesChannel.RAMAYANA,
            year = 2026,
            stores = listOf(ramStore, matStore),
            entries = entries,
            movements = movements,
            sheetRows = ramRows
        )
        val desRam = ramRollups.first { it.monthIndex == 12L }
        assertTrue(desRam.hasActivity)
        assertEquals(100L, desRam.stokAwal)
        assertEquals(30L, desRam.barangMasuk)
        assertEquals(10L, desRam.retur)
        assertEquals(25L, desRam.terjual)
        // 100 + 30 - 10 - 25 = 95
        assertEquals(95L, desRam.stokAkhir)
        assertEquals(25.0, desRam.turnoverPct ?: 0.0, 0.01)

        val ramTotals = com.example.data.computeMonthlyStockTotals(
            channel = SalesChannel.RAMAYANA,
            stores = listOf(ramStore, matStore),
            rollups = ramRollups
        )
        assertEquals(100L, ramTotals.stokAwal)
        assertEquals(30L, ramTotals.barangMasuk)
        assertEquals(10L, ramTotals.retur)
        assertEquals(25L, ramTotals.terjual)
        assertEquals(95L, ramTotals.stokAkhir)

        val snap = computeStoreStockSnapshot(ramStore, entries, movements)
        assertEquals(30L, snap.goodsInTotal)
        assertEquals(10L, snap.goodsOutTotal)
        assertEquals(25.0, snap.turnoverPct, 0.01)

        val csv = com.example.data.buildSheetCsvText(
            channel = SalesChannel.RAMAYANA,
            rows = ramRows,
            note = "",
            stockRollups = ramRollups,
            stockTotals = ramTotals
        )
        assertTrue(csv.contains("STOK AWAL,BARANG MASUK,RETUR,STOK AKHIR,TURNOVER"))
        assertTrue(csv.contains(",DESEMBER,0,0,0,0,0,0,0,0,-,-,-,100,30,10,95,25,0%"))
        assertTrue(csv.contains(",GT,0,0,0,0,0,0,0,0,-,-,-,100,30,10,95,25,0%"))
    }

    @Test
    fun storePerformance_indicatorRulesAndCsvColumnOrder() {
        val stores = listOf(
            StoreOutlet(id = "R01", channel = SalesChannel.RAMAYANA.name, name = "R. Normal", initialStockRegular = 100L, initialStockNew = 20L),
            StoreOutlet(id = "R02", channel = SalesChannel.RAMAYANA.name, name = "R. Kuning", initialStockRegular = 50L, initialStockNew = 10L),
            StoreOutlet(id = "M01", channel = SalesChannel.MATAHARI.name, name = "M. Oranye", initialStockRegular = 40L, initialStockNew = 5L),
            StoreOutlet(id = "M02", channel = SalesChannel.MATAHARI.name, name = "M. Merah", initialStockRegular = 30L, initialStockNew = 5L)
        )
        val entries = listOf(
            // R01: Okt/Nov/Des >= 8M (NORMAL)
            com.example.data.DailySaleEntry(id = "r1_10", channel = "RAMAYANA", storeId = "R01", year = 2026L, monthIndex = 10L, revenue = 10_000_000L),
            com.example.data.DailySaleEntry(id = "r1_11", channel = "RAMAYANA", storeId = "R01", year = 2026L, monthIndex = 11L, revenue = 9_000_000L),
            com.example.data.DailySaleEntry(id = "r1_12", channel = "RAMAYANA", storeId = "R01", year = 2026L, monthIndex = 12L, revenue = 12_000_000L),
            com.example.data.DailySaleEntry(id = "r1_25", channel = "RAMAYANA", storeId = "R01", year = 2025L, monthIndex = 12L, revenue = 11_000_000L),
            // R02: 1x < 8M (YELLOW)
            com.example.data.DailySaleEntry(id = "r2_10", channel = "RAMAYANA", storeId = "R02", year = 2026L, monthIndex = 10L, revenue = 9_000_000L),
            com.example.data.DailySaleEntry(id = "r2_11", channel = "RAMAYANA", storeId = "R02", year = 2026L, monthIndex = 11L, revenue = 6_000_000L),
            com.example.data.DailySaleEntry(id = "r2_12", channel = "RAMAYANA", storeId = "R02", year = 2026L, monthIndex = 12L, revenue = 9_000_000L),
            // M01: 2x < 8M (ORANGE)
            com.example.data.DailySaleEntry(id = "m1_10", channel = "MATAHARI", storeId = "M01", year = 2026L, monthIndex = 10L, revenue = 5_000_000L),
            com.example.data.DailySaleEntry(id = "m1_11", channel = "MATAHARI", storeId = "M01", year = 2026L, monthIndex = 11L, revenue = 9_000_000L),
            com.example.data.DailySaleEntry(id = "m1_12", channel = "MATAHARI", storeId = "M01", year = 2026L, monthIndex = 12L, revenue = 4_000_000L),
            // M02: 3x consecutive < 8M (RED)
            com.example.data.DailySaleEntry(id = "m2_10", channel = "MATAHARI", storeId = "M02", year = 2026L, monthIndex = 10L, revenue = 3_000_000L),
            com.example.data.DailySaleEntry(id = "m2_11", channel = "MATAHARI", storeId = "M02", year = 2026L, monthIndex = 11L, revenue = 4_000_000L),
            com.example.data.DailySaleEntry(id = "m2_12", channel = "MATAHARI", storeId = "M02", year = 2026L, monthIndex = 12L, revenue = 2_000_000L)
        )
        val movements = listOf(
            StockMovement(id = "sp_r1", storeId = "R01", type = MovementType.IN_REGULAR.name, productCategory = ProductCategory.SP.name, stockBucket = StockBucket.REGULAR.name, qty = 15L, status = MovementStatus.CONFIRMED.name, quantitySent = 15L, quantityReceived = 15L),
            StockMovement(id = "h1_r1", storeId = "R01", type = MovementType.IN_REGULAR.name, productCategory = ProductCategory.H1.name, stockBucket = StockBucket.REGULAR.name, qty = 10L, status = MovementStatus.CONFIRMED.name, quantitySent = 10L, quantityReceived = 10L)
        )

        val perfRows = com.example.data.computeStorePerformanceRows(stores, entries, movements, year = 2026)
        val r01 = perfRows.first { it.store.id == "R01" }
        val r02 = perfRows.first { it.store.id == "R02" }
        val m01 = perfRows.first { it.store.id == "M01" }
        val m02 = perfRows.first { it.store.id == "M02" }

        assertEquals(com.example.data.StorePerformanceIndicator.NORMAL, r01.indicator)
        assertEquals(com.example.data.StorePerformanceIndicator.YELLOW, r02.indicator)
        assertEquals(com.example.data.StorePerformanceIndicator.ORANGE, m01.indicator)
        assertEquals(com.example.data.StorePerformanceIndicator.RED, m02.indicator)

        assertEquals(15L, r01.stokSp)
        assertEquals(10L, r01.stok1H)
        assertEquals(100L, r01.stokCounter)
        assertEquals(20L, r01.barangBaru)
        assertEquals(125L, r01.stokReguler)
        assertEquals(145L, r01.totalQuantity)
        assertEquals(11_000_000L, r01.sameMonthLastYearRevenue)
        assertEquals(31_000_000L / 12L, r01.monthlyAverageRevenue)
        assertTrue(r01.isAnnualAverageBelow8M)
        assertFalse(r01.isCurrentMonthBelow8M)
        assertTrue(m02.isCurrentMonthBelow8M)

        val csv = com.example.data.buildStorePerformanceCsvText(
            rows = perfRows,
            groupFilter = com.example.data.ChannelFilter.ALL,
            indicatorFilter = null,
            year = 2026
        )
        assertTrue(csv.contains("TOKO / CABANG,GRUP,INDIKATOR,STOK SP,STOK 1H,STOK COUNTER,BARANG BARU,TOTAL QUANTITY,STOK REGULER,OMZET DES 2026,BULAN SAMA THN LALU*,RATA-RATA OMSET/BLN (2026)"))
        assertTrue(csv.contains("\"R. Normal\",RAMAYANA dkk,Normal,15,10,100,20,145,125,12000000,11000000"))
        assertTrue(csv.contains("GT (4 Toko),Semua"))
    }

    @Test
    fun matahariMoM_startsFromJuneOnly() {
        val rows = listOf(
            com.example.data.MonthlySheetRow(id = "m4", channel = "MATAHARI", monthIndex = 4L, monthName = "APRIL", rev2026 = 10_000_000L),
            com.example.data.MonthlySheetRow(id = "m5", channel = "MATAHARI", monthIndex = 5L, monthName = "MEI", rev2026 = 12_000_000L),
            com.example.data.MonthlySheetRow(id = "m6", channel = "MATAHARI", monthIndex = 6L, monthName = "JUNI", rev2026 = 15_000_000L)
        )
        assertEquals(null, com.example.data.computeMoMPercent(rows, 5L, 2026, minMonthIndex = 6L))
        assertEquals(25.0, com.example.data.computeMoMPercent(rows, 6L, 2026, minMonthIndex = 6L) ?: 0.0, 0.01)
    }

    @Test
    fun prependItemRow_placesNewRowAtIndexZeroAndShiftsOldRowsDown() {
        val existing = listOf("BARANG_LAMA_1", "BARANG_LAMA_2")
        val updated = com.example.data.prependItemRow(existing, "BARANG_BARU_KOSONG")
        assertEquals(3, updated.size)
        assertEquals("BARANG_BARU_KOSONG", updated[0])
        assertEquals("BARANG_LAMA_1", updated[1])
        assertEquals("BARANG_LAMA_2", updated[2])
    }

    @Test
    fun generateNextSjNumber_readsReferenceNoAndIncrementsSequence() {
        val existing = listOf(
            StockMovement(
                id = "m_sj_1",
                storeId = "HO",
                dateKey = "2026-12-27",
                type = MovementType.TRANSFER_OUT.name,
                qty = 10L,
                counterpartStoreId = "R100",
                referenceNo = "SJ-PB-2612-001",
                note = ""
            )
        )
        val nextSj = com.example.data.generateNextSjNumber(
            type = MovementType.TRANSFER_OUT,
            dateKey = "2026-12-27",
            existingMovements = existing,
            isGudangPengiriman = true
        )
        assertEquals("SJ-PB-2612-002", nextSj)
    }

    @Test
    fun computeSpgCutoffNoticeWib_formatsJakartaMidnightCountdown() {
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Jakarta")).apply {
            set(2026, java.util.Calendar.DECEMBER, 27, 21, 15, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val notice = com.example.data.computeSpgCutoffNoticeWib(cal.timeInMillis)
        assertEquals("Batas input SPG pukul 00:00 WIB · Sisa 2 jam 45 menit hari ini", notice)
    }

    @Test
    fun warehouseSendValidation_preventsNegativeStock() {
        val movements = listOf(
            StockMovement(
                id = "m_init",
                storeId = "HO",
                dateKey = "2026-12-01",
                type = MovementType.STOK_AWAL.name,
                qty = 40L
            ),
            StockMovement(
                id = "m_sup",
                storeId = "HO",
                dateKey = "2026-12-02",
                type = MovementType.IN_NEW.name,
                qty = 15L,
                counterpartStoreId = "SUPPLIER"
            ),
            StockMovement(
                id = "m_out",
                storeId = "HO",
                dateKey = "2026-12-03",
                type = MovementType.TRANSFER_OUT.name,
                qty = 30L,
                counterpartStoreId = "R100"
            )
        )
        val snapshot = computeWarehouseStockSnapshot(initialStock = 0L, movements = movements)
        assertEquals(25L, snapshot.currentStock)
        val requestedSend = 30L
        assertTrue(requestedSend > snapshot.currentStock)
        val allowedSend = 25L
        assertFalse(allowedSend > snapshot.currentStock)
    }

    @Test
    fun warehouseDailyActivitySummary_countsTodayOnlyAndCollectsSjNumbers() {
        val movements = listOf(
            StockMovement(id = "d1", storeId = "HO", dateKey = "2026-12-27", type = MovementType.STOK_AWAL.name, qty = 50L, referenceNo = "SJ-SA-2612-001"),
            StockMovement(id = "d2", storeId = "HO", dateKey = "2026-12-27", type = MovementType.IN_NEW.name, qty = 30L, counterpartStoreId = "SUPPLIER", referenceNo = "DO-SUP-008"),
            StockMovement(id = "d3", storeId = "HO", dateKey = "2026-12-27", type = MovementType.TRANSFER_OUT.name, qty = 20L, counterpartStoreId = "R21", referenceNo = "SJ-PB-2612-002"),
            StockMovement(id = "d4", storeId = "R21", dateKey = "2026-12-27", type = MovementType.RETURN_OLD.name, qty = 5L, counterpartStoreId = "HO", referenceNo = "SJ-RT-2612-001"),
            StockMovement(id = "old", storeId = "HO", dateKey = "2026-12-26", type = MovementType.IN_NEW.name, qty = 99L, counterpartStoreId = "SUPPLIER")
        )
        val summary = com.example.data.computeWarehouseDailyActivitySummary(movements, "2026-12-27")
        assertEquals(4, summary.docCount)
        assertEquals(50L, summary.stokAwalQty)
        assertEquals(30L, summary.supplierInQty)
        assertEquals(20L, summary.kirimTokoQty)
        assertEquals(5L, summary.returHoQty)
        assertEquals(80L, summary.totalInQty)
        assertEquals(25L, summary.totalOutQty)
        assertEquals(55L, summary.netChangeQty)
        assertEquals(listOf("SJ-SA-2612-001", "DO-SUP-008", "SJ-PB-2612-002", "SJ-RT-2612-001"), summary.sjNumbers)
    }

    @Test
    fun warehouseSkuStatusRows_computesBalancesAndStatusThresholds() {
        val movements = listOf(
            StockMovement(id = "s1", storeId = "HO", dateKey = "2026-12-27", type = MovementType.STOK_AWAL.name, sku = "SKU-AMAN", productCategory = ProductCategory.SP.name, qty = 50L),
            StockMovement(id = "s2", storeId = "HO", dateKey = "2026-12-27", type = MovementType.TRANSFER_OUT.name, sku = "SKU-AMAN", productCategory = ProductCategory.SP.name, qty = 10L),
            StockMovement(id = "s3", storeId = "HO", dateKey = "2026-12-27", type = MovementType.IN_NEW.name, sku = "SKU-TIPIS", productCategory = ProductCategory.NEW_PRODUCT.name, stockBucket = StockBucket.NEW.name, qty = 8L, counterpartStoreId = "SUPPLIER"),
            StockMovement(id = "s4", storeId = "HO", dateKey = "2026-12-27", type = MovementType.STOK_AWAL.name, sku = "SKU-HABIS", productCategory = ProductCategory.COUNTER.name, qty = 5L),
            StockMovement(id = "s5", storeId = "HO", dateKey = "2026-12-27", type = MovementType.TRANSFER_OUT.name, sku = "SKU-HABIS", productCategory = ProductCategory.COUNTER.name, qty = 5L)
        )
        val rows = com.example.data.computeWarehouseSkuStatusRows(movements)
        assertEquals(3, rows.size)
        val habis = rows.first { it.displaySku == "SKU-HABIS" }
        val tipis = rows.first { it.displaySku == "SKU-TIPIS" }
        val aman = rows.first { it.displaySku == "SKU-AMAN" }
        assertEquals(0L, habis.stokAkhir)
        assertEquals(com.example.data.WarehouseStockStatus.HABIS, habis.status)
        assertEquals(8L, tipis.stokAkhir)
        assertEquals(com.example.data.WarehouseStockStatus.MENIPIS, tipis.status)
        assertEquals(40L, aman.stokAkhir)
        assertEquals(com.example.data.WarehouseStockStatus.AMAN, aman.status)
    }

    @Test
    fun extractManualSjReference_parsesSupplierRefAndLeadingSj() {
        assertEquals("SJ-SUP-2026-088", com.example.data.extractManualSjReference("Ref: SJ-SUP-2026-088 · 2 koli"))
        assertEquals("DO-2026-101", com.example.data.extractManualSjReference("DO-2026-101 · Barang Baru"))
        assertEquals("", com.example.data.extractManualSjReference("Catatan biasa tanpa nomor"))
    }

    @Test
    fun buildSuratJalanShareText_containsHeaderItemsAndGrandTotal() {
        val text = com.example.data.buildSuratJalanShareText(
            title = "Surat Jalan Pengiriman",
            sjNumber = "SJ-PB-2612-002",
            dateKey = "2026-12-27",
            sourceLabel = "Gudang HO",
            destLabel = "R. 100 RAMAYANA",
            items = listOf(
                com.example.data.StockMovementItemDraft(
                    category = ProductCategory.NEW_PRODUCT,
                    bucket = StockBucket.NEW,
                    qtyText = "12",
                    priceText = "50000"
                )
            ),
            note = "Kirim pagi"
        )
        assertTrue(text.contains("No. SJ: SJ-PB-2612-002"))
        assertTrue(text.contains("New Produk (Baru): 12 pcs"))
        assertTrue(text.contains("Total Qty: 12 pcs"))
        assertTrue(text.contains("Catatan: Kirim pagi"))
    }

    @Test
    fun spgCutoffNotifier_nextReminderTargets2300Wib() {
        val wib = java.util.TimeZone.getTimeZone("Asia/Jakarta")
        val nowCal = java.util.Calendar.getInstance(wib).apply {
            set(2026, java.util.Calendar.DECEMBER, 27, 20, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nextMillis = com.example.ui.SpgCutoffNotifier.nextCutoffReminderMillis(nowCal.timeInMillis)
        val resultCal = java.util.Calendar.getInstance(wib).apply { timeInMillis = nextMillis }
        assertEquals(27, resultCal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(23, resultCal.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(0, resultCal.get(java.util.Calendar.MINUTE))

        val lateCal = java.util.Calendar.getInstance(wib).apply {
            set(2026, java.util.Calendar.DECEMBER, 27, 23, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nextDayMillis = com.example.ui.SpgCutoffNotifier.nextCutoffReminderMillis(lateCal.timeInMillis)
        val nextDayCal = java.util.Calendar.getInstance(wib).apply { timeInMillis = nextDayMillis }
        assertEquals(28, nextDayCal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(23, nextDayCal.get(java.util.Calendar.HOUR_OF_DAY))
    }

    @Test
    fun computeMonthlyAverage_averagesActiveMonthsPerYearAndIncludesInCsv() {
        val rows = listOf(
            com.example.data.MonthlySheetRow(id = "r1", channel = "RAMAYANA", monthIndex = 1L, monthName = "JANUARI", qty2026 = 100L, rev2026 = 10_000_000L, qty2025 = 50L, rev2025 = 5_000_000L),
            com.example.data.MonthlySheetRow(id = "r2", channel = "RAMAYANA", monthIndex = 2L, monthName = "FEBRUARI", qty2026 = 200L, rev2026 = 20_000_000L),
            com.example.data.MonthlySheetRow(id = "r3", channel = "RAMAYANA", monthIndex = 3L, monthName = "MARET", qty2026 = 0L, rev2026 = 0L)
        )
        val avg = com.example.data.computeMonthlyAverage(rows)
        assertEquals(2, avg.activeMonths2026)
        assertEquals(150L, avg.avgQty2026)
        assertEquals(15_000_000L, avg.avgRev2026)
        assertEquals(1, avg.activeMonths2025)
        assertEquals(50L, avg.avgQty2025)
        assertEquals(5_000_000L, avg.avgRev2025)
        assertEquals(0, avg.activeMonths2027)

        val csv = com.example.data.buildSheetCsvText(SalesChannel.RAMAYANA, rows, "")
        assertTrue(csv.contains(",RATA2/BLN,0,0,50,5000000,150,15000000,0,0,-,-,-"))
    }

    @Test
    fun stockMovement_isPendingReturnApproval_matchesOnlyPendingReturns() {
        val pendingRetOld = StockMovement(id = "ret1", type = MovementType.RETURN_OLD.name, status = MovementStatus.PENDING.name, qty = 5L)
        val pendingRetNew = StockMovement(id = "ret2", type = MovementType.RETURN_NEW.name, status = MovementStatus.PENDING.name, qty = 3L)
        val confirmedRet = StockMovement(id = "ret3", type = MovementType.RETURN_OLD.name, status = MovementStatus.CONFIRMED.name, qty = 5L)
        val pendingTransfer = StockMovement(id = "tr1", type = MovementType.TRANSFER_IN.name, status = MovementStatus.PENDING.name, qty = 10L)

        assertTrue(pendingRetOld.isPendingReturnApproval)
        assertTrue(pendingRetNew.isPendingReturnApproval)
        assertFalse(confirmedRet.isPendingReturnApproval)
        assertFalse(pendingTransfer.isPendingReturnApproval)
        assertFalse(pendingRetOld.isPendingReceipt)
    }

    @Test
    fun buildSuratJalanPrintHtml_escapesUserContentAndIncludesGrandTotal() {
        val html = com.example.ui.buildSuratJalanPrintHtml(
            title = "Surat Jalan <Test>",
            sjNumber = "SJ-PB-2612-009",
            dateKey = "2026-12-27",
            sourceLabel = "Supplier & Co",
            destLabel = "Gudang \"HO\"",
            items = listOf(
                com.example.data.StockMovementItemDraft(
                    category = ProductCategory.SP,
                    bucket = StockBucket.REGULAR,
                    qtyText = "10",
                    priceText = "25000"
                )
            ),
            note = "<script>alert(1)</script>"
        )
        assertTrue(html.contains("SJ-PB-2612-009"))
        assertTrue(html.contains("Supplier &amp; Co"))
        assertTrue(html.contains("Gudang &quot;HO&quot;"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("TOTAL (1 item)"))
    }

    @Test
    fun manualSupplierSjRef_resolvesCleanlyAndStripsDuplicateNotePrefix() {
        val raw = "Ref: DO-BAM-2612-001 · 5 koli utuh"
        val mov = StockMovement(id = "sup1", referenceNo = "", note = raw)
        assertEquals("DO-BAM-2612-001", mov.resolvedReferenceNo)
        assertEquals("5 koli utuh", com.example.data.stripManualRefPrefix(raw))
        assertEquals("", com.example.data.stripManualRefPrefix("Ref: DO-BAM-2612-001"))
        assertEquals("catatan biasa", com.example.data.stripManualRefPrefix("SJ-SP-2612-002 · catatan biasa"))
    }

    @Test
    fun storeImportTemplateCsv_includesStokAwalEmailPhoneAndPreservesLeadingZero() {
        val stores = listOf(
            StoreOutlet(
                id = "HO",
                channel = SalesChannel.RAMAYANA.name,
                name = "Gudang HO",
                initialStockRegular = 250L
            ),
            StoreOutlet(
                id = "R21",
                channel = SalesChannel.RAMAYANA.name,
                name = "R. 21 BEKASI",
                targetRevenue = 25_000_000L,
                initialStockRegular = 120L,
                initialStockNew = 30L,
                contactEmail = "bekasi@ramayana.co.id",
                contactPhone = "081234567890"
            ),
            StoreOutlet(
                id = "M01",
                channel = SalesChannel.MATAHARI.name,
                name = "MDS GRAND, JAKARTA",
                targetRevenue = 40_000_000L,
                initialStockRegular = 90L,
                initialStockNew = 15L,
                contactEmail = "grand@matahari.co.id",
                contactPhone = "082198765432"
            )
        )

        val combinedCsv = com.example.data.buildStoreImportTemplateCsv(channel = null, existingStores = stores)
        assertTrue(combinedCsv.startsWith("\uFEFF" + com.example.data.STORE_IMPORT_TEMPLATE_HEADER))
        assertFalse(combinedCsv.contains("Gudang HO"))
        assertTrue(combinedCsv.contains("RAMAYANA,R. 21 BEKASI,25000000,120,30,bekasi@ramayana.co.id,'081234567890"))
        assertTrue(combinedCsv.contains("MATAHARI,\"MDS GRAND, JAKARTA\",40000000,90,15,grand@matahari.co.id,'082198765432"))

        val ramayanaOnly = com.example.data.buildStoreImportTemplateCsv(channel = SalesChannel.RAMAYANA, existingStores = stores)
        assertTrue(ramayanaOnly.contains("R. 21 BEKASI"))
        assertFalse(ramayanaOnly.contains("MDS GRAND"))

        val emptyTemplate = com.example.data.buildStoreImportTemplateCsv(channel = null, existingStores = emptyList())
        assertTrue(emptyTemplate.contains("RAMAYANA,,0,0,0,,"))
        assertTrue(emptyTemplate.contains("MATAHARI,,0,0,0,,"))
    }

    @Test
    fun parseBulkStoreImportLines_supportsHeader7Col6ColQuotedTabAndLegacy() {
        val raw = """
            GRUP,NAMA CABANG,TARGET OMZET (RP),STOK AWAL REGULER,STOK AWAL BARU,KONTAK EMAIL,NO HANDPHONE
            RAMAYANA,R. 21 BEKASI,25000000,120,30,bekasi@ramayana.co.id,'081234567890
            MATAHARI,"MDS GRAND, JAKARTA",40000000,90,15,grand@matahari.co.id,082198765432
            R. 05 BOGOR	15000000	60	10	bogor@ramayana.co.id	08111222333
            R. 09 DEPOK,12000000,45,5
        """.trimIndent()

        val drafts = com.example.data.parseBulkStoreImportLines(raw, defaultChannel = SalesChannel.RAMAYANA)
        assertEquals(4, drafts.size)

        assertEquals(SalesChannel.RAMAYANA, drafts[0].channel)
        assertEquals("R. 21 BEKASI", drafts[0].name)
        assertEquals(25_000_000L, drafts[0].targetRevenue)
        assertEquals(120L, drafts[0].initialStockRegular)
        assertEquals(30L, drafts[0].initialStockNew)
        assertEquals("bekasi@ramayana.co.id", drafts[0].contactEmail)
        assertEquals("081234567890", drafts[0].contactPhone)

        assertEquals(SalesChannel.MATAHARI, drafts[1].channel)
        assertEquals("MDS GRAND, JAKARTA", drafts[1].name)
        assertEquals("082198765432", drafts[1].contactPhone)

        assertEquals(SalesChannel.RAMAYANA, drafts[2].channel)
        assertEquals("R. 05 BOGOR", drafts[2].name)
        assertEquals("bogor@ramayana.co.id", drafts[2].contactEmail)
        assertEquals("08111222333", drafts[2].contactPhone)

        assertEquals(SalesChannel.RAMAYANA, drafts[3].channel)
        assertEquals("R. 09 DEPOK", drafts[3].name)
        assertEquals(45L, drafts[3].initialStockRegular)
        assertEquals(5L, drafts[3].initialStockNew)
        assertEquals("", drafts[3].contactEmail)
        assertEquals("", drafts[3].contactPhone)
    }

    @Test
    fun storePerformance_scopesStockToActiveMonthAndPoolsRegularInitialStock() {
        val store = StoreOutlet(
            id = "R50",
            channel = SalesChannel.RAMAYANA.name,
            name = "R. 50 TEST",
            initialStock = 130L,
            initialStockRegular = 0L, // Legacy fallback should resolve 130 - 30 = 100
            initialStockNew = 30L
        )
        assertEquals(100L, store.resolvedInitialRegular)
        assertEquals(30L, store.resolvedInitialNew)

        val entries = listOf(
            // Historical 2025 + Okt/Nov 2026 large qty must feed revenue/YoY but NOT subtract from current Dec Stok Awal
            com.example.data.DailySaleEntry(id = "h25", channel = "RAMAYANA", storeId = "R50", year = 2025L, monthIndex = 12L, qty = 200L, productCategory = ProductCategory.COUNTER.name, stockBucket = StockBucket.REGULAR.name, revenue = 10_000_000L),
            com.example.data.DailySaleEntry(id = "h26_10", channel = "RAMAYANA", storeId = "R50", year = 2026L, monthIndex = 10L, qty = 150L, productCategory = ProductCategory.SP.name, stockBucket = StockBucket.REGULAR.name, revenue = 9_000_000L),
            com.example.data.DailySaleEntry(id = "h26_11", channel = "RAMAYANA", storeId = "R50", year = 2026L, monthIndex = 11L, qty = 120L, productCategory = ProductCategory.H1.name, stockBucket = StockBucket.REGULAR.name, revenue = 6_000_000L),
            // Current Dec 2026 sales across SP (12) and 1H (8) drawn from initialStockRegular pool (100)
            com.example.data.DailySaleEntry(id = "c26_sp", channel = "RAMAYANA", storeId = "R50", year = 2026L, monthIndex = 12L, qty = 12L, productCategory = ProductCategory.SP.name, stockBucket = StockBucket.REGULAR.name, revenue = 5_000_000L),
            com.example.data.DailySaleEntry(id = "c26_h1", channel = "RAMAYANA", storeId = "R50", year = 2026L, monthIndex = 12L, qty = 8L, productCategory = ProductCategory.H1.name, stockBucket = StockBucket.REGULAR.name, revenue = 4_000_000L)
        )
        val movements = listOf(
            // Rejected return should NOT deduct stock even though qty > 0
            StockMovement(id = "rej_ret", storeId = "R50", year = 2026L, monthIndex = 12L, type = MovementType.RETURN_OLD.name, productCategory = ProductCategory.COUNTER.name, qty = 25L, status = MovementStatus.REJECTED.name, quantitySent = 25L, quantityReceived = 0L),
            // Branch STOK_AWAL adjustment (+10 New)
            StockMovement(id = "sa_new", storeId = "R50", year = 2026L, monthIndex = 12L, type = MovementType.STOK_AWAL.name, productCategory = ProductCategory.NEW_PRODUCT.name, stockBucket = StockBucket.NEW.name, qty = 10L, status = MovementStatus.CONFIRMED.name)
        )

        val rows = com.example.data.computeStorePerformanceRows(listOf(store), entries, movements, year = 2026)
        val row = rows.single()

        // No negative SP or 1H; Counter absorbs SP (12) + 1H (8) -> Counter = 80
        assertEquals(0L, row.stokSp)
        assertEquals(0L, row.stok1H)
        assertEquals(80L, row.stokCounter)
        assertEquals(80L, row.stokReguler)
        // 30 initialNew + 10 STOK_AWAL = 40
        assertEquals(40L, row.barangBaru)
        assertEquals(120L, row.totalQuantity)
        // Revenue indicators still use full 2025/2026 history
        assertEquals(10_000_000L, row.sameMonthLastYearRevenue)
        assertEquals(9_000_000L, row.octRevenue)
        assertEquals(6_000_000L, row.novRevenue)
        assertEquals(9_000_000L, row.decRevenue)
        assertEquals(com.example.data.StorePerformanceIndicator.YELLOW, row.indicator)
    }

    @Test
    fun warehouseSkuStatusAndFilteredSnapshot_preserveStokAwalAndExcludeRejected() {
        val movements = listOf(
            StockMovement(id = "m_prev", storeId = "HO", dateKey = "2026-11-15", year = 2026L, monthIndex = 11L, type = MovementType.IN_REGULAR.name, productCategory = ProductCategory.COUNTER.name, stockBucket = StockBucket.REGULAR.name, qty = 30L, counterpartStoreId = "SUPPLIER"),
            StockMovement(id = "m_sa", storeId = "HO", dateKey = "2026-12-01", year = 2026L, monthIndex = 12L, type = MovementType.STOK_AWAL.name, productCategory = ProductCategory.COUNTER.name, stockBucket = StockBucket.REGULAR.name, qty = 50L),
            StockMovement(id = "m_out_sp", storeId = "HO", dateKey = "2026-12-05", year = 2026L, monthIndex = 12L, type = MovementType.TRANSFER_OUT.name, productCategory = ProductCategory.SP.name, stockBucket = StockBucket.REGULAR.name, qty = 15L, counterpartStoreId = "R21"),
            StockMovement(id = "m_rej_ret", storeId = "R21", dateKey = "2026-12-06", year = 2026L, monthIndex = 12L, type = MovementType.RETURN_OLD.name, productCategory = ProductCategory.COUNTER.name, stockBucket = StockBucket.REGULAR.name, qty = 20L, status = MovementStatus.REJECTED.name, counterpartStoreId = "HO")
        )

        val skuRows = com.example.data.computeWarehouseSkuStatusRows(movements, baseProfileInitialStock = 40L)
        // Grand total: 40 (base) + 30 (sup Nov) + 50 (STOK_AWAL) - 15 (kirim SP) = 105 (rejected return ignored)
        assertEquals(105L, skuRows.sumOf { it.stokAkhir })
        assertTrue(skuRows.none { it.stokAkhir < 0L })

        val decFiltered = com.example.data.computeFilteredWarehouseSnapshot(
            legacyInitialStock = 40L,
            allWarehouseMovements = movements,
            monthPrefixFilter = "2026-12",
            bucketFilter = com.example.data.GudangBucketFilter.ALL,
            categoryFilter = null,
            skuFilter = ""
        )
        // Base (40) + Nov carry-over (30) + Dec STOK_AWAL (50) - Dec Transfer Out (15) = 105
        assertEquals(70L, decFiltered.baseProfileInitialStock)
        assertEquals(105L, decFiltered.currentStock)
    }

    @Test
    fun buildMonthlyRowsFromDailyEntries_computesMultiYearChannelRollupsWithoutSheetFallback() {
        assertTrue(com.example.data.buildMonthlyRowsFromDailyEntries(emptyList()).isEmpty())

        val entries = listOf(
            com.example.data.DailySaleEntry(id = "e1", channel = SalesChannel.RAMAYANA.name, year = 2025L, monthIndex = 12L, qty = 10L, revenue = 10_000_000L),
            com.example.data.DailySaleEntry(id = "e2", channel = SalesChannel.RAMAYANA.name, year = 2026L, monthIndex = 12L, qty = 15L, revenue = 15_000_000L),
            com.example.data.DailySaleEntry(id = "e3", channel = SalesChannel.RAMAYANA.name, year = 2026L, monthIndex = 11L, qty = 12L, revenue = 12_000_000L),
            com.example.data.DailySaleEntry(id = "e4", channel = SalesChannel.MATAHARI.name, year = 2026L, monthIndex = 12L, qty = 8L, revenue = 9_600_000L)
        )

        val rows = com.example.data.buildMonthlyRowsFromDailyEntries(entries)
        assertEquals(24, rows.size)

        val ramDec = rows.first { it.resolvedChannel == SalesChannel.RAMAYANA && it.monthIndex == 12L }
        assertEquals(10L, ramDec.qty2025)
        assertEquals(10_000_000L, ramDec.rev2025)
        assertEquals(15L, ramDec.qty2026)
        assertEquals(15_000_000L, ramDec.rev2026)
        assertEquals(50.0, ramDec.growth25To26!!, 0.01)

        val matDec = rows.first { it.resolvedChannel == SalesChannel.MATAHARI && it.monthIndex == 12L }
        assertEquals(8L, matDec.qty2026)
        assertEquals(9_600_000L, matDec.rev2026)
        assertEquals(null, matDec.growth25To26)

        // Verify computeMonthlyStockRollups derives sold exclusively from daily_sales and ignores sheetRows
        val fakeSheetRows = listOf(
            com.example.data.MonthlySheetRow(id = "legacy", channel = SalesChannel.RAMAYANA.name, monthIndex = 12L, qty2026 = 999L, rev2026 = 999_000_000L)
        )
        val rollups = com.example.data.computeMonthlyStockRollups(
            channel = SalesChannel.RAMAYANA,
            year = 2026,
            stores = listOf(StoreOutlet(id = "R21", channel = SalesChannel.RAMAYANA.name, initialStockRegular = 50L)),
            entries = entries.map { it.copy(storeId = if (it.resolvedChannel == SalesChannel.RAMAYANA) "R21" else "M01") },
            movements = emptyList(),
            sheetRows = fakeSheetRows
        )
        val decRollup = rollups.first { it.monthIndex == 12L }
        assertEquals(15L, decRollup.terjual) // Exclusively RAMAYANA daily_sales (15), NOT 999 from sheetRows
    }

    @Test
    fun outReturn_usesSeparateSjPrefixAndDeductsBucketedStock() {
        assertEquals("SJ-RT", com.example.data.movementSjPrefix(MovementType.OUT_RETURN))
        val firstSj = com.example.data.generateNextSjNumber(
            type = MovementType.OUT_RETURN,
            dateKey = "2026-12-27",
            existingMovements = emptyList()
        )
        assertEquals("SJ-RT-2612-001", firstSj)

        val store = StoreOutlet(
            id = "R21",
            channel = SalesChannel.RAMAYANA.name,
            name = "R. 21 BEKASI",
            initialStockRegular = 100L,
            initialStockNew = 40L
        )
        val outReturnReg = StockMovement(
            id = "ret_reg",
            storeId = "R21",
            storeName = "R. 21 BEKASI",
            channel = SalesChannel.RAMAYANA.name,
            dateKey = "2026-12-27",
            year = 2026L,
            monthIndex = 12L,
            type = MovementType.OUT_RETURN.name,
            stockBucket = StockBucket.REGULAR.name,
            qty = 12L,
            counterpartStoreId = "HO",
            counterpartStoreName = "Gudang HO (Pusat Distribusi)",
            note = "$firstSj · Barang cacat",
            status = MovementStatus.PENDING.name,
            referenceNo = firstSj
        )
        val outReturnNew = StockMovement(
            id = "ret_new",
            storeId = "R21",
            storeName = "R. 21 BEKASI",
            channel = SalesChannel.RAMAYANA.name,
            dateKey = "2026-12-27",
            year = 2026L,
            monthIndex = 12L,
            type = MovementType.OUT_RETURN.name,
            stockBucket = StockBucket.NEW.name,
            qty = 5L,
            counterpartStoreId = "HO",
            status = MovementStatus.CONFIRMED.name
        )
        val outReturnRejected = StockMovement(
            id = "ret_rej",
            storeId = "R21",
            dateKey = "2026-12-27",
            year = 2026L,
            monthIndex = 12L,
            type = MovementType.OUT_RETURN.name,
            stockBucket = StockBucket.REGULAR.name,
            qty = 30L,
            counterpartStoreId = "HO",
            status = MovementStatus.REJECTED.name
        )

        assertTrue(outReturnReg.isPendingReturnApproval)
        assertFalse(outReturnNew.isPendingReturnApproval)
        assertFalse(outReturnReg.isPendingReceipt)

        val nextSj = com.example.data.generateNextSjNumber(
            type = MovementType.OUT_RETURN,
            dateKey = "2026-12-27",
            existingMovements = listOf(outReturnReg)
        )
        assertEquals("SJ-RT-2612-002", nextSj)

        val storeSnap = com.example.data.computeStoreStockSnapshot(
            store = store,
            entries = emptyList(),
            movements = listOf(outReturnReg, outReturnNew, outReturnRejected)
        )
        assertEquals(12L, storeSnap.retOld)
        assertEquals(5L, storeSnap.retNew)
        assertEquals(88L, storeSnap.remainingReg)
        assertEquals(35L, storeSnap.remainingNew)
        assertEquals(123L, storeSnap.remainingTotal)

        val whSnap = com.example.data.computeWarehouseStockSnapshot(
            initialStock = 200L,
            movements = listOf(outReturnReg, outReturnNew, outReturnRejected)
        )
        assertEquals(17L, whSnap.returnFromStores)
        assertEquals(183L, whSnap.currentStock)

        val whDaily = com.example.data.computeWarehouseDailyActivitySummary(
            movements = listOf(outReturnReg, outReturnNew, outReturnRejected),
            dateKey = "2026-12-27"
        )
        assertEquals(17L, whDaily.returHoQty)
    }

    @Test
    fun workspaceSession_enforcesReturnEditAndDiscountConfigAuthorization() {
        assertEquals(com.example.data.AccessRole.SPV, com.example.data.AccessRole.fromRaw("spv"))
        assertEquals(com.example.data.AccessRole.GUDANG, com.example.data.AccessRole.fromRaw("GUDANG"))
        assertEquals(com.example.data.AccessRole.SPG, com.example.data.AccessRole.fromRaw("unknown"))

        val owner = com.example.data.WorkspaceSession(role = com.example.data.WorkspaceRole.OWNER)
        assertTrue(owner.canEditSavedReturns)
        assertTrue(owner.canConfigureDiscounts)
        assertTrue(owner.canApproveReturns)

        val spvLocked = com.example.data.WorkspaceSession(
            role = com.example.data.WorkspaceRole.SPV,
            assignedStoreIds = listOf("R100")
        )
        assertTrue(spvLocked.isSalesMember)
        assertTrue(spvLocked.isStoreLocked)
        assertTrue(spvLocked.canEditSavedReturns)
        assertTrue(spvLocked.canConfigureDiscounts)
        assertTrue(spvLocked.canApproveReturns)
        assertTrue(spvLocked.canAccessStore("R100"))
        assertFalse(spvLocked.canAccessStore("R200"))

        val gudang = com.example.data.WorkspaceSession(
            role = com.example.data.WorkspaceRole.GUDANG,
            assignedStoreIds = listOf("R100")
        )
        assertFalse(gudang.isSalesMember)
        assertTrue(gudang.canEditSavedReturns)
        assertFalse(gudang.canConfigureDiscounts)
        assertFalse(gudang.canApproveReturns)
        assertTrue(gudang.canAccessStore("HO"))
        assertTrue(gudang.canAccessStore("R100"))
        assertFalse(gudang.canAccessStore("R200"))

        val spg = com.example.data.WorkspaceSession(role = com.example.data.WorkspaceRole.SPG)
        assertTrue(spg.isSalesMember)
        assertFalse(spg.canEditSavedReturns)
        assertFalse(spg.canConfigureDiscounts)
        assertFalse(spg.canApproveReturns)

        val unauth = com.example.data.WorkspaceSession(role = com.example.data.WorkspaceRole.UNAUTHORIZED)
        assertFalse(unauth.canEditSavedReturns)
        assertFalse(unauth.canConfigureDiscounts)
        assertFalse(unauth.canApproveReturns)
        assertFalse(unauth.canAccessStore("R100"))
    }

    @Test
    fun discountScheme_computesTieredAndCustomMathAndResolvesDefaults() {
        assertEquals("Normal", com.example.data.formatDiscountLabel(0, 0))
        assertEquals("25%", com.example.data.formatDiscountLabel(25, 0))
        assertEquals("40+15%", com.example.data.formatDiscountLabel(40, 15))

        val tiered = com.example.data.DiscountScheme(
            id = "promo_40_15",
            label = "Promo 40+15%",
            firstPct = 40,
            secondPct = 15,
            active = true,
            sortOrder = 2
        )
        assertEquals(49.0, tiered.effectivePercent(), 0.01)
        assertEquals(102_000L, tiered.netAmount(200_000L))
        assertEquals(98_000L, tiered.discountAmount(200_000L))
        assertEquals("Promo 40+15%", tiered.storedLabel)

        val normal = com.example.data.DiscountScheme(
            id = "normal",
            label = "Normal",
            firstPct = 0,
            secondPct = 0,
            active = true,
            sortOrder = 0
        )
        assertEquals("", normal.storedLabel)

        val defaults = com.example.data.resolveDiscountSchemes(emptyList(), userId = "owner_1")
        assertEquals(7, defaults.size)
        assertEquals("Normal", defaults.first().label)
        assertEquals("50+20%", defaults.last().label)

        val customList = listOf(
            tiered,
            normal.copy(active = false),
            com.example.data.DiscountScheme(id = "d15", label = "15%", firstPct = 15, active = true, sortOrder = 1)
        )
        val activeOnly = com.example.data.activeDiscountSchemes(customList)
        assertEquals(listOf("d15", "promo_40_15"), activeOnly.map { it.id })

        val draft = com.example.data.DailySaleItemDraft(
            category = ProductCategory.NEW_PRODUCT,
            bucket = StockBucket.NEW,
            discountScheme = tiered,
            qtyText = "2",
            priceText = "100000"
        )
        assertEquals(200_000L, draft.subtotal)
        assertEquals(98_000L, draft.discountAmount)
        assertEquals(102_000L, draft.netTotal)
        assertEquals("Promo 40+15%", draft.resolvedScheme.storedLabel)
    }

    @Test
    fun warehouseMonthlyShippingRecap_aggregatesTotalsStoresDecemberAndExportsCsvExcel() {
        val stores = listOf(
            StoreOutlet(id = "R100", name = "Ramayana Bekasi", channel = SalesChannel.RAMAYANA.name, active = true),
            StoreOutlet(id = "M200", name = "Matahari Depok", channel = SalesChannel.MATAHARI.name, active = true)
        )
        val movements = listOf(
            StockMovement(
                id = "m1",
                storeId = "HO",
                storeName = "Gudang HO",
                dateKey = "2026-12-05",
                year = 2026,
                monthIndex = 12,
                type = MovementType.TRANSFER_OUT.name,
                qty = 50,
                unitPrice = 100_000,
                subtotal = 5_000_000,
                counterpartStoreId = "R100",
                counterpartStoreName = "Ramayana Bekasi",
                referenceNo = "SJ-PB-2612-001",
                status = MovementStatus.CONFIRMED.name
            ),
            StockMovement(
                id = "m2",
                storeId = "HO",
                storeName = "Gudang HO",
                dateKey = "2026-12-10",
                year = 2026,
                monthIndex = 12,
                type = MovementType.TRANSFER_OUT.name,
                qty = 30,
                unitPrice = 100_000,
                subtotal = 3_000_000,
                counterpartStoreId = "R100",
                counterpartStoreName = "Ramayana Bekasi",
                referenceNo = "SJ-PB-2612-002",
                status = MovementStatus.CONFIRMED.name
            ),
            StockMovement(
                id = "m3",
                storeId = "HO",
                storeName = "Gudang HO",
                dateKey = "2026-12-12",
                year = 2026,
                monthIndex = 12,
                type = MovementType.TRANSFER_OUT.name,
                qty = 40,
                unitPrice = 50_000,
                subtotal = 2_000_000,
                counterpartStoreId = "M200",
                counterpartStoreName = "Matahari Depok",
                referenceNo = "SJ-PB-2612-003",
                status = MovementStatus.CONFIRMED.name,
                note = "SJ-PB-2612-003 · =SUM(A1)"
            ),
            // Rejected shipment must be excluded
            StockMovement(
                id = "m4",
                storeId = "HO",
                storeName = "Gudang HO",
                dateKey = "2026-12-15",
                year = 2026,
                monthIndex = 12,
                type = MovementType.TRANSFER_OUT.name,
                qty = 999,
                counterpartStoreId = "M200",
                counterpartStoreName = "Matahari Depok",
                referenceNo = "SJ-PB-2612-004",
                status = MovementStatus.REJECTED.name
            ),
            // November shipment
            StockMovement(
                id = "m5",
                storeId = "HO",
                storeName = "Gudang HO",
                dateKey = "2026-11-20",
                year = 2026,
                monthIndex = 11,
                type = MovementType.TRANSFER_OUT.name,
                qty = 25,
                counterpartStoreId = "R100",
                counterpartStoreName = "Ramayana Bekasi",
                referenceNo = "SJ-PB-2611-001",
                status = MovementStatus.CONFIRMED.name
            )
        )

        val recaps = com.example.data.computeWarehouseMonthlyShippingRecaps(movements, stores)
        assertEquals(2, recaps.size)
        val dec = recaps.first()
        assertEquals("2026-12", dec.monthKey)
        assertTrue(dec.isDecember)
        assertEquals(120L, dec.totalShippedQty)
        assertEquals(10_000_000L, dec.totalShippedValue)
        assertEquals(2, dec.uniqueStoreCount)
        assertEquals(3, dec.shipmentDocCount)
        assertEquals("Ramayana Bekasi", dec.storeBreakdown.first().storeName)
        assertEquals(80L, dec.storeBreakdown.first().totalQty)
        assertEquals("2026-12", com.example.data.resolveDefaultRecapMonth(recaps, 2026))

        // Sequential SJ generation for multi-store simultaneous dispatch
        val nextSjs = com.example.data.generateSequentialSjNumbers(
            type = MovementType.TRANSFER_OUT,
            dateKey = "2026-12-29",
            existingMovements = movements,
            count = 3,
            isGudangPengiriman = true
        )
        assertEquals(listOf("SJ-PB-2612-005", "SJ-PB-2612-006", "SJ-PB-2612-007"), nextSjs)

        // CSV export checks (BOM, December totals, formula injection neutralized)
        val csv = com.example.data.buildMonthlyShippingCsv(recaps, "2026-12")
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("DESEMBER 2026,2026-12,120,2,3,10000000"))
        assertTrue(csv.contains("'=SUM(A1)"))
        assertEquals("rekap_pengiriman_gudang_2026_12.csv", com.example.data.buildMonthlyShippingFileName("2026-12", false))

        // Excel XML export checks (3 worksheets, properly escaped)
        val xls = com.example.data.buildMonthlyShippingExcelXml(recaps, "2026-12")
        assertTrue(xls.contains("<Worksheet ss:Name=\"Rekap Bulanan\">"))
        assertTrue(xls.contains("<Worksheet ss:Name=\"Rekap Per Toko\">"))
        assertTrue(xls.contains("<Worksheet ss:Name=\"Detail Pengiriman\">"))
        assertTrue(xls.contains("<Data ss:Type=\"Number\">120</Data>"))
        assertTrue(csv.contains("SKU / ARTIKEL"))
        assertFalse(csv.contains("KATEGORI,JENIS STOK"))
        assertEquals("rekap_pengiriman_gudang_2026_12.xls", com.example.data.buildMonthlyShippingFileName("2026-12", true))
    }

    @Test
    fun multiSkuDraftAndGudangSuratJalan_computeTotalsAndHideCategoryLabels() {
        val items = listOf(
            com.example.data.StockMovementItemDraft(
                sku = "  KAO-001 Kaos Hitam L  ",
                includeCategoryMetadata = false,
                qtyText = "15",
                priceText = "85000"
            ),
            com.example.data.StockMovementItemDraft(
                sku = "KAO-002 Kaos Putih XL",
                includeCategoryMetadata = false,
                qtyText = "10",
                priceText = "90000"
            )
        )

        assertEquals("KAO-001 Kaos Hitam L", items[0].cleanSku)
        assertEquals(1_275_000L, items[0].subtotal)
        assertEquals(900_000L, items[1].subtotal)
        assertEquals(25L, items.sumOf { it.qty })
        assertEquals(2_175_000L, items.sumOf { it.subtotal })

        val shareText = com.example.data.buildSuratJalanShareText(
            title = "Surat Jalan Pengiriman",
            sjNumber = "SJ-PB-2612-010",
            dateKey = "2026-12-28",
            sourceLabel = "Gudang HO (Pusat Distribusi)",
            destLabel = "Ramayana Bekasi",
            items = items,
            note = "Kirim pagi",
            hideCategory = true
        )
        assertTrue(shareText.contains("KAO-001 Kaos Hitam L: 15 pcs"))
        assertTrue(shareText.contains("KAO-002 Kaos Putih XL: 10 pcs"))
        assertTrue(shareText.contains("Total Qty: 25 pcs"))
        assertFalse(shareText.contains("Counter"))
        assertFalse(shareText.contains("New Produk"))
        assertFalse(shareText.contains("Reguler"))

        val html = com.example.ui.buildSuratJalanPrintHtml(
            title = "Bukti Terima dari Supplier",
            sjNumber = "SJ-SP-2612-003",
            dateKey = "2026-12-28",
            sourceLabel = "PT Garment Jaya",
            destLabel = "Gudang HO",
            items = items,
            note = "2 koli",
            hideCategory = true
        )
        assertTrue(html.contains("<th>SKU / Artikel</th>"))
        assertTrue(html.contains("KAO-001 Kaos Hitam L"))
        assertTrue(html.contains("KAO-002 Kaos Putih XL"))
        assertTrue(html.contains("TOTAL (2 item)"))
        assertFalse(html.contains("<th>Kategori</th>"))
        assertFalse(html.contains("Counter"))
    }

    @Test
    fun garmentSizeVariants_trackPerSizeStockAndAppearInSuratJalanAndExports() {
        assertEquals(
            listOf("S", "M", "L", "2XL", "3XL", "4XL", "5XL"),
            com.example.data.GarmentSize.entries.map { it.label }
        )
        assertEquals("2XL", com.example.data.GarmentSize.normalize(" 2xl "))
        assertEquals("", com.example.data.GarmentSize.normalize("XS"))

        val draftS = com.example.data.StockMovementItemDraft(
            sku = "KAO-001",
            size = "S",
            includeCategoryMetadata = false,
            qtyText = "10",
            priceText = "75000"
        )
        val draft2Xl = com.example.data.StockMovementItemDraft(
            sku = "KAO-001",
            size = "2XL",
            includeCategoryMetadata = false,
            qtyText = "6",
            priceText = "85000"
        )
        assertEquals("S", draftS.cleanSize)
        assertEquals("2XL", draft2Xl.cleanSize)

        val shareText = com.example.data.buildSuratJalanShareText(
            title = "Surat Jalan Pengiriman",
            sjNumber = "SJ-PB-2612-015",
            dateKey = "2026-12-29",
            sourceLabel = "Gudang HO",
            destLabel = "Ramayana Bekasi",
            items = listOf(draftS, draft2Xl),
            hideCategory = true
        )
        assertTrue(shareText.contains("KAO-001 [Size S]: 10 pcs"))
        assertTrue(shareText.contains("KAO-001 [Size 2XL]: 6 pcs"))

        val html = com.example.ui.buildSuratJalanPrintHtml(
            title = "Surat Jalan Pengiriman",
            sjNumber = "SJ-PB-2612-015",
            dateKey = "2026-12-29",
            sourceLabel = "Gudang HO",
            destLabel = "Ramayana Bekasi",
            items = listOf(draftS, draft2Xl),
            hideCategory = true
        )
        assertTrue(html.contains("<th class=\"c\" style=\"width:52px;\">Size</th>"))
        assertTrue(html.contains("<td class=\"c\"><strong>2XL</strong></td>"))
        assertTrue(html.contains("<td colspan=\"3\">TOTAL (2 item)</td>"))

        val store = StoreOutlet(id = "R100", name = "Ramayana Bekasi", channel = SalesChannel.RAMAYANA.name, active = true)
        val movements = listOf(
            StockMovement(
                id = "in_s",
                storeId = "HO",
                dateKey = "2026-12-01",
                year = 2026,
                monthIndex = 12,
                type = MovementType.IN_REGULAR.name,
                sku = "KAO-001",
                size = "S",
                qty = 20,
                status = MovementStatus.CONFIRMED.name,
                counterpartStoreId = "SUPPLIER"
            ),
            StockMovement(
                id = "in_2xl",
                storeId = "HO",
                dateKey = "2026-12-01",
                year = 2026,
                monthIndex = 12,
                type = MovementType.IN_REGULAR.name,
                sku = "KAO-001",
                size = "2XL",
                qty = 12,
                status = MovementStatus.CONFIRMED.name,
                counterpartStoreId = "SUPPLIER"
            ),
            StockMovement(
                id = "out_2xl",
                storeId = "HO",
                dateKey = "2026-12-10",
                year = 2026,
                monthIndex = 12,
                type = MovementType.TRANSFER_OUT.name,
                sku = "KAO-001",
                size = "2XL",
                qty = 5,
                unitPrice = 85000,
                subtotal = 425000,
                counterpartStoreId = "R100",
                counterpartStoreName = "Ramayana Bekasi",
                referenceNo = "SJ-PB-2612-015",
                status = MovementStatus.CONFIRMED.name
            )
        )

        val skuRows = com.example.data.computeWarehouseSkuStatusRows(movements, baseProfileInitialStock = 0L)
        assertEquals(2, skuRows.size)
        val row2Xl = skuRows.first { it.sizeLabel == "2XL" }
        val rowS = skuRows.first { it.sizeLabel == "S" }
        assertEquals(7L, row2Xl.stokAkhir)
        assertEquals(20L, rowS.stokAkhir)

        val recaps = com.example.data.computeWarehouseMonthlyShippingRecaps(movements, listOf(store))
        val csv = com.example.data.buildMonthlyShippingCsv(recaps, "2026-12")
        assertTrue(csv.contains("SKU / ARTIKEL,SIZE,QTY (PCS)"))
        assertTrue(csv.contains("KAO-001,2XL,5,85000,425000"))

        val xls = com.example.data.buildMonthlyShippingExcelXml(recaps, "2026-12")
        assertTrue(xls.contains("<Data ss:Type=\"String\">Size</Data>"))
        assertTrue(xls.contains("<Data ss:Type=\"String\">2XL</Data>"))
    }
}
