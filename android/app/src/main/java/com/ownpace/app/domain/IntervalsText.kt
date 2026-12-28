package com.ownpace.app.domain

/**
 * A workout in the Intervals.icu text format. "m" means minutes,
 * so metres are written "mtr".
 */
fun intervalsText(workout: Workout, header: (Section) -> String, cue: (StepType) -> String): String =
    workout.blocks.joinToString("\n\n") { block ->
        val title = header(block.section) + if (block.repeats > 1) " ${block.repeats}x" else ""
        val steps = block.steps.joinToString("\n") { step ->
            if (step.type == StepType.REST) return@joinToString "- ${cue(step.type)} ${step.rest}s intensity=rest"
            val distance = if (step.meters % 1000 == 0) "${step.meters / 1000}km" else "${step.meters}mtr"
            val intensity = when (step.type) {
                StepType.WARMUP -> "warmup"
                StepType.COOLDOWN -> "cooldown"
                StepType.JOG, StepType.DOWNHILL -> "recovery"
                StepType.FAST, StepType.THRESHOLD, StepType.HALF, StepType.UPHILL, StepType.RACE, StepType.STEADY -> "interval"
                else -> "active"
            }
            val target = if (step.type.byEffort) "" else " ${clock(step.fastest)}/km-${clock(step.slowest)}/km Pace"
            "- ${cue(step.type)} $distance$target intensity=$intensity"
        }
        "$title\n$steps"
    }
