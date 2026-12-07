package app.dosis.core.journal

import app.dosis.core.data.SearchHit
import app.dosis.core.data.InteractionData
import app.dosis.core.interactions.InteractionEngine
import app.dosis.core.interactions.InteractionReport
import app.dosis.core.model.Dose
import app.dosis.core.model.DoseNote
import app.dosis.core.model.DoseStatus
import app.dosis.core.model.Medicine
import app.dosis.core.model.Refill
import app.dosis.core.model.Settings
import app.dosis.core.model.Stock
import app.dosis.core.model.StockLevel
import app.dosis.core.schedule.ReminderPlanner
import app.dosis.core.schedule.ScheduleCalculator
import app.dosis.core.schedule.ScheduledDose
import app.dosis.core.search.MedicineSuggester
import app.dosis.core.text.normalizeName
import app.dosis.core.time.epochMillis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

data class JournalState(
    val medicines: Map<String, Medicine> = emptyMap(),
    val doses: List<Dose> = emptyList(),
    val settings: Settings = Settings(),
    /** "+ Reponer" events; kept as separate entries so refills on two devices both count. */
    val refills: List<Refill> = emptyList(),
    /**
     * Tombstones: id of a deleted medicine, dose or refill → epoch millis of the deletion. They travel
     * with the journal so a merge doesn't bring back what another device deleted. A copy edited after
     * the deletion (e.g. "Deshacer") has a newer updatedAt and wins.
     */
    val deleted: Map<String, Long> = emptyMap(),
) {
    val cabinet: List<Medicine> get() = medicines.values.filter { it.inCabinet }.sortedBy { it.name }
    val oneOffs: List<Medicine> get() = medicines.values.filterNot { it.inCabinet }.sortedBy { it.name }

    fun dosesOn(date: LocalDate): List<Dose> = doses.filter { it.at.date == date }.sortedBy { it.at }

    /** Most recently logged medicines first, without repeats. */
    fun recent(limit: Int = 3): List<Medicine> =
        doses.sortedByDescending { it.at }
            .mapNotNull { medicines[it.medicineId] }
            .distinctBy { it.id }
            .take(limit)

    /** How many are left: the last count, plus refills and minus doses taken after it. Null = not tracked. */
    fun stockOf(medicine: Medicine): StockLevel? {
        val stock = medicine.stock ?: return null
        val taken = doses.count { it.medicineId == medicine.id && it.status == DoseStatus.TAKEN && it.loggedAt > stock.countedAt }
        val added = refills.filter { it.medicineId == medicine.id && it.at > stock.countedAt }.sumOf { it.amount }
        return StockLevel((stock.remaining + added - taken).coerceAtLeast(0), stock.alertAt)
    }

    /** Cabinet medicines at or below their warning amount. */
    val lowStock: List<Pair<Medicine, StockLevel>>
        get() = cabinet.mapNotNull { m -> stockOf(m)?.takeIf { it.isLow }?.let { m to it } }

    /**
     * Union of two copies of the journal (phone, watch, web). Every dose, medicine and refill from both
     * sides is kept unless one side deleted it later; when both have the same id the newer updatedAt
     * wins (ties keep this side). Merging is idempotent, so syncing the result back changes nothing.
     */
    fun mergedWith(other: JournalState): JournalState {
        val tombs = HashMap(deleted)
        for ((id, at) in other.deleted) if (at > (tombs[id] ?: Long.MIN_VALUE)) tombs[id] = at

        val meds = HashMap(medicines)
        for ((id, m) in other.medicines) {
            val mine = meds[id]
            if (mine == null || m.updatedAt > mine.updatedAt) meds[id] = m
        }
        val doseById = LinkedHashMap<String, Dose>()
        doses.forEach { doseById[it.id] = it }
        for (d in other.doses) {
            val mine = doseById[d.id]
            if (mine == null || d.updatedAt > mine.updatedAt) doseById[d.id] = d
        }
        val refillById = LinkedHashMap<String, Refill>()
        (refills + other.refills).forEach { refillById.getOrPut(it.id) { it } }

        val mergedSettings = if (other.settings.updatedAt > settings.updatedAt) other.settings else settings
        return JournalState(
            medicines = meds,
            doses = doseById.values.sortedWith(compareBy({ it.at }, { it.id })),
            settings = mergedSettings,
            refills = refillById.values.sortedWith(compareBy({ it.at }, { it.id })),
            deleted = tombs,
        ).withoutDeleted()
    }

    /** Drops whatever a tombstone outdates. */
    internal fun withoutDeleted(): JournalState {
        if (deleted.isEmpty()) return this
        fun alive(id: String, changedAt: Long): Boolean = (deleted[id] ?: Long.MIN_VALUE) < changedAt
        return copy(
            medicines = medicines.filter { (id, m) -> alive(id, m.updatedAt) },
            doses = doses.filter { alive(it.id, it.updatedAt) },
            refills = refills.filter { alive(it.id, it.at) },
        )
    }
}

