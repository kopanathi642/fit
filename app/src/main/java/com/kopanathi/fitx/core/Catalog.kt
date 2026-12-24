package com.kopanathi.fitx.core

import com.kopanathi.fitx.core.Gear.*
import com.kopanathi.fitx.core.Limit.*

enum class Pattern(val label: String) {
    SQUAT("Squat"),
    LUNGE("Lunge"),
    HINGE("Hip hinge"),
    BRIDGE("Glutes"),
    CALF("Calves"),
    PUSH("Push"),
    PRESS("Shoulder press"),
    PULL("Pull"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    LATERAL("Side shoulders"),
    CORE_FRONT("Abs"),
    CORE_STABLE("Core stability"),
    CORE_ROTATE("Obliques"),
    BACK_EXT("Lower back"),
    CARDIO("Cardio"),
    WARM("Warm-up"),
    STRETCH("Stretch")
}

/** `id` is also the name of the movement in the 3D trainer (assets/trainer/moves.js). */
data class Exercise(
    val id: String,
    val name: String,
    val pattern: Pattern,
    val purpose: String,
    val primary: List<String>,
    val secondary: List<String> = emptyList(),
    val level: Int,
    val gear: Set<Gear> = emptySet(),
    val timed: Boolean = false,
    val range: IntRange,
    val rest: Int = 45,
    val repSeconds: Double = 3.5,
    val steps: List<String>,
    val mistakes: List<String>,
    val breathing: String,
    val easier: String? = null,
    val harder: String? = null,
    val noisy: Boolean = false,
    val avoid: Set<Limit> = emptySet(),
    val switchHalf: Boolean = false,
    val sideView: Boolean = true,
    val loaded: Boolean = false
) {
    val muscles get() = primary + secondary
    val difficulty get() = when (level) {
        1 -> "Easy"
        2 -> "Medium"
        else -> "Hard"
    }
}

object Catalog {
    val all: List<Exercise> = listOf(
        // ------------------------------------------------------------ legs and glutes
        Exercise(
            "squat", "Bodyweight squat", Pattern.SQUAT, "Builds strong legs and makes sitting, lifting and stairs easier.",
            listOf(
                "quads",
                "glutes"
            ),
            listOf("hamstrings", "abs_lower"), 1, range = 8..20, repSeconds = 3.9,
            steps = listOf(
                "Stand with feet shoulder-width apart, toes slightly out.",
                "Sit back and down as if there is a chair behind you.",
                "Keep your chest up and knees in line with your toes.",
                "Push through your whole foot to stand up."
            ),
            mistakes = listOf(
                "Knees falling inwards",
                "Heels lifting off the floor",
                "Stopping far above parallel"
            ),
            breathing = "Breathe in on the way down, out as you stand.", harder = "goblet_squat"
        ),
        Exercise(
            "sumo_squat", "Sumo squat", Pattern.SQUAT, "A wide squat that brings in the inner thighs.",
            listOf(
                "adductors",
                "quads"
            ),
            listOf("glutes"), 1, range = 8..18, repSeconds = 4.0,
            steps = listOf(
                "Take a wide stance and turn your toes out.",
                "Lower straight down with a tall chest.",
                "Push your knees out over your toes.",
                "Squeeze your thighs together as you stand."
            ),
            mistakes = listOf(
                "Leaning forward",
                "Knees caving in"
            ),
            breathing = "In on the way down, out on the way up.", easier = "squat",
            avoid = setOf(
                KNEE
            ),
            sideView = false
        ),
        Exercise(
            "goblet_squat", "Goblet squat", Pattern.SQUAT, "Adds weight to the squat while keeping your back upright.",
            listOf(
                "quads",
                "glutes"
            ),
            listOf(
                "abs_upper",
                "forearms"
            ),
            2, setOf(DUMBBELLS), range = 8..14, rest = 60, repSeconds = 4.0, loaded = true,
            steps = listOf(
                "Hold one dumbbell upright against your chest.",
                "Keep your elbows close and your chest up.",
                "Sit down between your hips.",
                "Drive up through your whole foot."
            ),
            mistakes = listOf(
                "Letting the weight pull you forward",
                "Knees falling inwards"
            ),
            breathing = "In on the way down, out as you stand.", easier = "squat", avoid = setOf(KNEE)
        ),
        Exercise(
            "wall_sit", "Wall sit", Pattern.SQUAT, "A quiet hold that builds leg endurance without moving the knees.",
            listOf(
                "quads"
            ),
            listOf("glutes"), 1, setOf(WALL), timed = true, range = 20..60, rest = 45,
            steps = listOf(
                "Lean your back flat against a wall.",
                "Slide down until your knees are at a right angle.",
                "Keep your feet flat, under your knees.",
                "Hold and keep breathing."
            ),
            mistakes = listOf(
                "Hands pushing on the thighs",
                "Holding your breath"
            ),
            breathing = "Slow, steady breaths the whole time.", avoid = setOf(KNEE)
        ),
        Exercise(
            "reverse_lunge", "Reverse lunge", Pattern.LUNGE, "Trains each leg on its own and improves balance.",
            listOf(
                "quads",
                "glutes"
            ),
            listOf("hamstrings"), 2, range = 8..20, repSeconds = 3.7,
            steps = listOf(
                "Stand tall with your hands on your hips.",
                "Step one foot straight back.",
                "Lower until both knees are bent to about 90 degrees.",
                "Push through the front heel to come back."
            ),
            mistakes = listOf(
                "Leaning forward",
                "Front heel lifting",
                "Steps that are too short"
            ),
            breathing = "In as you step back, out as you return.", easier = "squat", harder = "split_squat",
            avoid = setOf(
                KNEE
            )
        ),
        Exercise(
            "split_squat", "Split squat", Pattern.LUNGE, "Keeps one leg working for the whole set.",
            listOf(
                "quads",
                "glutes"
            ),
            listOf("adductors"), 2, range = 10..20, repSeconds = 3.7, switchHalf = true,
            steps = listOf(
                "Take a long step forward and stay there.",
                "Drop your back knee straight down.",
                "Keep your front foot flat and chest tall.",
                "Change legs halfway through the set."
            ),
            mistakes = listOf(
                "Bouncing at the bottom",
                "Front knee falling inwards"
            ),
            breathing = "In on the way down, out on the way up.", easier = "reverse_lunge", avoid = setOf(KNEE)
        ),
        Exercise(
            "side_lunge", "Side lunge", Pattern.LUNGE, "Works the inner and outer thighs that other leg moves miss.",
            listOf(
                "adductors",
                "abductors"
            ),
            listOf("quads", "glutes"), 2, range = 8..16, repSeconds = 3.7, sideView = false,
            steps = listOf(
                "Take a big step to one side.",
                "Sit your hips back over that foot.",
                "Keep the other leg straight.",
                "Push off the bent leg to come back."
            ),
            mistakes = listOf(
                "Bent knee moving past the toes",
                "Rounding the back"
            ),
            breathing = "In as you step out, out as you return.", easier = "squat", avoid = setOf(KNEE, ANKLE)
        ),
        Exercise(
            "glute_bridge", "Glute bridge", Pattern.BRIDGE, "Wakes up the glutes and supports the lower back.",
            listOf(
                "glutes"
            ),
            listOf("hamstrings", "lower_back"), 1, setOf(MAT), range = 10..20, rest = 40, repSeconds = 3.8,
            steps = listOf(
                "Lie on your back, knees bent, feet flat.",
                "Press through your heels and lift your hips.",
                "Make a straight line from shoulders to knees.",
                "Pause, squeeze, and lower slowly."
            ),
            mistakes = listOf(
                "Arching the lower back at the top",
                "Pushing through the toes"
            ),
            breathing = "Out as you lift, in as you lower."
        ),
        Exercise(
            "hip_hinge", "Hip hinge", Pattern.HINGE, "Teaches you to bend from the hips, the safest way to lift things.",
            listOf(
                "hamstrings",
                "glutes"
            ),
            listOf("lower_back"), 1, range = 10..18, repSeconds = 4.0,
            steps = listOf(
                "Stand with soft knees and hands on your hips.",
                "Push your hips straight back.",
                "Keep your back long and flat.",
                "Stop when you feel your hamstrings, then stand tall."
            ),
            mistakes = listOf(
                "Turning it into a squat",
                "Rounding the back"
            ),
            breathing = "In as you fold, out as you stand.", harder = "romanian_deadlift"
        ),
        Exercise(
            "romanian_deadlift", "Dumbbell Romanian deadlift", Pattern.HINGE, "Builds the whole back of the body.",
            listOf(
                "hamstrings",
                "glutes"
            ),
            listOf(
                "lower_back",
                "forearms"
            ),
            2, setOf(DUMBBELLS), range = 8..14, rest = 60, repSeconds = 4.1, loaded = true,
            steps = listOf(
                "Hold the dumbbells in front of your thighs.",
                "Push your hips back and slide the weights down your legs.",
                "Keep your back flat and knees soft.",
                "Squeeze your glutes to stand up."
            ),
            mistakes = listOf(
                "Rounding the back",
                "Weights drifting away from the legs",
                "Bending the knees too much"
            ),
            breathing = "In on the way down, out on the way up.", easier = "hip_hinge", avoid = setOf(LOWER_BACK)
        ),
        Exercise(
            "calf_raise", "Calf raise", Pattern.CALF, "Strengthens the calves and ankles.",
            listOf(
                "calves"
            ),
            emptyList(), 1, range = 12..25, rest = 30, repSeconds = 3.1,
            steps = listOf(
                "Stand tall with feet under your hips.",
                "Rise onto the balls of your feet.",
                "Pause at the top.",
                "Lower slowly until your heels touch."
            ),
            mistakes = listOf(
                "Bouncing",
                "Rolling onto the outside of the feet"
            ),
            breathing = "Out as you rise, in as you lower.", avoid = setOf(ANKLE)
        ),
        // ------------------------------------------------------------ push
        Exercise(
            "incline_pushup", "Incline push-up", Pattern.PUSH, "A friendlier push-up with your hands raised.",
            listOf(
                "chest_lower",
                "triceps"
            ),
            listOf("shoulders"), 1, setOf(BENCH), range = 6..15, rest = 50, repSeconds = 3.3,
            steps = listOf(
                "Place your hands on a stable bench or step.",
                "Make one straight line from head to heels.",
                "Lower your chest to the edge.",
                "Push the bench away from you."
            ),
            mistakes = listOf(
                "Hips sagging",
                "Elbows flaring straight out"
            ),
            breathing = "In on the way down, out as you push.", harder = "pushup", avoid = setOf(WRIST)
        ),
        Exercise(
            "knee_pushup", "Knee push-up", Pattern.PUSH, "Builds the strength you need for full push-ups.",
            listOf(
                "chest_lower",
                "triceps"
            ),
            listOf("shoulders"), 1, setOf(MAT), range = 6..15, rest = 50, repSeconds = 3.3,
            steps = listOf(
                "Kneel and place your hands under your shoulders.",
                "Keep a straight line from head to knees.",
                "Lower your chest between your hands.",
                "Push the floor away."
            ),
            mistakes = listOf(
                "Bending at the hips",
                "Half-range reps"
            ),
            breathing = "In on the way down, out as you push.", harder = "pushup", avoid = setOf(WRIST)
        ),
        Exercise(
            "pushup", "Push-up", Pattern.PUSH, "The classic for chest, arms and core together.",
            listOf(
                "chest_lower",
                "chest_upper",
                "triceps"
            ),
            listOf("shoulders", "abs_upper"), 2, setOf(MAT), range = 6..20, rest = 60, repSeconds = 3.3,
            steps = listOf(
                "Hands a little wider than your shoulders.",
                "Hold your body in one straight line.",
                "Lower until your elbows reach about 90 degrees.",
                "Push up without letting your hips drop."
            ),
            mistakes = listOf(
                "Hips sagging or lifting",
                "Only going halfway",
                "Head dropping forward"
            ),
            breathing = "In on the way down, out as you push.", easier = "knee_pushup", harder = "close_pushup",
            avoid = setOf(
                WRIST,
                SHOULDER
            )
        ),
        Exercise(
            "close_pushup", "Close-grip push-up", Pattern.TRICEPS, "Moves more of the work to the triceps.",
            listOf(
                "triceps"
            ),
            listOf("chest_upper", "shoulders"), 3, setOf(MAT), range = 5..15, rest = 60, repSeconds = 3.6,
            steps = listOf(
                "Hands just inside shoulder width.",
                "Keep your elbows close to your ribs.",
                "Lower with control.",
                "Press up until your arms are straight."
            ),
            mistakes = listOf(
                "Elbows drifting out",
                "Hips sagging"
            ),
            breathing = "In on the way down, out as you push.", easier = "knee_pushup",
            avoid = setOf(
                WRIST,
                SHOULDER
            )
        ),
        Exercise(
            "pike_pushup", "Pike push-up", Pattern.PRESS, "A shoulder press that needs no equipment.",
            listOf(
                "shoulders"
            ),
            listOf("triceps", "chest_upper"), 3, setOf(MAT), range = 5..12, rest = 60, repSeconds = 3.5,
            steps = listOf(
                "Start in a push-up and walk your feet in.",
                "Lift your hips high.",
                "Lower the top of your head towards the floor.",
                "Press back up through your shoulders."
            ),
            mistakes = listOf(
                "Turning it into a flat push-up",
                "Elbows flaring wide"
            ),
            breathing = "In on the way down, out as you press.", easier = "shoulder_tap",
            avoid = setOf(
                WRIST,
                SHOULDER,
                NECK
            )
        ),
        Exercise(
            "shoulder_press", "Dumbbell shoulder press", Pattern.PRESS, "Builds round, strong shoulders.",
            listOf(
                "shoulders"
            ),
            listOf(
                "triceps",
                "traps"
            ),
            2, setOf(DUMBBELLS), range = 8..14, rest = 60, repSeconds = 3.5, sideView = false, loaded = true,
            steps = listOf(
                "Hold the dumbbells at shoulder height.",
                "Brace your stomach and stand tall.",
                "Press straight up until your arms are long.",
                "Lower slowly to your shoulders."
            ),
            mistakes = listOf(
                "Leaning back",
                "Pressing one arm faster than the other"
            ),
            breathing = "Out as you press, in as you lower.", easier = "lateral_raise",
            avoid = setOf(
                SHOULDER,
                NECK
            )
        ),
        Exercise(
            "lateral_raise", "Dumbbell lateral raise", Pattern.LATERAL, "Widens the shoulders.",
            listOf(
                "shoulders"
            ),
            listOf(
                "traps"
            ),
            1, setOf(DUMBBELLS), range = 10..16, rest = 45, repSeconds = 3.6, sideView = false, loaded = true,
            steps = listOf(
                "Stand tall with the weights by your sides.",
                "Lift your arms out to the sides.",
                "Stop at shoulder height.",
                "Lower slowly."
            ),
            mistakes = listOf(
                "Swinging the body",
                "Lifting above shoulder height"
            ),
            breathing = "Out as you lift, in as you lower.", avoid = setOf(SHOULDER)
        ),
        Exercise(
            "triceps_extension", "Overhead triceps extension", Pattern.TRICEPS, "Isolates the back of the arms.",
            listOf(
                "triceps"
            ),
            emptyList(), 2, setOf(DUMBBELLS), range = 10..15, rest = 45, repSeconds = 3.7, loaded = true,
            steps = listOf(
                "Hold one dumbbell overhead with both hands.",
                "Keep your elbows pointing forward.",
                "Bend your elbows to lower the weight behind your head.",
                "Straighten your arms fully."
            ),
            mistakes = listOf(
                "Elbows flaring out",
                "Arching the back"
            ),
            breathing = "In as you lower, out as you extend.", easier = "knee_pushup", avoid = setOf(SHOULDER, NECK)
        ),
        // ------------------------------------------------------------ pull
        Exercise(
            "row", "Bent-over dumbbell row", Pattern.PULL, "Strengthens the back and improves posture.",
            listOf(
                "lats",
                "traps"
            ),
            listOf(
                "biceps",
                "lower_back"
            ),
            2, setOf(DUMBBELLS), range = 8..14, rest = 60, repSeconds = 3.4, loaded = true,
            steps = listOf(
                "Hinge forward with a flat back.",
                "Let the weights hang under your shoulders.",
                "Pull your elbows back past your ribs.",
                "Squeeze your shoulder blades, then lower."
            ),
            mistakes = listOf(
                "Standing up as you pull",
                "Shrugging the shoulders"
            ),
            breathing = "Out as you pull, in as you lower.", easier = "superman", avoid = setOf(LOWER_BACK)
        ),
        Exercise(
            "curl", "Dumbbell curl", Pattern.BICEPS, "Builds the front of the arms.",
            listOf(
                "biceps"
            ),
            listOf(
                "forearms"
            ),
            1, setOf(DUMBBELLS), range = 8..15, rest = 45, repSeconds = 3.6, sideView = false, loaded = true,
            steps = listOf(
                "Stand tall, palms facing forward.",
                "Keep your elbows by your sides.",
                "Curl the weights towards your shoulders.",
                "Lower slowly until your arms are straight."
            ),
            mistakes = listOf(
                "Swinging the body",
                "Elbows moving forward"
            ),
            breathing = "Out as you curl, in as you lower."
        ),
        Exercise(
            "hammer_curl", "Hammer curl", Pattern.BICEPS, "Works the biceps and forearms together.",
            listOf(
                "biceps",
                "forearms"
            ),
            emptyList(), 1,
            setOf(
                DUMBBELLS
            ),
            range = 8..15, rest = 45, repSeconds = 3.6, sideView = false, loaded = true,
            steps = listOf(
                "Hold the dumbbells with palms facing each other.",
                "Keep your elbows by your sides.",
                "Lift without turning your hands.",
                "Lower slowly."
            ),
            mistakes = listOf(
                "Swinging the weights",
                "Stopping halfway down"
            ),
            breathing = "Out as you lift, in as you lower."
        ),
        Exercise(
            "superman", "Superman", Pattern.BACK_EXT, "Strengthens the muscles that hold your back upright.",
            listOf(
                "lower_back",
                "traps"
            ),
            listOf("glutes", "lats"), 1, setOf(MAT), range = 8..15, rest = 40, repSeconds = 3.7,
            steps = listOf(
                "Lie face down with your arms forward.",
                "Lift your arms, chest and legs together.",
                "Pause for a moment at the top.",
                "Lower slowly."
            ),
            mistakes = listOf(
                "Jerking up",
                "Bending the neck back"
            ),
            breathing = "Out as you lift, in as you lower.", easier = "bird_dog", avoid = setOf(LOWER_BACK, NECK)
        ),
        // ------------------------------------------------------------ core
        Exercise(
            "plank", "Forearm plank", Pattern.CORE_STABLE, "Trains your core to protect your spine.",
            listOf(
                "abs_upper",
                "abs_lower"
            ),
            listOf("obliques", "shoulders"), 1, setOf(MAT), timed = true, range = 15..60, rest = 40,
            steps = listOf(
                "Place your elbows under your shoulders.",
                "Make a straight line from head to heels.",
                "Squeeze your stomach and glutes.",
                "Look at the floor and breathe."
            ),
            mistakes = listOf(
                "Hips sagging",
                "Hips too high",
                "Holding your breath"
            ),
            breathing = "Slow, steady breaths.", easier = "bird_dog", harder = "side_plank", avoid = setOf(SHOULDER)
        ),
        Exercise(
            "side_plank", "Side plank", Pattern.CORE_ROTATE, "Strengthens the sides of your waist.",
            listOf(
                "obliques"
            ),
            listOf(
                "shoulders",
                "hips"
            ),
            2, setOf(MAT), timed = true, range = 20..60, rest = 45, switchHalf = true, sideView = false,
            steps = listOf(
                "Lie on one side with your elbow under your shoulder.",
                "Lift your hips off the floor.",
                "Keep your body in one line.",
                "Change sides halfway."
            ),
            mistakes = listOf(
                "Hips dropping",
                "Rolling forward"
            ),
            breathing = "Slow, steady breaths.", easier = "plank", avoid = setOf(SHOULDER)
        ),
        Exercise(
            "crunch", "Crunch", Pattern.CORE_FRONT, "Targets the upper abs.",
            listOf(
                "abs_upper"
            ),
            listOf("abs_lower"), 1, setOf(MAT), range = 10..25, rest = 35, repSeconds = 3.4,
            steps = listOf(
                "Lie on your back with your knees bent.",
                "Rest your fingers beside your head.",
                "Curl your shoulders off the floor.",
                "Lower slowly without relaxing."
            ),
            mistakes = listOf(
                "Pulling on the neck",
                "Using momentum"
            ),
            breathing = "Out as you curl up, in as you lower.", easier = "dead_bug", avoid = setOf(NECK, LOWER_BACK)
        ),
        Exercise(
            "dead_bug", "Dead bug", Pattern.CORE_FRONT, "Works the deep core without straining the back.",
            listOf(
                "abs_lower"
            ),
            listOf("abs_upper", "hips"), 1, setOf(MAT), range = 8..20, rest = 35, repSeconds = 3.8,
            steps = listOf(
                "Lie on your back, arms up and knees over your hips.",
                "Press your lower back into the floor.",
                "Lower the opposite arm and leg.",
                "Return and change sides."
            ),
            mistakes = listOf(
                "Lower back lifting",
                "Moving too fast"
            ),
            breathing = "Out as you reach, in as you return."
        ),
        Exercise(
            "bird_dog", "Bird dog", Pattern.CORE_STABLE, "Improves balance and protects the lower back.",
            listOf(
                "lower_back",
                "abs_lower"
            ),
            listOf("glutes", "shoulders"), 1, setOf(MAT), range = 8..16, rest = 35, repSeconds = 3.8,
            steps = listOf(
                "Start on your hands and knees.",
                "Reach the opposite arm and leg out.",
                "Keep your hips level.",
                "Pause, then change sides."
            ),
            mistakes = listOf(
                "Hips twisting",
                "Leg lifted too high"
            ),
            breathing = "Out as you reach, in as you return.", harder = "plank", avoid = setOf(WRIST)
        ),
        Exercise(
            "russian_twist", "Seated twist", Pattern.CORE_ROTATE, "Trains the waist to rotate with control.",
            listOf(
                "obliques"
            ),
            listOf("abs_upper"), 2, setOf(MAT), range = 12..30, rest = 40, repSeconds = 1.9, sideView = false,
            steps = listOf(
                "Sit with your knees bent and lean back slightly.",
                "Hold your hands together at your chest.",
                "Turn your ribs to one side, then the other.",
                "Keep your chest open."
            ),
            mistakes = listOf(
                "Rounding the back",
                "Only moving the arms"
            ),
            breathing = "Out on each turn.", easier = "dead_bug", avoid = setOf(LOWER_BACK)
        ),
        Exercise(
            "shoulder_tap", "Plank shoulder tap", Pattern.CORE_STABLE, "Adds a balance challenge to the plank.",
            listOf(
                "abs_upper",
                "obliques"
            ),
            listOf(
                "shoulders",
                "chest_upper"
            ),
            2, setOf(MAT), range = 10..24, rest = 45, repSeconds = 1.9, sideView = false,
            steps = listOf(
                "Start at the top of a push-up.",
                "Set your feet a little wider.",
                "Tap one shoulder with the opposite hand.",
                "Keep your hips still."
            ),
            mistakes = listOf(
                "Hips rocking",
                "Rushing"
            ),
            breathing = "Breathe out on each tap.", easier = "plank", avoid = setOf(WRIST, SHOULDER)
        ),
        // ------------------------------------------------------------ cardio
        Exercise(
            "jumping_jack", "Jumping jacks", Pattern.CARDIO, "Raises your heart rate and warms the whole body.",
            listOf(
                "calves",
                "shoulders"
            ),
            listOf(
                "abductors",
                "adductors"
            ),
            1, range = 20..50, rest = 30, repSeconds = 1.15, noisy = true, sideView = false,
            steps = listOf(
                "Stand tall with your arms by your sides.",
                "Jump your feet out and lift your arms.",
                "Jump back to the start.",
                "Land softly."
            ),
            mistakes = listOf(
                "Landing hard",
                "Arms only going halfway"
            ),
            breathing = "Keep a steady rhythm.", easier = "march", avoid = setOf(KNEE, ANKLE, SHOULDER)
        ),
        Exercise(
            "high_knees", "High knees", Pattern.CARDIO, "Fast footwork for stamina.",
            listOf(
                "hips",
                "quads"
            ),
            listOf("calves", "abs_lower"), 2, range = 20..60, rest = 30, repSeconds = .5, noisy = true,
            steps = listOf(
                "Run on the spot.",
                "Lift each knee to hip height.",
                "Pump your arms.",
                "Stay light on your feet."
            ),
            mistakes = listOf(
                "Leaning back",
                "Knees staying low"
            ),
            breathing = "Short, steady breaths.", easier = "march", avoid = setOf(KNEE, ANKLE)
        ),
        Exercise(
            "mountain_climber", "Mountain climbers", Pattern.CARDIO, "Cardio and core in one move.",
            listOf(
                "abs_lower",
                "hips"
            ),
            listOf("shoulders", "chest_upper"), 2, setOf(MAT), range = 16..40, rest = 40, repSeconds = 1.0,
            steps = listOf(
                "Start at the top of a push-up.",
                "Drive one knee towards your chest.",
                "Switch legs quickly.",
                "Keep your hips low."
            ),
            mistakes = listOf(
                "Hips lifting",
                "Bouncing on the toes"
            ),
            breathing = "Breathe in a quick rhythm.", easier = "march", avoid = setOf(WRIST, SHOULDER)
        ),
        // ------------------------------------------------------------ warm-up and cool-down
        Exercise(
            "march", "March on the spot", Pattern.WARM, "A gentle, quiet start.",
            listOf(
                "hips"
            ),
            listOf(
                "quads"
            ),
            1, timed = true, range = 30..60, rest = 0,
            steps = listOf(
                "Stand tall.",
                "Lift one knee, then the other.",
                "Swing your arms."
            ),
            mistakes = listOf("Leaning back"), breathing = "Breathe normally."
        ),
        Exercise(
            "arm_circles", "Arm circles", Pattern.WARM, "Loosens the shoulders.",
            listOf(
                "shoulders"
            ),
            listOf(
                "traps"
            ),
            1, timed = true, range = 20..40, rest = 0, sideView = false,
            steps = listOf(
                "Hold your arms out to the sides.",
                "Draw smooth circles.",
                "Make them a little bigger each time."
            ),
            mistakes = listOf("Shrugging the shoulders"), breathing = "Breathe normally."
        ),
        Exercise(
            "side_bend", "Side bends", Pattern.WARM, "Opens the ribs and waist.",
            listOf(
                "obliques"
            ),
            listOf(
                "lats"
            ),
            1, timed = true, range = 25..40, rest = 0, sideView = false,
            steps = listOf(
                "Reach one arm overhead.",
                "Lean gently to the other side.",
                "Come back up and change arms."
            ),
            mistakes = listOf("Leaning forward"), breathing = "Out as you lean, in as you rise."
        ),
        Exercise(
            "forward_fold", "Forward fold", Pattern.STRETCH, "Lengthens the back of the legs.",
            listOf(
                "hamstrings"
            ),
            listOf(
                "lower_back",
                "calves"
            ),
            1, timed = true, range = 25..45, rest = 0,
            steps = listOf(
                "Stand tall and soften your knees.",
                "Fold forward from the hips.",
                "Let your arms and head hang."
            ),
            mistakes = listOf(
                "Bouncing",
                "Locking the knees"
            ),
            breathing = "Long, slow breaths out.", avoid = setOf(LOWER_BACK)
        ),
        Exercise(
            "quad_stretch", "Standing quad stretch", Pattern.STRETCH, "Stretches the front of the thighs.",
            listOf(
                "quads"
            ),
            listOf(
                "hips"
            ),
            1, timed = true, range = 30..50, rest = 0, switchHalf = true,
            steps = listOf(
                "Stand on one leg. Hold a wall if you need to.",
                "Bring your heel towards your hip.",
                "Keep your knees close.",
                "Change legs halfway."
            ),
            mistakes = listOf("Arching the back"), breathing = "Slow breaths.", avoid = setOf(KNEE)
        ),
        Exercise(
            "chest_stretch", "Chest opener", Pattern.STRETCH, "Opens the chest after pushing or sitting.",
            listOf(
                "chest_upper",
                "chest_lower"
            ),
            listOf(
                "shoulders"
            ),
            1, timed = true, range = 20..40, rest = 0,
            steps = listOf(
                "Reach your hands behind you.",
                "Lift your chest.",
                "Draw your shoulders back."
            ),
            mistakes = listOf("Pushing the head forward"), breathing = "Breathe into your chest."
        ),
        Exercise(
            "cobra", "Cobra stretch", Pattern.STRETCH, "Stretches the stomach and front of the hips.",
            listOf(
                "abs_upper",
                "abs_lower"
            ),
            listOf(
                "hips"
            ),
            1,
            setOf(
                MAT
            ),
            timed = true, range = 25..45, rest = 0,
            steps = listOf(
                "Lie face down with your hands by your chest.",
                "Lift your chest gently.",
                "Keep your hips on the floor."
            ),
            mistakes = listOf(
                "Pushing up too high"
            ),
            breathing = "In as you lift, out as you lower.", avoid = setOf(LOWER_BACK, WRIST)
        ),
        Exercise(
            "hip_flexor_stretch", "Hip flexor stretch", Pattern.STRETCH, "Eases tight hips from sitting.",
            listOf(
                "hips"
            ),
            listOf(
                "quads"
            ),
            1,
            setOf(
                MAT
            ),
            timed = true, range = 30..50, rest = 0, switchHalf = true,
            steps = listOf(
                "Kneel with one foot in front.",
                "Tuck your hips under.",
                "Shift forward until you feel the stretch.",
                "Change sides halfway."
            ),
            mistakes = listOf("Arching the back"), breathing = "Slow breaths.", avoid = setOf(KNEE)
        )
    )
    private val byId = all.associateBy { it.id }

