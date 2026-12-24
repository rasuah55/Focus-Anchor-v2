package dev.oneapp.core.opps

/** The lines of my profile: the only keys the app keeps, in the order shown. A key not here is not part of my profile. */
object ProfileKeys {
    class Key(val key: String, val label: String)

    val all: List<Key> = listOf(
        Key("city", "City"), Key("country", "Country"), Key("citizenship", "Citizenship"), Key("languages", "Languages"),
        Key("education", "Education"), Key("years", "Years of work"), Key("ageBand", "Age band"), Key("field", "Field of work"),
        Key("skills", "Skills"), Key("wants", "What I want next"), Key("workKinds", "Kinds of work"), Key("hours", "Hours a week"),
        Key("money", "Money I could put in"), Key("remote", "Remote or not"),
    )

    /** Education levels from lowest to highest. "Studying: X" is also allowed. */
    val educationLevels: List<String> = listOf("School", "Diploma", "Bachelor's", "Master's", "PhD")

    val ageBands: List<String> = listOf("Under 18", "18 to 24", "25 to 29", "30 to 34", "35 to 39", "40 to 49", "50 or more")

    val remoteChoices: List<String> = listOf("Online only", "Either")

    /** The label shown for a key, or null when the key is not part of my profile. */
    fun label(key: String): String? = all.firstOrNull { it.key == key }?.label
}
