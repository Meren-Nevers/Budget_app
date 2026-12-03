package com.merennevers.budget.data.exporter

import com.merennevers.budget.data.db.AccountEntity
import com.merennevers.budget.data.db.AccountType
import com.merennevers.budget.data.db.AllocationEntity
import com.merennevers.budget.data.db.AppDatabase
import com.merennevers.budget.data.db.ChargeEntity
import com.merennevers.budget.data.db.EnvelopeEntity
import com.merennevers.budget.data.db.ExpensePostEntity
import com.merennevers.budget.data.db.IncomeEntity
import com.merennevers.budget.data.db.MonthEntity
import com.merennevers.budget.data.db.PaymentMethod
import com.merennevers.budget.data.db.ProfileEntity
import com.merennevers.budget.data.db.SettingsEntity
import com.merennevers.budget.data.db.TransactionEntity
import com.merennevers.budget.data.db.TransferEntity
import com.merennevers.budget.data.db.TxType
import com.merennevers.budget.domain.Checksum
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

enum class MergeStrategy { MERGE, OVERWRITE, IGNORE }

data class ImportPreview(
    val profileCount: Int,
    val monthCount: Int,
    val operationCount: Int,
    val checksumValid: Boolean,
)

data class ImportResult(val importedProfiles: Int, val importedTransactions: Int, val skipped: Boolean, val reason: String = "")

@Singleton
class ExportService @Inject constructor(private val db: AppDatabase) {

    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportAll(): ExportFile = buildExport(null)

    suspend fun exportProfile(profileId: Long): ExportFile = buildExport(profileId)

    private suspend fun buildExport(profileId: Long?): ExportFile {
        val profiles = if (profileId == null) {
            db.profileDao().all()
        } else {
            listOfNotNull(db.profileDao().get(profileId))
        }
        val ids = profiles.map { it.id }.toSet()
        val payload = ExportPayload(
            profiles = profiles.map { it.toDto() },
            settings = db.settingsDao().all().filter { it.profileId in ids }.map { it.toDto() },
            months = db.monthDao().all().filter { it.profileId in ids }.map { it.toDto() },
            incomes = db.incomeDao().all().filter { it.profileId in ids }.map { it.toDto() },
            charges = db.chargeDao().all().filter { it.profileId in ids }.map { it.toDto() },
            envelopes = db.envelopeDao().all().filter { it.profileId in ids }.map { it.toDto() },
            allocations = db.allocationDao().all().filter { it.profileId in ids }.map { it.toDto() },
            transfers = db.transferDao().all().filter { it.profileId in ids }.map { it.toDto() },
            transactions = db.transactionDao().all().filter { it.profileId in ids }.map { it.toDto() },
            accounts = db.accountDao().all().filter { it.profileId in ids }.map { it.toDto() },
            savingsPlans = db.savingsPlanDao().all().filter { it.profileId in ids }.map { it.toDto() },
            expensePosts = db.expensePostDao().all().filter { it.profileId in ids }.map { it.toDto() },
        )
        val payloadJson = json.encodeToString(payload)
        val checksum = Checksum.sha256Hex(payloadJson)
        return ExportFile(
            createdAtEpochMs = System.currentTimeMillis(),
            profileCount = payload.profiles.size,
            monthCount = payload.months.size,
            operationCount = payload.transactions.size + payload.transfers.size,
            checksum = checksum,
            payload = payloadJson,
        )
    }

    fun encodeFile(file: ExportFile): String = json.encodeToString(file)

    fun decodeFile(raw: String): ExportFile = json.decodeFromString(raw)

    fun preview(file: ExportFile): ImportPreview = ImportPreview(
        profileCount = file.profileCount,
        monthCount = file.monthCount,
        operationCount = file.operationCount,
        checksumValid = Checksum.verify(file.payload, file.checksum),
    )

    fun parsePayload(file: ExportFile): ExportPayload? {
        if (!Checksum.verify(file.payload, file.checksum)) return null
        return runCatching { json.decodeFromString<ExportPayload>(file.payload) }.getOrNull()
    }

