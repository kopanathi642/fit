package com.kopanathi.fitx.core

enum class Lang(val label: String, val tag: String) {
    EN(
        "English",
        "en-IN"
    ),
    HI("हिन्दी", "hi-IN"),
    TE("తెలుగు", "te-IN")
}

enum class Style(val label: String, val rate: Float, val pitch: Float) {
    FRIENDLY("Friendly", 1.0f, 1.03f),
    CALM("Calm", .90f, .96f),
    ENERGETIC("Energetic", 1.10f, 1.08f)
}

/** Everything the coach says. {name}, {ex}, {n} and {t} are filled in. */
enum class Say(val en: List<String>, val hi: String, val te: String) {
    MORNING(
        listOf("Good morning, {name}. Ready for today's workout?"),
        "सुप्रभात, {name}. आज की कसरत के लिए तैयार हैं?",
        "శుభోదయం, {name}. ఈరోజు వ్యాయామానికి సిద్ధమా?"
    ),
    AFTERNOON(
        listOf("Good afternoon, {name}. Let's make today count."),
        "नमस्ते, {name}. चलिए आज की कसरत शुरू करते हैं।",
        "నమస్తే, {name}. ఈరోజు వ్యాయామం మొదలు పెడదాం."
    ),
    EVENING(
        listOf("Good evening, {name}. Ready to train?"),
        "शुभ संध्या, {name}. कसरत के लिए तैयार हैं?",
        "శుభ సాయంత్రం, {name}. వ్యాయామానికి సిద్ధమా?"
    ),
    NOBODY(
        listOf("I can't see you yet. Step into the picture."),
        "आप दिख नहीं रहे हैं। कैमरे के सामने आइए।",
        "మీరు కనిపించడం లేదు. కెమెరా ముందుకు రండి."
    ),
    STEP_BACK(
        listOf("Take a step back so I can see your whole body."),
        "थोड़ा पीछे हटिए, ताकि पूरा शरीर दिखे।",
        "కొంచెం వెనక్కి వెళ్ళండి, మీ శరీరం మొత్తం కనిపించాలి."
    ),
    COME_CLOSER(listOf("Come a little closer."), "थोड़ा पास आइए।", "కొంచెం దగ్గరగా రండి."),
    SHOW_LEGS(
        listOf("I can't see your legs clearly. Step back or tilt the phone down."),
        "आपके पैर साफ़ नहीं दिख रहे। थोड़ा पीछे हटिए।",
        "మీ కాళ్ళు సరిగ్గా కనిపించడం లేదు. కొంచెం వెనక్కి వెళ్ళండి."
    ),
    SHOW_ARMS(
        listOf("I can't see your arms clearly. Step back a little."),
        "आपके हाथ साफ़ नहीं दिख रहे। थोड़ा पीछे हटिए।",
        "మీ చేతులు సరిగ్గా కనిపించడం లేదు. కొంచెం వెనక్కి వెళ్ళండి."
    ),
    TURN_SIDE(
        listOf("Turn sideways to the camera, please."),
        "कैमरे की तरफ़ अपनी साइड कीजिए।",
        "కెమెరాకు పక్కగా తిరగండి."
    ),
    FACE_ME(listOf("Turn to face the camera, please."), "कैमरे की ओर मुँह कीजिए।", "కెమెరా వైపు తిరగండి."),
    CENTRE(listOf("Move to the middle of the picture."), "तस्वीर के बीच में आइए।", "మధ్యలోకి రండి."),
    SEEN(
        listOf("Perfect. I can see you clearly."),
        "बहुत बढ़िया। आप साफ़ दिख रहे हैं।",
        "చాలా బాగుంది. మీరు స్పష్టంగా కనిపిస్తున్నారు."
    ),
    WARM(
        listOf("Let's begin with a gentle warm-up. First, {ex}."),
        "चलिए हल्के वार्म-अप से शुरू करते हैं। पहले, {ex}।",
        "తేలికపాటి వార్మప్‌తో మొదలు పెడదాం. ముందుగా, {ex}."
    ),
    THEN(listOf("Now, {ex}."), "अब, {ex}।", "ఇప్పుడు, {ex}."),
    DEMO(
        listOf("Watch me first. This is the {ex}.", "Here is the {ex}. Watch how I move."),
        "पहले मुझे देखिए। यह है {ex}।",
        "ముందు నన్ను చూడండి. ఇది {ex}."
    ),
    PRACTICE(
        listOf("Now try one slow repetition with me."),
        "अब मेरे साथ एक बार धीरे-धीरे कीजिए।",
        "ఇప్పుడు నాతో పాటు నెమ్మదిగా ఒకసారి చేయండి."
    ),
    PRACTICE_OK(
        listOf("That's it. Let's start the set."),
        "बिल्कुल सही। अब सेट शुरू करते हैं।",
        "సరిగ్గా చేశారు. ఇప్పుడు సెట్ మొదలు పెడదాం."
    ),
    SET(
        listOf("Set {n}. {t} repetitions. Begin when you're ready."),
        "सेट {n}. {t} बार कीजिए। शुरू कीजिए।",
        "సెట్ {n}. {t} సార్లు చేయండి. మొదలు పెట్టండి."
    ),
    HOLD(listOf("Hold for {t} seconds. Begin."), "{t} सेकंड तक रुकिए। शुरू।", "{t} సెకన్లు అలాగే ఉండండి. మొదలు."),
    HALF(
        listOf("Halfway there. Keep breathing."),
        "आधा हो गया। साँस लेते रहिए।",
        "సగం పూర్తయింది. శ్వాస తీసుకుంటూ ఉండండి."
    ),
    THREE(
        listOf("Three repetitions remaining. Maintain your pace.", "Three more. You've got this."),
        "बस तीन और। अपनी गति बनाए रखिए।",
        "ఇంకా మూడు మాత్రమే. అదే వేగంతో కొనసాగించండి."
    ),
    LAST(listOf("Last one."), "आख़िरी बार।", "చివరిది."),
    SET_DONE(
        listOf(
            "Excellent work. Take a short break.",
            "Strong set. Rest for a moment.",
            "Well done. Catch your breath."
        ),
        "शानदार। थोड़ा आराम कीजिए।",
        "అద్భుతం. కొంచెం విశ్రాంతి తీసుకోండి."
    ),
    REST_END(
        listOf("Ten seconds. Get ready."),
        "दस सेकंड बाक़ी। तैयार हो जाइए।",
        "పది సెకన్లు ఉన్నాయి. సిద్ధంగా ఉండండి."
    ),
    NEXT(listOf("Next is the {ex}."), "अगली कसरत है {ex}।", "తర్వాతి వ్యాయామం {ex}."),
    COOL(
        listOf("Main work done. Let's cool down with the {ex}."),
        "मुख्य कसरत पूरी हुई। अब {ex} से शरीर को आराम देते हैं।",
        "ముఖ్యమైన వ్యాయామం పూర్తయింది. ఇప్పుడు {ex} తో శరీరానికి విశ్రాంతి ఇద్దాం."
    ),
    FINISH(
        listOf("Workout complete. Great work today, {name}."),
        "कसरत पूरी हुई। बहुत अच्छा किया, {name}.",
        "వ్యాయామం పూర్తయింది. చాలా బాగా చేశారు, {name}."
    ),
    PAUSED(listOf("Paused. Take your time."), "रुक गए हैं। आराम से।", "ఆపాము. తొందర లేదు."),
    RESUMED(listOf("Let's continue."), "चलिए, आगे बढ़ते हैं।", "కొనసాగిద్దాం."),
    LOST(
        listOf("I can't see you well, so I've stopped counting."),
        "आप ठीक से दिख नहीं रहे, इसलिए गिनती रुकी है।",
        "మీరు సరిగ్గా కనిపించడం లేదు, అందుకే లెక్కింపు ఆగింది."
    ),
    FIXED(
        listOf("Perfect, that movement looks better.", "Yes, that's much better."),
        "बढ़िया, अब बिल्कुल ठीक है।",
        "బాగుంది, ఇప్పుడు సరిగ్గా ఉంది."
    ),
    SWITCH(listOf("Switch sides."), "अब दूसरी तरफ़।", "ఇప్పుడు రెండో వైపు."),
    MANUAL(
        listOf("Do the set, then enter how many you did."),
        "सेट पूरा कीजिए, फिर गिनती लिख दीजिए।",
        "సెట్ పూర్తి చేసి, ఎన్ని సార్లు చేశారో నమోదు చేయండి."
    ),
    DEEPER(listOf("Go a little lower.", "Just a little deeper."), "थोड़ा और नीचे जाइए।", "ఇంకొంచెం కిందికి వెళ్ళండి."),
    KNEES_OUT(
        listOf("Push your knees out, in line with your toes."),
        "घुटनों को पंजों की सीध में बाहर रखिए।",
        "మోకాళ్ళను పాదాల వైపు బయటికి ఉంచండి."
    ),
    CHEST_UP(listOf("Lift your chest a little."), "छाती थोड़ी ऊपर रखिए।", "ఛాతీని కొంచెం పైకి ఉంచండి."),
    HIPS_UP(
        listOf("Don't let your hips drop. Squeeze your stomach."),
        "कूल्हों को नीचे मत गिरने दीजिए।",
        "తుంటిని కిందికి వాలనివ్వకండి."
    ),
    HIPS_DOWN(
        listOf("Bring your hips down a little."),
        "कूल्हों को थोड़ा नीचे कीजिए।",
        "తుంటిని కొంచెం కిందికి దించండి."
    ),
    LOWER_CHEST(
        listOf("Bring your chest a little lower."),
        "छाती को थोड़ा और नीचे लाइए।",
        "ఛాతీని ఇంకొంచెం కిందికి తీసుకురండి."
    ),
    ELBOWS_IN(
        listOf("Bring your elbows a little closer to your sides."),
        "कोहनियों को शरीर के पास रखिए।",
        "మోచేతులను శరీరానికి దగ్గరగా ఉంచండి."
    ),
    STAND_TALL(
        listOf("Stand tall. Try not to lean back."),
        "सीधे खड़े रहिए, पीछे मत झुकिए।",
        "నిటారుగా నిలబడండి, వెనక్కి వంగకండి."
    ),
    EVEN_ARMS(listOf("Move both arms together."), "दोनों हाथ एक साथ चलाइए।", "రెండు చేతులనూ ఒకేసారి కదిలించండి."),
    NOT_SO_HIGH(listOf("Stop at shoulder height."), "कंधे की ऊँचाई पर रुकिए।", "భుజాల ఎత్తు దగ్గర ఆపండి."),
    HIGHER(listOf("Lift your arms a little higher."), "हाथ थोड़े और ऊपर उठाइए।", "చేతులను ఇంకొంచెం పైకి ఎత్తండి."),
    HIPS_BACK(
        listOf("Push your hips back and keep your knees soft."),
        "कूल्हों को पीछे ले जाइए, घुटने कम मोड़िए।",
        "తుంటిని వెనక్కి నెట్టండి, మోకాళ్ళు తక్కువగా వంచండి."
    ),
    KEEP_BACK_STILL(
        listOf("Keep your back still as you pull."),
        "खींचते समय पीठ स्थिर रखिए।",
        "లాగేటప్పుడు వీపును కదలకుండా ఉంచండి."
    ),
    PRESS_FULL(listOf("Press all the way up."), "हाथों को पूरा ऊपर ले जाइए।", "చేతులను పూర్తిగా పైకి చాచండి."),
    CURL_FULL(listOf("Curl all the way up."), "पूरा ऊपर तक मोड़िए।", "పూర్తిగా పైకి మడవండి."),
    LIFT_HIPS(
        listOf("Lift your hips a little higher."),
        "कूल्हों को थोड़ा और ऊपर उठाइए।",
        "తుంటిని ఇంకొంచెం పైకి ఎత్తండి."
    ),
    KNEES_HIGH(listOf("Bring your knees higher."), "घुटनों को और ऊपर लाइए।", "మోకాళ్ళను ఇంకా పైకి ఎత్తండి."),
    SLOWER(listOf("Slow down. Control the movement."), "धीरे कीजिए, नियंत्रण रखिए।", "నెమ్మదిగా, నియంత్రణతో చేయండి."),
    PULL_BACK(
        listOf("Pull your elbows further back."),
        "कोहनियों को और पीछे खींचिए।",
        "మోచేతులను ఇంకా వెనక్కి లాగండి."
    ),
    RANGE(listOf("Use the full movement."), "पूरी गति से कीजिए।", "కదలికను పూర్తిగా చేయండి.");

    companion object {
        fun of(c: Cue): Say = valueOf(c.name)

        fun of(s: Setup): Say = if (s == Setup.GOOD) SEEN else valueOf(s.name)
    }
}

class Coach(var lang: Lang = Lang.EN, var name: String = "") {
    private val turn = HashMap<Say, Int>()

    fun line(s: Say, ex: String = "", n: Int = 0, t: Int = 0): String {
        val k = turn.getOrDefault(s, 0)
        turn[s] = k + 1
        val x = when (lang) {
            Lang.EN -> s.en[k % s.en.size]
            Lang.HI -> s.hi
            Lang.TE -> s.te
        }
        val out = x.replace("{ex}", ex).replace("{n}", n.toString()).replace("{t}", t.toString())
        return if (name.isBlank()) out.replace(
            ", {name}",
            ""
        ).replace("{name}", "").trim() else out.replace("{name}", name)
    }

    fun hello(hour: Int) = line(if (hour < 12) Say.MORNING else if (hour < 17) Say.AFTERNOON else Say.EVENING)
}
