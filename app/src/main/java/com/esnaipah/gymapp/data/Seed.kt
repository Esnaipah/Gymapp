package com.esnaipah.gymapp.data

import com.esnaipah.gymapp.data.db.ExerciseEntity
import com.esnaipah.gymapp.domain.Equipment
import com.esnaipah.gymapp.domain.Equipment.BARBELL
import com.esnaipah.gymapp.domain.Equipment.BODYWEIGHT
import com.esnaipah.gymapp.domain.Equipment.CABLE
import com.esnaipah.gymapp.domain.Equipment.DUMBBELL
import com.esnaipah.gymapp.domain.Equipment.MACHINE
import com.esnaipah.gymapp.domain.MuscleGroup
import com.esnaipah.gymapp.domain.MuscleGroup.ABS
import com.esnaipah.gymapp.domain.MuscleGroup.ADDUCTORS
import com.esnaipah.gymapp.domain.MuscleGroup.BACK
import com.esnaipah.gymapp.domain.MuscleGroup.BICEPS
import com.esnaipah.gymapp.domain.MuscleGroup.CALVES
import com.esnaipah.gymapp.domain.MuscleGroup.CHEST
import com.esnaipah.gymapp.domain.MuscleGroup.FOREARMS
import com.esnaipah.gymapp.domain.MuscleGroup.FULL_BODY
import com.esnaipah.gymapp.domain.MuscleGroup.GLUTES
import com.esnaipah.gymapp.domain.MuscleGroup.HAMSTRINGS
import com.esnaipah.gymapp.domain.MuscleGroup.QUADS
import com.esnaipah.gymapp.domain.MuscleGroup.SHOULDERS
import com.esnaipah.gymapp.domain.MuscleGroup.TRICEPS
import com.esnaipah.gymapp.domain.importer.ExerciseMatcher

/** Biblioteca inicial d'exercicis (català, castellà, grup, material). */
object Seed {
    private data class E(val ca: String, val es: String, val m: MuscleGroup, val eq: Equipment)