/**
 * In-memory journal shared by every platform UI. Persistence (Room / IndexedDB),
 * Wear Data Layer and Supabase sync plug in behind this later.
 */
class Journal(
    private val engine: InteractionEngine,
    initial: JournalState = JournalState(),
    /** Epoch millis, stamped on every change so merges keep the newest copy. */
    private val clock: () -> Long = ::epochMillis,
    private val newId: () -> String,
) {
    private val _state = MutableStateFlow(initial)
    val state: StateFlow<JournalState> = _state.asStateFlow()

    /** Bundled interaction data; null while loading. Re-run [preview] when it changes. */
    val interactionData: StateFlow<InteractionData?> get() = engine.data

    /** What to keep in mind about [medicine]: shown right after logging it, and in its ficha. */
    fun preview(medicine: Medicine): InteractionReport = engine.check(medicine, _state.value.cabinet)

    /**
     * Finds a known medicine by display name, or creates one on the fly (no pre-registration needed).
     * Ingredients come from the bundled lexicon, so "Apronax" or "naproxeno 550" get naproxen's data.
     */
    fun resolve(typedName: String, strength: String? = null): Medicine {
        val key = normalizeName(listOfNotNull(typedName, strength).joinToString(" "))
        return _state.value.medicines.values.firstOrNull { normalizeName(it.displayName) == key }
            ?: Medicine(
                id = newId(),
                name = typedName.trim(),
                strength = strength?.trim(),
                ingredients = engine.ingredientsFor(typedName),
                inCabinet = false,
            )
    }

    /**
     * Suggestions for "¿Qué tomaste?": recents, then saved medicines, then common medicines from the
     * bundled data (ids start with [LEXICON_ID]; [logDose] turns them into real medicines).
     */
    fun suggest(query: String, limit: Int = 6): List<Medicine> {
        val s = _state.value
        val saved = s.medicines.values.toList()
        val q = normalizeName(query)
        if (q.length < 2) return MedicineSuggester.suggest(query, s.recent(5), saved, limit)

        fun starts(n: String) = n.startsWith(q) || n.contains(" $q")

        // 1. Your own medicines whose name starts with the text; weaker "contains" matches go last.
        val (savedStrong, savedWeak) = MedicineSuggester.suggest(query, s.recent(5), saved, limit)
            .partition { starts(normalizeName(it.name)) || it.ingredients.any { i -> i.startsWith(q) } }

        // 2. The bundled list: exact name first, then common medicines (and their hand-written brands),
        //    other official names, registry brands, and generic combinations last; shorter names first.
        val savedNames = saved.map { normalizeName(it.name) }.toSet()
        val lx = engine.lexicon
        val fromData = lx.searchIndex.asSequence()
            .filter { starts(it.norm) && it.norm !in savedNames }
            .sortedWith(
                compareBy<SearchHit>(
                    { it.norm != q },
                    { it.kind.ordinal },
                    { !it.norm.startsWith(q) },
                    { it.name.length },
                    { it.name },
                ),
            )
            .take(limit * 3)
            .map { h ->
                val single = h.keys.singleOrNull()
                val id = if (single != null && lx.entry(single)?.displayName == h.name) single else "name:" + h.norm
                Medicine(id = LEXICON_ID + id, name = h.name, ingredients = h.keys, inCabinet = false)
            }
            .toList()

        return (savedStrong + fromData + savedWeak)
            .distinctBy { normalizeName(it.displayName) }
            .take(limit)
    }

    /** True when [medicine]'s name is a brand or combination, not the ingredient's own name. */
    fun isBrandName(medicine: Medicine): Boolean {
        val single = medicine.ingredients.singleOrNull() ?: return medicine.ingredients.size > 1
        val e = engine.lexicon.entry(single) ?: return false
        return normalizeName(medicine.name) != normalizeName(e.displayName)
    }

    /** Spanish names of a medicine's ingredients, e.g. for "Acriptega": Tenofovir, Lamivudina, Dolutegravir. */
    fun ingredientNames(medicine: Medicine): List<String> =
        medicine.ingredients.map { engine.lexicon.entry(it)?.displayName ?: it }

    fun logDose(
        medicine: Medicine,
        at: LocalDateTime,
        addToCabinet: Boolean,
        status: DoseStatus = DoseStatus.TAKEN,
        amount: String? = null,
    ): Dose {
        val med = if (medicine.id.startsWith(LEXICON_ID)) {
            _state.value.medicines.values.firstOrNull { normalizeName(it.name) == normalizeName(medicine.name) }
                ?: medicine.copy(id = newId())
        } else medicine
        val now = clock()
        val dose = Dose(newId(), med.id, at, status, amount, updatedAt = now, loggedAt = now)
        _state.update { s ->
            val existing = s.medicines[med.id]
            // The stock count isn't touched: it is derived from the doses (see JournalState.stockOf).
            val meds = when {
                existing == null -> s.medicines + (med.id to med.copy(inCabinet = med.inCabinet || addToCabinet, updatedAt = now))
                addToCabinet && !existing.inCabinet -> s.medicines + (med.id to existing.copy(inCabinet = true, updatedAt = now))
                else -> s.medicines
            }
            s.copy(medicines = meds, doses = s.doses + dose)
        }
        return dose
    }

    /** "Corrige con calma": new time, status, amount or note for a dose already logged. */
    fun updateDose(dose: Dose) = _state.update { s ->
        val old = s.doses.firstOrNull { it.id == dose.id } ?: return@update s
        val changed = dose.copy(medicineId = old.medicineId, loggedAt = old.loggedAt, updatedAt = stamp(s, dose.id))
        s.copy(doses = s.doses.map { if (it.id == dose.id) changed else it }.sortedWith(compareBy({ it.at }, { it.id })))
    }

    /** Deletes a dose and returns it, so "Deshacer" can hand it to [restoreDose]. */
    fun deleteDose(doseId: String): Dose? {
        val dose = _state.value.doses.firstOrNull { it.id == doseId } ?: return null
        _state.update { s -> s.copy(deleted = s.deleted + (doseId to clock())).withoutDeleted() }
        return dose
    }

    /** Undoes [deleteDose]: the dose comes back newer than its tombstone, on every device. */
    fun restoreDose(dose: Dose) = _state.update { s ->
        if (s.doses.any { it.id == dose.id }) return@update s
        val back = dose.copy(updatedAt = stamp(s, dose.id))
        s.copy(doses = (s.doses + back).sortedWith(compareBy({ it.at }, { it.id })))
    }

    /** "Borrar medicina y su historial": the medicine, its doses and its refills. Can't be undone. */
    fun deleteMedicine(medicineId: String) = _state.update { s ->
        val now = clock()
        val ids = listOf(medicineId) +
            s.doses.filter { it.medicineId == medicineId }.map { it.id } +
            s.refills.filter { it.medicineId == medicineId }.map { it.id }
        s.copy(deleted = s.deleted + ids.associateWith { now }).withoutDeleted()
    }

    /**
     * "Tengo" / "Avisarme al quedar": a new count from now on. [remaining] null stops counting.
     * Doses already logged don't lower the new count; later ones do.
     */
    fun setStock(medicineId: String, remaining: Int?, alertAt: Int) = _state.update { s ->
        val m = s.medicines[medicineId] ?: return@update s
        val now = stamp(s, medicineId)
        val stock = remaining?.let { Stock(it.coerceAtLeast(0), alertAt.coerceAtLeast(0), countedAt = now) }
        s.copy(medicines = s.medicines + (m.id to m.copy(stock = stock, updatedAt = now)))
    }

    /** "+ Reponer": adds [amount] to what's left. */
    fun refill(medicineId: String, amount: Int) = _state.update { s ->
        if (amount <= 0 || s.medicines[medicineId]?.stock == null) return@update s
        s.copy(refills = s.refills + Refill(newId(), medicineId, amount, clock()))
    }

    /** A change time newer than any tombstone for [id], so an edit or undo always survives a merge. */
    private fun stamp(s: JournalState, id: String): Long = maxOf(clock(), (s.deleted[id] ?: 0) + 1)

    fun addNote(doseId: String, note: DoseNote) = _state.update { s ->
        val now = clock()
        s.copy(doses = s.doses.map { if (it.id == doseId) it.copy(note = note, updatedAt = now) else it })
    }

    fun upsertMedicine(medicine: Medicine) = _state.update { s ->
        s.copy(medicines = s.medicines + (medicine.id to medicine.copy(updatedAt = clock())))
    }

    fun setInCabinet(medicineId: String, inCabinet: Boolean) = _state.update { s ->
        val m = s.medicines[medicineId] ?: return@update s
        s.copy(medicines = s.medicines + (m.id to m.copy(inCabinet = inCabinet, updatedAt = clock())))
    }

    /**
     * "Editar medicina": new name or strength. A new name looks its ingredients up again, so renaming
     * "Panadol" to "Panadol Antigripal" gets the antigripal's ingredients and warnings; a name the
     * data doesn't know keeps the ingredients it had.
     */
    fun editMedicine(medicineId: String, name: String, strength: String?) = _state.update { s ->
        val m = s.medicines[medicineId] ?: return@update s
        val newName = name.trim().ifEmpty { return@update s }
        val newStrength = strength?.trim()?.ifEmpty { null }
        if (newName == m.name && newStrength == m.strength) return@update s
        val ingredients = if (normalizeName(newName) == normalizeName(m.name)) m.ingredients
        else engine.ingredientsFor(newName).ifEmpty { m.ingredients }
        val edited = m.copy(name = newName, strength = newStrength, ingredients = ingredients, updatedAt = stamp(s, m.id))
        s.copy(medicines = s.medicines + (m.id to edited))
    }

    /** "+ Nueva medicina": saves it in the cabinet without logging a dose. Returns the saved copy. */
    fun addToCabinet(medicine: Medicine): Medicine {
        val existing = _state.value.medicines[medicine.id]
        val saved = (existing ?: if (medicine.id.startsWith(LEXICON_ID)) medicine.copy(id = newId()) else medicine)
            .copy(inCabinet = true, updatedAt = clock())
        _state.update { s -> s.copy(medicines = s.medicines + (saved.id to saved)) }
        return saved
    }

    fun updateSettings(change: (Settings) -> Settings) = _state.update { s ->
        s.copy(settings = change(s.settings).copy(updatedAt = clock()))
    }

    /** Folds in a copy from another device (see [JournalState.mergedWith]). */
    fun merge(remote: JournalState) = _state.update { it.mergedWith(remote) }

    /** Replaces everything, e.g. loading the example journal on the web. */
    fun reset(state: JournalState) {
        _state.value = state
    }

    /** The next planned dose that hasn't been logged yet (taken early or skipped doses don't count). */
    fun nextDose(now: LocalDateTime): ScheduledDose? {
        val s = _state.value
        return ScheduleCalculator.nextDose(s.cabinet, now) { ReminderPlanner.isHandled(s, it.medicine.id, it.at) }
    }

    companion object {
        const val LEXICON_ID = "lex:"

    }
}