    suspend fun importPayload(payload: ExportPayload, strategy: MergeStrategy): ImportResult {
        if (strategy == MergeStrategy.IGNORE) {
            val existing = db.profileDao().all()
            if (existing.isNotEmpty()) return ImportResult(0, 0, skipped = true, reason = "ignore")
        }
        val profileIdMap = mutableMapOf<Long, Long>()
        var importedProfiles = 0
        for (p in payload.profiles) {
            val existing = db.profileDao().all().firstOrNull { it.name == p.name }
            val newId = if (strategy == MergeStrategy.OVERWRITE && existing != null) {
                deleteProfileData(existing.id)
                existing.id
            } else {
                db.profileDao().insert(
                    ProfileEntity(
                        name = p.name,
                        colorSeed = p.colorSeed,
                        currency = p.currency,
                        createdAt = p.createdAt,
                    )
                )
            }
            profileIdMap[p.id] = newId
            importedProfiles++
        }
        val envelopeIdMap = mutableMapOf<Pair<Long, Long>, Long>()
        for (e in payload.envelopes) {
            val pid = profileIdMap[e.profileId] ?: continue
            val newId = db.envelopeDao().insert(
                EnvelopeEntity(
                    profileId = pid,
                    name = e.name,
                    icon = e.icon,
                    colorHex = e.colorHex,
                    category = e.category,
                    defaultAmount = e.defaultAmount,
                    archived = e.archived,
                    rollover = e.rollover,
                    shared = e.shared,
                    parentId = e.parentId?.let { envelopeIdMap[e.profileId to it] },
                )
            )
            envelopeIdMap[e.profileId to e.id] = newId
        }
        val accountIdMap = mutableMapOf<Pair<Long, Long>, Long>()
        for (a in payload.accounts) {
            val pid = profileIdMap[a.profileId] ?: continue
            val newId = db.accountDao().insert(
                AccountEntity(
                    profileId = pid,
                    type = runCatching { AccountType.valueOf(a.type) }.getOrDefault(AccountType.AUTRE),
                    name = a.name,
                    balance = a.balance,
                    annualRatePct = a.annualRatePct,
                    goalTarget = a.goalTarget,
                    goalDeadlineEpochDay = a.goalDeadlineEpochDay,
                    icon = a.icon,
                    colorHex = a.colorHex,
                )
            )
            accountIdMap[a.profileId to a.id] = newId
        }
        for (m in payload.months) {
            val pid = profileIdMap[m.profileId] ?: continue
            db.monthDao().upsert(
                MonthEntity(pid, m.year, m.month, m.incomeTotal, m.chargeTotal, m.plannedSavings, m.closed)
            )
        }
        for (i in payload.incomes) {
            val pid = profileIdMap[i.profileId] ?: continue
            db.incomeDao().insert(IncomeEntity(profileId = pid, year = i.year, month = i.month, label = i.label, amount = i.amount))
        }
        for (c in payload.charges) {
            val pid = profileIdMap[c.profileId] ?: continue
            db.chargeDao().insert(ChargeEntity(profileId = pid, label = c.label, amount = c.amount, dayOfMonth = c.dayOfMonth))
        }
        for (a in payload.allocations) {
            val pid = profileIdMap[a.profileId] ?: continue
            val envId = envelopeIdMap[a.profileId to a.envelopeId] ?: continue
            db.allocationDao().upsert(AllocationEntity(pid, a.year, a.month, envId, a.amount))
        }
        for (t in payload.transfers) {
            val pid = profileIdMap[t.profileId] ?: continue
            val from = envelopeIdMap[t.profileId to t.fromEnvelopeId] ?: continue
            val to = envelopeIdMap[t.profileId to t.toEnvelopeId] ?: continue
            db.transferDao().insert(TransferEntity(profileId = pid, epochDay = t.epochDay, fromEnvelopeId = from, toEnvelopeId = to, amount = t.amount, note = t.note))
        }
        val postIdMap = mutableMapOf<Pair<Long, Long>, Long>()
        for (p in payload.expensePosts) {
            val pid = profileIdMap[p.profileId] ?: continue
            val newId = db.expensePostDao().insert(
                ExpensePostEntity(
                    profileId = pid,
                    epochDay = p.epochDay,
                    label = p.label,
                    amount = p.amount,
                    category = p.category,
                )
            )
            postIdMap[p.profileId to p.id] = newId
        }
        var importedTransactions = 0
        for (t in payload.transactions) {
            val pid = profileIdMap[t.profileId] ?: continue
            db.transactionDao().insert(
                TransactionEntity(
                    profileId = pid,
                    epochDay = t.epochDay,
                    amount = t.amount,
                    type = runCatching { TxType.valueOf(t.type) }.getOrDefault(TxType.EXPENSE),
                    envelopeId = t.envelopeId?.let { envelopeIdMap[t.profileId to it] },
                    accountId = t.accountId?.let { accountIdMap[t.profileId to it] },
                    note = t.note,
                    paymentMethod = runCatching { PaymentMethod.valueOf(t.paymentMethod) }.getOrDefault(PaymentMethod.OTHER),
                    recurring = t.recurring,
                    attachmentUri = null,
                    expensePostId = t.expensePostId?.let { postIdMap[t.profileId to it] },
                )
            )
            importedTransactions++
        }
        for (sp in payload.savingsPlans) {
            val pid = profileIdMap[sp.profileId] ?: continue
            val accId = accountIdMap[sp.profileId to sp.accountId] ?: continue
            db.savingsPlanDao().upsert(com.merennevers.budget.data.db.SavingsPlanEntity(pid, sp.year, sp.month, accId, sp.amount))
        }
        for (s in payload.settings) {
            val pid = profileIdMap[s.profileId] ?: continue
            db.settingsDao().upsert(
                SettingsEntity(pid, s.theme, s.language, s.autoBackup, s.exportDirUri)
            )
        }
        return ImportResult(importedProfiles, importedTransactions, skipped = false)
    }

