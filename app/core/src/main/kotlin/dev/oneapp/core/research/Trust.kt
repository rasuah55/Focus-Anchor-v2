package dev.oneapp.core.research

import dev.oneapp.core.model.*

/** How much a site is trusted, and whether it is a state-run or paid-for one (R4.1). level 1 = nothing known, 5 = official. */
data class Trust(val level: Int, val why: String, val stateRun: Boolean = false, val paidBy: String? = null) {
    companion object {
        private val OFFICIAL_ENDINGS = listOf(".gov", ".gov.in", ".nic.in", ".gov.uk", ".europa.eu", ".go.jp")
        private val RESEARCH_ENDINGS = listOf(".edu", ".ac.in", ".ac.uk", ".ac.jp")
        private val PERSONAL_PLATFORMS = listOf("wordpress.com", "blogspot.com", "substack.com", "medium.com")
        private val PRESS_RELEASE_SITES = listOf("prnewswire.com", "businesswire.com", "globenewswire.com")

        /**
         * The grade of a site. A forum is never marked down: "Discussion". Otherwise the starter list by bare domain, then by its parent,
         * then the platforms and endings. A rule of mine: TRUST makes it at least 4 ("You trust it"); BLOCK changes no grade here.
         */
        fun of(site: String, kind: SourceKind?, known: Map<String, Known>, rule: SourceRule = SourceRule.NONE): Trust {
            val base = when {
                kind == SourceKind.FORUM -> Trust(3, "Discussion")
                else -> lookUp(bare(site), known)
            }
            if (rule != SourceRule.TRUST) return base
            return base.copy(level = maxOf(base.level, 4), why = "You trust it")
        }

        private fun lookUp(domain: String, known: Map<String, Known>): Trust {
            known[domain]?.let { return it.toTrust() }
            if (PERSONAL_PLATFORMS.any { domain.endsWith(".$it") }) return Trust(2, "A personal blog")
            if (PRESS_RELEASE_SITES.any { domain == it || domain.endsWith(".$it") }) return Trust(2, "A press-release site")
            var parent = domain.substringAfter('.', "")
            while (parent.contains('.')) {
                known[parent]?.let { return it.toTrust() }
                parent = parent.substringAfter('.')
            }
            if (OFFICIAL_ENDINGS.any { domain.endsWith(it) }) return Trust(5, "Official source")
            if (RESEARCH_ENDINGS.any { domain.endsWith(it) }) return Trust(4, "Established research institute")
            return Trust(1, "Not judged yet")
        }

        private fun Known.toTrust() = Trust(trust, why, stateRun, paidBy)

        /** The bare domain: no scheme, no "www.", no path, lower case. */
        fun bare(site: String): String = site.trim().lowercase().substringAfter("://").substringBefore('/').removePrefix("www.")

        /** Whether a card from a site this low, with nothing else to confirm it, is marked "Less trusted". */
        fun highlighted(best: Int, confirms: Int, on: Boolean): Boolean = on && best <= 2 && confirms == 1

        /**
         * A source I didn't rule on moves a level by what happened to its cards: up to 4 once 20 findings and 12 confirmed by a site of 4 or 5;
         * down one level when I reported two of its cards as wrong.
         */
        fun learned(s: Source, findings: Int, confirmed: Int, reported: Int): Source {
            if (s.myRule != SourceRule.NONE) return s
            var out = s
            if (findings >= 20 && confirmed >= 12 && s.trust < 4) out = out.copy(trust = s.trust + 1, trustWhy = "Usually confirmed by others", trustBy = By.APP)
            if (reported >= 2 && out.trust > 1) out = out.copy(trust = out.trust - 1, trustWhy = "You reported two of its cards", trustBy = By.APP)
            return out
        }
    }
}
