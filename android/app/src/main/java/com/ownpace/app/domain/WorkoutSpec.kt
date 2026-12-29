package com.ownpace.app.domain

/** What defines a workout; [blocks] turns it into the steps that are run. */
data class WorkoutSpec(
    val kind: Kind,
    /** Target pace of the main part, in seconds per kilometre. */
    val pace: Int,
    /** Total distance for easy, long and race; distance of one repeat otherwise. */
    val meters: Int,
    val reps: Int = 1,
    val restSeconds: Int = 0,
    /** Easy and long runs: last part run at race pace. */
    val finishMeters: Int = 0,
    val warmupMeters: Int = 0,
    val cooldownMeters: Int = 0,
) {
    fun blocks(paces: Paces): List<Block> {
        fun main(vararg steps: Step, repeats: Int = 1) = Block(Section.MAIN, steps.toList(), repeats)
        fun framed(main: Block) = listOfNotNull(
            warmupMeters.takeIf { it > 0 }?.let { Block(Section.WARMUP, listOf(step(StepType.WARMUP, it, paces.easy))) },
            main,
            cooldownMeters.takeIf { it > 0 }?.let { Block(Section.COOLDOWN, listOf(step(StepType.COOLDOWN, it, paces.easy))) },
        )
        fun repeated(type: StepType): List<Block> {
            val rest = Step(StepType.REST, 0, 0, 0, 0, restSeconds).takeIf { restSeconds > 0 }
            return framed(Block(Section.MAIN, listOfNotNull(step(type, meters, pace), rest), reps))
        }
        return when (kind) {
            Kind.RACE -> listOf(main(step(StepType.RACE, meters, pace)))
            Kind.EASY, Kind.LONG -> {
                val type = if (kind == Kind.EASY) StepType.EASY else StepType.LONG
                if (finishMeters <= 0 || finishMeters >= meters) {
                    listOf(main(step(type, meters, pace)))
                } else {
                    listOf(
                        Block(Section.WARMUP, listOf(step(type, meters - finishMeters, pace))),
                        main(step(StepType.GOAL, finishMeters, paces.goal)),
                    )
                }
            }
            Kind.INTERVALS -> repeated(StepType.FAST)
            Kind.THRESHOLD -> repeated(StepType.THRESHOLD)
            Kind.RACE_PACE -> repeated(StepType.GOAL)
            // The downhill jog is the recovery.
            Kind.HILLS -> framed(
                main(step(StepType.UPHILL, meters, pace), step(StepType.DOWNHILL, meters, paces.easy), repeats = reps),
            )
        }
    }

    companion object {
        /** The easy pace changes along a plan: an edited workout keeps the one it was made with. */
        fun pacesOf(workout: Workout, paces: Paces): Paces {
            val gentle = setOf(StepType.EASY, StepType.LONG, StepType.WARMUP, StepType.COOLDOWN, StepType.DOWNHILL)
            return paces.copy(easy = workout.steps.firstOrNull { it.type in gentle }?.pace ?: paces.easy)
        }

        /** Reads back what defines an existing workout, to edit it. */
        fun from(workout: Workout): WorkoutSpec {
            fun meters(section: Section) = workout.blocks.filter { it.section == section }.sumOf { b -> b.steps.sumOf { it.meters } }
            val main = workout.blocks.first { it.section == Section.MAIN }
            val first = main.steps.first()
            return when (workout.kind) {
                Kind.RACE -> WorkoutSpec(workout.kind, first.pace, workout.meters)
                Kind.EASY, Kind.LONG -> WorkoutSpec(
                    workout.kind, workout.steps.first().pace, workout.meters,
                    finishMeters = workout.steps.filter { it.type == StepType.GOAL }.sumOf { it.meters },
                )
                else -> WorkoutSpec(
                    workout.kind, first.pace, first.meters, main.repeats,
                    restSeconds = main.steps.firstOrNull { it.type == StepType.REST }?.rest ?: 0,
                    warmupMeters = meters(Section.WARMUP),
                    cooldownMeters = meters(Section.COOLDOWN),
                )
            }
        }
    }

    /** A step with the pace range that suits its type. */
    private fun step(type: StepType, meters: Int, pace: Int): Step {
        val (faster, slower) = when (type) {
            StepType.EASY, StepType.LONG, StepType.WARMUP, StepType.COOLDOWN -> 15 to 15
            StepType.GOAL, StepType.RACE -> 3 to 2
            StepType.THRESHOLD -> 4 to 4
            StepType.FAST -> 7 to 8
            else -> 0 to 0
        }
        return Step(type, meters, pace, pace - faster, pace + slower)
    }
}