    private suspend fun deleteProfileData(profileId: Long) {
        db.transactionDao().deleteAllForProfile(profileId)
        db.transferDao().deleteAllForProfile(profileId)
        db.allocationDao().deleteAllForProfile(profileId)
        db.envelopeDao().deleteAllForProfile(profileId)
        db.incomeDao().deleteAllForProfile(profileId)
        db.chargeDao().deleteAllForProfile(profileId)
        db.monthDao().deleteAllForProfile(profileId)
        db.accountDao().deleteAllForProfile(profileId)
        db.expensePostDao().deleteAllForProfile(profileId)
    }

    private fun eur(cents: Long): String = String.format(java.util.Locale.US, "%.2f", cents / 100.0)
    private fun bool(b: Boolean): String = if (b) "oui" else "non"
    private fun day(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).toString()
    private fun dateMs(ms: Long): String =
        java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()

    suspend fun exportTables(): List<Pair<String, List<List<String>>>> {
        val out = mutableListOf<Pair<String, List<List<String>>>>()
        val profiles = db.profileDao().all()
        val ids = profiles.map { it.id }.toSet()
        fun <T> keep(list: List<T>, pid: (T) -> Long): List<T> = list.filter { pid(it) in ids }

        out += "profils" to (listOf(listOf("id", "nom", "devise", "créé_le", "pin_défini")) + profiles.map {
            listOf(it.id.toString(), it.name, it.currency, dateMs(it.createdAt), bool(it.pinHash != null))
        })
        out += "paramètres" to (listOf(listOf("profil", "thème", "langue", "sauvegarde_auto", "dossier_export")) +
            keep(db.settingsDao().all()) { it.profileId }.map {
                listOf(it.profileId.toString(), it.theme, it.language, bool(it.autoBackup), it.exportDirUri ?: "")
            })
        out += "mois" to (listOf(listOf("profil", "année", "mois", "revenus_total", "charges_total", "épargne_prévue", "clôturé")) +
            keep(db.monthDao().all()) { it.profileId }.map {
                listOf(it.profileId.toString(), it.year.toString(), it.month.toString(), eur(it.incomeTotal), eur(it.chargeTotal), eur(it.plannedSavings), bool(it.closed))
            })
        out += "revenus" to (listOf(listOf("profil", "année", "mois", "libellé", "montant")) +
            keep(db.incomeDao().all()) { it.profileId }.map {
                listOf(it.profileId.toString(), it.year.toString(), it.month.toString(), it.label, eur(it.amount))
            })
        out += "charges" to (listOf(listOf("profil", "libellé", "montant", "jour")) +
            keep(db.chargeDao().all()) { it.profileId }.map {
                listOf(it.profileId.toString(), it.label, eur(it.amount), it.dayOfMonth.toString())
            })
        out += "enveloppes" to (listOf(listOf("id", "profil", "nom", "icône", "couleur", "catégorie", "montant_défaut", "archivée", "report", "partagée", "parent_id")) +
            keep(db.envelopeDao().all()) { it.profileId }.map {
                listOf(it.id.toString(), it.profileId.toString(), it.name, it.icon, it.colorHex, it.category, eur(it.defaultAmount), bool(it.archived), bool(it.rollover), bool(it.shared), it.parentId?.toString() ?: "")
            })
        out += "allocations" to (listOf(listOf("profil", "année", "mois", "enveloppe_id", "montant")) +
            keep(db.allocationDao().all()) { it.profileId }.map {
                listOf(it.profileId.toString(), it.year.toString(), it.month.toString(), it.envelopeId.toString(), eur(it.amount))
            })
        out += "transferts" to (listOf(listOf("profil", "date", "depuis_enveloppe", "vers_enveloppe", "montant", "note")) +
            keep(db.transferDao().all()) { it.profileId }.map {
                listOf(it.profileId.toString(), day(it.epochDay), it.fromEnvelopeId.toString(), it.toEnvelopeId.toString(), eur(it.amount), it.note)
            })
        out += "opérations" to (listOf(listOf("date", "montant", "type", "note", "moyen_paiement", "récurrent", "enveloppe_id", "compte_id", "poste_id", "pièce_jointe")) +
            keep(db.transactionDao().all()) { it.profileId }.sortedBy { it.epochDay }.map {
                listOf(day(it.epochDay), eur(it.amount), it.type.name, it.note, it.paymentMethod.name, bool(it.recurring), it.envelopeId?.toString() ?: "", it.accountId?.toString() ?: "", it.expensePostId?.toString() ?: "", it.attachmentUri ?: "")
            })
        out += "comptes" to (listOf(listOf("id", "profil", "type", "nom", "solde", "taux_annuel_%", "objectif", "échéance", "icône", "couleur")) +
            keep(db.accountDao().all()) { it.profileId }.map {
                listOf(it.id.toString(), it.profileId.toString(), it.type.name, it.name, eur(it.balance), it.annualRatePct.toString(), it.goalTarget?.let { t -> eur(t) } ?: "", it.goalDeadlineEpochDay?.let { d -> day(d) } ?: "", it.icon, it.colorHex)
            })
        out += "épargne_prévue" to (listOf(listOf("profil", "année", "mois", "compte_id", "montant")) +
            keep(db.savingsPlanDao().all()) { it.profileId }.map {
                listOf(it.profileId.toString(), it.year.toString(), it.month.toString(), it.accountId.toString(), eur(it.amount))
            })
        out += "postes_dépense" to (listOf(listOf("id", "profil", "date", "libellé", "montant", "catégorie")) +
            keep(db.expensePostDao().all()) { it.profileId }.map {
                listOf(it.id.toString(), it.profileId.toString(), day(it.epochDay), it.label, eur(it.amount), it.category)
            })
        return out
    }

