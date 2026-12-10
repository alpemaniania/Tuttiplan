package com.mit3l.tuttiplan.core.ics

/**
 * Noms de fuseaux Windows (utilisés par Outlook et Exchange) -> fuseaux IANA.
 *
 * Source : table « windowsZones » du projet Unicode CLDR (territoire 001 = correspondance
 * principale). Seuls les fuseaux les plus courants sont repris ; un nom absent de la table
 * est converti dans le fuseau par défaut, sans perdre le moment réel.
 */
internal object FuseauxWindows {
    private val table = mapOf(
        // Europe
        "GMT Standard Time" to "Europe/London",
        "Greenwich Standard Time" to "Atlantic/Reykjavik",
        "W. Europe Standard Time" to "Europe/Berlin",
        "Romance Standard Time" to "Europe/Paris",
        "Central Europe Standard Time" to "Europe/Budapest",
        "Central European Standard Time" to "Europe/Warsaw",
        "E. Europe Standard Time" to "Europe/Chisinau",
        "FLE Standard Time" to "Europe/Kiev",
        "GTB Standard Time" to "Europe/Bucharest",
        "Russian Standard Time" to "Europe/Moscow",
        "Turkey Standard Time" to "Europe/Istanbul",
        // Afrique, Moyen-Orient
        "Morocco Standard Time" to "Africa/Casablanca",
        "W. Central Africa Standard Time" to "Africa/Lagos",
        "South Africa Standard Time" to "Africa/Johannesburg",
        "E. Africa Standard Time" to "Africa/Nairobi",
        "Egypt Standard Time" to "Africa/Cairo",
        "Israel Standard Time" to "Asia/Jerusalem",
        "Arabian Standard Time" to "Asia/Dubai",
        // Asie, Océanie
        "India Standard Time" to "Asia/Calcutta",
        "SE Asia Standard Time" to "Asia/Bangkok",
        "China Standard Time" to "Asia/Shanghai",
        "Singapore Standard Time" to "Asia/Singapore",
        "Tokyo Standard Time" to "Asia/Tokyo",
        "Korea Standard Time" to "Asia/Seoul",
        "AUS Eastern Standard Time" to "Australia/Sydney",
        "New Zealand Standard Time" to "Pacific/Auckland",
        // Amériques
        "Eastern Standard Time" to "America/New_York",
        "Central Standard Time" to "America/Chicago",
        "Mountain Standard Time" to "America/Denver",
        "US Mountain Standard Time" to "America/Phoenix",
        "Pacific Standard Time" to "America/Los_Angeles",
        "Alaskan Standard Time" to "America/Anchorage",
        "Hawaiian Standard Time" to "Pacific/Honolulu",
        "Atlantic Standard Time" to "America/Halifax",
        "Newfoundland Standard Time" to "America/St_Johns",
        "Central America Standard Time" to "America/Guatemala",
        "Central Standard Time (Mexico)" to "America/Mexico_City",
        "SA Pacific Standard Time" to "America/Bogota",
        "SA Western Standard Time" to "America/La_Paz",
        "Pacific SA Standard Time" to "America/Santiago",
        "Argentina Standard Time" to "America/Buenos_Aires",
        "E. South America Standard Time" to "America/Sao_Paulo",
        "SA Eastern Standard Time" to "America/Cayenne",
        // Outre-mer français
        "Reunion Standard Time" to "Indian/Reunion",
        "Mauritius Standard Time" to "Indian/Mauritius",
        "UTC" to "UTC",
        "Coordinated Universal Time" to "UTC",
    )

    fun versIana(nomWindows: String): String? = table[nomWindows]
}
