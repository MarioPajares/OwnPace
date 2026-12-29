package com.ownpace.app.domain

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * The plan as text, one record per line, so it can be stored in a single database column.
 * P plan, C course, A the answers it was built from, W workout, B block and S step; each record belongs to the one above it.
 */
object PlanText {
    fun encode(plan: Plan): String = buildString {
        val paces = plan.paces?.run { "|$easy|$threshold|$interval|$goal" }.orEmpty()
        appendLine("P|${plan.start}|${plan.weeks}|${clean(plan.name)}$paces")
        plan.course?.run { appendLine("C|$terrain|$climbPerKm|$hill|$altitude") }
        plan.settings?.run {
            val days = available.sorted().joinToString(",")
            appendLine(
                "A|$target|$raceDate|$reference|$referenceSeconds|$from|$days|$longRun|$runs|" +
                    "${fitness.weeklyKm ?: ""}|${fitness.longestKm ?: ""}|${fitness.goalSeconds ?: ""}|" +
                    "${fitness.injured}|$volumeSince|$markSince",
            )
        }
        plan.workouts.forEach { w ->
            appendLine("W|${w.id}|${w.date}|${w.week}|${w.kind}")
            w.blocks.forEach { b ->
                appendLine("B|${b.section}|${b.repeats}")
                b.steps.forEach { appendLine("S|${it.type}|${it.meters}|${it.pace}|${it.fastest}|${it.slowest}|${it.rest}") }
            }
        }
    }

    fun decode(text: String): Plan {
        val rows = text.lines().filter { it.isNotEmpty() }.map { it.split('|') }
        /** Splits rows into groups, each starting at a row of the given type. */
        fun groups(rows: List<List<String>>, type: String): List<List<List<String>>> {
            val starts = rows.indices.filter { rows[it][0] == type }
            return starts.mapIndexed { i, from -> rows.subList(from, starts.getOrElse(i + 1) { rows.size }) }
        }
        val head = rows.first()
        val workouts = groups(rows.drop(1), "W").map { group ->
            val (_, id, date, week, kind) = group.first()
            val blocks = groups(group.drop(1), "B").map { block ->
                val steps = block.drop(1).map {
                    Step(StepType.valueOf(it[1]), it[2].toInt(), it[3].toInt(), it[4].toInt(), it[5].toInt(), it[6].toInt())
                }
                Block(Section.valueOf(block.first()[1]), steps, block.first()[2].toInt())
            }
            Workout(id, LocalDate.parse(date), week.toInt(), Kind.valueOf(kind), blocks)
        }
        val paces = if (head.size < 8) null else Paces(head[4].toInt(), head[5].toInt(), head[6].toInt(), head[7].toInt())
        val c = rows.firstOrNull { it[0] == "C" }
        val course = c?.let { Course(Terrain.valueOf(it[1]), it[2].toInt(), it[3].toDouble(), it.getOrNull(4)?.toDouble() ?: 1.0) }
        val settings = rows.firstOrNull { it[0] == "A" }?.let {
            PlanSettings(
                RaceDistance.valueOf(it[1]), LocalDate.parse(it[2]), RaceDistance.valueOf(it[3]), it[4].toInt(),
                LocalDate.parse(it[5]), it[6].split(',').map(DayOfWeek::valueOf).toSet(), DayOfWeek.valueOf(it[7]),
                it[8].toInt(),
                Fitness(it[9].toIntOrNull(), it[10].toIntOrNull(), it[11].toIntOrNull(), it[12].toBoolean()),
                LocalDate.parse(it[13]), LocalDate.parse(it[14]),
            )
        }
        return Plan(LocalDate.parse(head[1]), head[2].toInt(), workouts, head[3], paces, course, settings)
    }

    private fun clean(name: String) = name.replace('|', ' ').replace('\n', ' ').trim()
}