    suspend fun exportCsvAll(): String {
        val sb = StringBuilder()
        for ((name, rows) in exportTables()) {
            sb.append("# ").append(name).append("\n")
            rows.forEach { row ->
                sb.append(row.joinToString(";") { c -> c.replace(';', ',').replace('\n', ' ').replace('\r', ' ') }).append("\n")
            }
            sb.append("\n")
        }
        return sb.toString()
    }

    suspend fun exportXlsxBytes(): ByteArray {
        val baos = java.io.ByteArrayOutputStream()
        XlsxWriter.write(exportTables(), baos)
        return baos.toByteArray()
    }

    fun transactionsToCsv(transactions: List<TransactionEntity>): String {
        val header = "date;montant;type;note;moyen_paiement;recurrent;envelope_id;account_id;poste_id"
        val formatter = DateTimeFormatter.ISO_LOCAL_DATE
        val rows = transactions.sortedBy { it.epochDay }.map { t ->
            val date = LocalDate.ofEpochDay(t.epochDay).format(formatter)
            val amount = (t.amount / 100.0).toString().replace('.', ',')
            listOf(
                date,
                amount,
                t.type.name,
                t.note.replace(';', ',').replace('\n', ' '),
                t.paymentMethod.name,
                if (t.recurring) "oui" else "non",
                t.envelopeId?.toString() ?: "",
                t.accountId?.toString() ?: "",
                t.expensePostId?.toString() ?: "",
            ).joinToString(";")
        }
        return (listOf(header) + rows).joinToString("\n") + "\n"
    }

    private fun ProfileEntity.toDto() = ProfileDto(id, name, colorSeed, currency, createdAt)
    private fun SettingsEntity.toDto() = SettingsDto(profileId, theme, language, autoBackup, exportDirUri)
    private fun MonthEntity.toDto() = MonthDto(profileId, year, month, incomeTotal, chargeTotal, plannedSavings, closed)
    private fun IncomeEntity.toDto() = IncomeDto(profileId, year, month, label, amount)
    private fun ChargeEntity.toDto() = ChargeDto(profileId, label, amount, dayOfMonth)
    private fun EnvelopeEntity.toDto() = EnvelopeDto(id, profileId, name, icon, colorHex, category, defaultAmount, archived, rollover, shared, parentId)
    private fun AllocationEntity.toDto() = AllocationDto(profileId, year, month, envelopeId, amount)
    private fun TransferEntity.toDto() = TransferDto(profileId, epochDay, fromEnvelopeId, toEnvelopeId, amount, note)
    private fun TransactionEntity.toDto() = TransactionDto(profileId, epochDay, amount, type.name, envelopeId, accountId, note, paymentMethod.name, recurring, attachmentUri, expensePostId)
    private fun AccountEntity.toDto() = AccountDto(id, profileId, type.name, name, balance, annualRatePct, goalTarget, goalDeadlineEpochDay, icon, colorHex)
    private fun com.merennevers.budget.data.db.SavingsPlanEntity.toDto() = SavingsPlanDto(profileId, year, month, accountId, amount)
    private fun ExpensePostEntity.toDto() = ExpensePostDto(id, profileId, epochDay, label, amount, category)
}