    operator fun get(id: String): Exercise? = byId[id]

    fun need(id: String): Exercise = byId.getValue(id)

    /** Library sections, as the muscle map and filters show them. */
    val muscleNames = linkedMapOf(
        "chest_upper" to "Upper chest", "chest_lower" to "Lower chest", "lats" to "Lats", "traps" to "Traps",
        "shoulders" to "Shoulders", "biceps" to "Biceps", "triceps" to "Triceps", "forearms" to "Forearms",
        "quads" to "Quadriceps", "hamstrings" to "Hamstrings", "glutes" to "Glutes", "calves" to "Calves",
        "hips" to "Hips", "adductors" to "Inner thighs", "abductors" to "Outer thighs",
        "abs_upper" to "Upper abs", "abs_lower" to "Lower abs", "obliques" to "Obliques", "lower_back" to "Lower back"
    )

    fun forMuscle(m: String) = all.filter { m in it.primary } + all.filter { m in it.secondary && m !in it.primary }

    fun usable(e: Exercise, p: Profile, noGear: Boolean = false, quiet: Boolean = p.quiet): Boolean {
        val have = if (noGear) p.gear intersect setOf(
            MAT,
            WALL
        ) else if (p.place == Place.GYM) Gear.values().toSet() else p.gear
        return have.containsAll(e.gear) && e.avoid.none { it in p.limits } && !(quiet && e.noisy)
    }
}
