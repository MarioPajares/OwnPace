package com.ownpace.app.data

import com.ownpace.app.domain.Plan
import com.ownpace.app.domain.PlanText
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class PlanData(
    val plan: Plan,
    val logs: Map<String, RunLog>,
    /** Workouts moved to another day; also dates the results of earlier plans. */
    val moves: Map<String, LocalDate> = emptyMap(),
)

class Repository(private val dao: RunDao) {
    val data: Flow<PlanData> = combine(dao.plans(), dao.logs(), dao.moves()) { plans, logs, moves ->
        val dates = moves.associate { it.workoutId to LocalDate.parse(it.newDate) }
        val plan = plans.firstOrNull()?.let { PlanText.decode(it.text) } ?: Plan(LocalDate.now(), 0, emptyList())
        PlanData(plan.withMoves(dates), logs.associateBy { it.workoutId }, dates)
    }

    /** Replaces the current plan. */
    suspend fun savePlan(plan: Plan) = dao.save(StoredPlan(PlanText.encode(plan)))

    /** Removes the plan. What was already run is kept. */
    suspend fun cancelPlan() = dao.deletePlan()

    suspend fun save(log: RunLog) = dao.save(log)
    suspend fun deleteLog(workoutId: String) = dao.deleteLog(workoutId)
    suspend fun move(workoutId: String, date: LocalDate) = dao.save(Move(workoutId, date.toString()))
    suspend fun move(moves: Map<String, LocalDate>) = dao.saveMoves(moves.map { Move(it.key, it.value.toString()) })
}
