package com.ownpace.app.data

import com.ownpace.app.domain.Plan
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class PlanData(val plan: Plan, val logs: Map<String, RunLog>)

class Repository(private val dao: RunDao) {
    val data: Flow<PlanData> = combine(dao.logs(), dao.moves()) { logs, moves ->
        // Plans cannot be created yet: the app starts empty.
        val plan = Plan(LocalDate.now(), 0, emptyList())
            .withMoves(moves.associate { it.workoutId to LocalDate.parse(it.newDate) })
        PlanData(plan, logs.associateBy { it.workoutId })
    }

    suspend fun save(log: RunLog) = dao.save(log)
    suspend fun deleteLog(workoutId: String) = dao.deleteLog(workoutId)
    suspend fun move(workoutId: String, date: LocalDate) = dao.save(Move(workoutId, date.toString()))
    suspend fun move(moves: Map<String, LocalDate>) = dao.saveMoves(moves.map { Move(it.key, it.value.toString()) })
}