    private val list = listOf(
        // Pit
        E("Press de banca amb barra", "Press de banca con barra", CHEST, BARBELL),
        E("Press inclinat amb barra", "Press inclinado con barra", CHEST, BARBELL),
        E("Press de banca amb manuelles", "Press de banca con mancuernas", CHEST, DUMBBELL),
        E("Press inclinat amb manuelles", "Press inclinado con mancuernas", CHEST, DUMBBELL),
        E("Press de pit a màquina", "Press de pecho en máquina", CHEST, MACHINE),
        E("Press inclinat a màquina", "Press inclinado en máquina", CHEST, MACHINE),
        E("Contractora (pec deck)", "Contractora (peck deck)", CHEST, MACHINE),
        E("Obertures amb manuelles", "Aperturas con mancuernas", CHEST, DUMBBELL),
        E("Creuament de politges", "Cruce de poleas", CHEST, CABLE),
        E("Fons a paral·leles", "Fondos en paralelas", CHEST, BODYWEIGHT),
        E("Flexions", "Flexiones", CHEST, BODYWEIGHT),
        // Esquena
        E("Dominades", "Dominadas", BACK, BODYWEIGHT),
        E("Dominades supines", "Dominadas supinas", BACK, BODYWEIGHT),
        E("Jaló al pit", "Jalón al pecho", BACK, CABLE),
        E("Jaló amb agafada estreta", "Jalón agarre cerrado", BACK, CABLE),
        E("Rem amb barra", "Remo con barra", BACK, BARBELL),
        E("Rem amb manuella", "Remo con mancuerna", BACK, DUMBBELL),
        E("Rem a politja baixa", "Remo en polea baja", BACK, CABLE),
        E("Rem a màquina", "Remo en máquina", BACK, MACHINE),
        E("Rem en T", "Remo en T", BACK, MACHINE),
        E("Pullover a politja", "Pullover en polea", BACK, CABLE),
        E("Hiperextensions", "Hiperextensiones", BACK, BODYWEIGHT),
        // Espatlles
        E("Press militar amb barra", "Press militar con barra", SHOULDERS, BARBELL),
        E("Press d'espatlles amb manuelles", "Press de hombros con mancuernas", SHOULDERS, DUMBBELL),
        E("Press d'espatlles a màquina", "Press de hombros en máquina", SHOULDERS, MACHINE),
        E("Elevacions laterals", "Elevaciones laterales", SHOULDERS, DUMBBELL),
        E("Elevacions laterals a politja", "Elevaciones laterales en polea", SHOULDERS, CABLE),
        E("Posterior a màquina", "Posterior en máquina", SHOULDERS, MACHINE),
        E("Face pull", "Face pull", SHOULDERS, CABLE),
        // Bíceps
        E("Curl amb barra", "Curl con barra", BICEPS, BARBELL),
        E("Curl amb manuelles", "Curl con mancuernas", BICEPS, DUMBBELL),
        E("Curl martell", "Curl martillo", BICEPS, DUMBBELL),
        E("Curl Scott a màquina", "Curl Scott en máquina", BICEPS, MACHINE),
        E("Curl bayesià a politja", "Curl bayesian en polea", BICEPS, CABLE),
        // Tríceps
        E("Extensió de tríceps amb corda", "Extensión de tríceps con cuerda", TRICEPS, CABLE),
        E("Extensió de tríceps per sobre del cap", "Extensión de tríceps sobre la cabeza", TRICEPS, CABLE),
        E("Press francès", "Press francés", TRICEPS, BARBELL),
        E("Fons a banc", "Fondos en banco", TRICEPS, BODYWEIGHT),
        // Avantbraç
        E("Curl de canell", "Curl de muñeca", FOREARMS, DUMBBELL),
        // Cama
        E("Esquat amb barra", "Sentadilla con barra", QUADS, BARBELL),
        E("Esquat frontal", "Sentadilla frontal", QUADS, BARBELL),
        E("Hack squat", "Hack squat", QUADS, MACHINE),
        E("Premsa de cames", "Prensa de piernas", QUADS, MACHINE),
        E("Extensió de quàdriceps", "Extensión de cuádriceps", QUADS, MACHINE),
        E("Gambades", "Zancadas", QUADS, DUMBBELL),
        E("Esquat búlgar", "Sentadilla búlgara", QUADS, DUMBBELL),
        E("Pes mort", "Peso muerto", HAMSTRINGS, BARBELL),
        E("Pes mort romanès", "Peso muerto rumano", HAMSTRINGS, BARBELL),
        E("Pes mort amb barra hexagonal", "Peso muerto con barra hexagonal", HAMSTRINGS, BARBELL),
        E("Curl femoral estirat", "Curl femoral tumbado", HAMSTRINGS, MACHINE),
        E("Curl femoral assegut", "Curl femoral sentado", HAMSTRINGS, MACHINE),
        E("Hip thrust", "Hip thrust", GLUTES, BARBELL),
        E("Hip thrust a màquina", "Hip thrust en máquina", GLUTES, MACHINE),
        E("Abducció a màquina", "Abducción en máquina", GLUTES, MACHINE),
        E("Adducció a màquina", "Aducción en máquina", ADDUCTORS, MACHINE),
        E("Elevació de bessons dret", "Elevación de gemelos de pie", CALVES, MACHINE),
        E("Elevació de bessons assegut", "Elevación de gemelos sentado", CALVES, MACHINE),
        // Abdominals
        E("Crunch a politja", "Crunch en polea", ABS, CABLE),
        E("Planxa", "Plancha", ABS, BODYWEIGHT),
        E("Elevació de cames penjat", "Elevación de piernas colgado", ABS, BODYWEIGHT),
        E("Roda abdominal", "Rueda abdominal", ABS, Equipment.OTHER),
        E("Dragon flag", "Dragon flag", ABS, BODYWEIGHT),
        // Cos sencer
        E("Passeig del pagès", "Paseo del granjero", FULL_BODY, DUMBBELL),
    )

    fun exercises(): List<ExerciseEntity> = list.map {
        ExerciseEntity(
            nameCa = it.ca,
            nameEs = it.es,
            normName = ExerciseMatcher.normalize(it.ca),
            aliases = ExerciseMatcher.normalize(it.es),
            muscle = it.m.name,
            equipment = it.eq.name,
        )
    }
}
