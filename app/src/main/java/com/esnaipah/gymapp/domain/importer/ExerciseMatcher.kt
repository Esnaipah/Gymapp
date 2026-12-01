package com.esnaipah.gymapp.domain.importer

import com.esnaipah.gymapp.domain.Equipment
import com.esnaipah.gymapp.domain.MuscleGroup
import java.text.Normalizer

/** Normalització de noms i endevinació del grup muscular i del material. */
object ExerciseMatcher {

    /** "Hack-Squat  *" -> "hack squat"; treu accents, signes i espais repetits. */
    fun normalize(name: String): String {
        val noAccents = Normalizer.normalize(name, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return noAccents.lowercase()
            .replace(Regex("[^a-z0-9ºª°]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /** Neteja el nom tal com es mostrarà (sense espais sobrants ni asteriscs finals). */
    fun cleanDisplay(name: String): String =
        name.replace(Regex("\\s+"), " ").trim().trim('*', ' ').replaceFirstChar { it.uppercase() }

    // L'ordre importa: les regles més específiques primer.
    private val muscleRules: List<Pair<List<String>, MuscleGroup>> = listOf(
        listOf("curl femoral", "femoral", "isquio", "peso muerto", "pes mort", "rumano", "romanes", "good morning", "nordic") to MuscleGroup.HAMSTRINGS,
        listOf("extension de triceps", "extensio de triceps", "triceps", "press frances", "press frances", "jm press", "skull") to MuscleGroup.TRICEPS,
        listOf("hip thrust", "glute", "abduccion", "abduccio", "patada de gluteo", "puente", "pont de glutis") to MuscleGroup.GLUTES,
        listOf("aduccion", "adduccio") to MuscleGroup.ADDUCTORS,
        listOf("gemelo", "bessons", "talon", "pantorrilla", "calf", "soleo") to MuscleGroup.CALVES,
        listOf("cuadriceps", "quadriceps", "sentadilla", "esquat", "squat", "hack", "prensa", "premsa", "zancada", "gambada", "lunge", "bulgar", "step up", "sissy") to MuscleGroup.QUADS,
        listOf("elevaciones laterales", "elevacions laterals", "laterales", "laterals", "press militar", "hombro", "espatll", "posterior", "face pull", "pajaro", "ocell", "arnold", "deltoid", "frontal") to MuscleGroup.SHOULDERS,
        listOf("curl", "biceps", "bayesian", "scott", "martillo", "martell") to MuscleGroup.BICEPS,
        listOf("remo", "rem ", "jalon", "jalo", "dominada", "pull over", "pullover", "pulldown", "row", "espalda", "esquena", "encogimiento", "lumbar", "hiperextension") to MuscleGroup.BACK,
        listOf("press banca", "press plano", "press pla", "press inclinado", "press inclinat", "press declinado", "press medio", "pecho", "pit", "aperturas", "obertures", "peck", "pec deck", "contractora", "cruce", "crossover", "fondos", "fons", "flexiones", "flexions", "chest") to MuscleGroup.CHEST,
        listOf("abdom", "crunch", "plancha", "planxa", "dragon", "rueda", "roda abdominal", "elevacion de piernas", "elevacio de cames", "pallof", "oblicuo", "obliqu", "core", "hollow") to MuscleGroup.ABS,
        listOf("antebrazo", "avantbra", "muneca", "canell", "grip") to MuscleGroup.FOREARMS,
        listOf("granjero", "pages", "farmer", "burpee", "thruster", "clean", "kettlebell swing", "trineo", "sled") to MuscleGroup.FULL_BODY,
    )

    private val equipmentRules: List<Pair<List<String>, Equipment>> = listOf(
        listOf("polea", "politja", "cable", "cuerda", "corda", "jalon", "jalo", "crossover", "cruce", "pallof", "face pull") to Equipment.CABLE,
        listOf("maquina", "prensa", "premsa", "hack", "peck", "pec deck", "smith", "multipower", "hammer", "contractora", "scott", "abduccion", "aduccion", "abduccio", "adduccio") to Equipment.MACHINE,
        listOf("mancuerna", "manuella", "manuelles", "dumbbell", "granjero", "kettlebell") to Equipment.DUMBBELL,
        listOf("barra", "barbell", "hexagonal", "peso muerto", "pes mort", "sentadilla", "press banca", "hip thrust") to Equipment.BARBELL,
        listOf("dominada", "fondos", "fons", "dragon", "plancha", "planxa", "flexiones", "flexions", "crunch", "elevacion de piernas", "nordic") to Equipment.BODYWEIGHT,
    )

    fun guessMuscle(name: String): MuscleGroup {
        val n = " " + normalize(name) + " "
        return muscleRules.firstOrNull { (keys, _) -> keys.any { n.contains(it) } }?.second ?: MuscleGroup.OTHER
    }

    fun guessEquipment(name: String): Equipment {
        val n = " " + normalize(name) + " "
        return equipmentRules.firstOrNull { (keys, _) -> keys.any { n.contains(it) } }?.second ?: Equipment.OTHER
    }
}
