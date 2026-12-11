package com.erumi.nativeapp.core.utils

object FuzzyMatcher {

    data class SeasonPartInfo(
        val season: Int?,
        val part: Int?
    )

    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9\s]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val HIANIME_PAREN_TAG_REGEX = Regex("""(?i)\((TV|Dub|Sub|Dubbed|Subbed|Uncensored|Batch|Raw|1080p|720p|480p)\)""")
    private val HIANIME_BRACKET_TAG_REGEX = Regex("""(?i)\[(1080p|720p|480p|Batch|Dual Audio|Uncensored|Raw|Dub|Sub|ENG)]""")
    private val WORD_REGEX = Regex("""[a-zA-Z0-9]+""")
    private val SEASON_NUM_REGEX = Regex("""\b(?:season|s)\s*([0-9]{1,2})\b""")
    private val SEASON_NTH_REGEX = Regex("""\b([0-9]{1,2})(?:st|nd|rd|th)\s+season\b""")
    private val SEASON_ROMAN_REGEX = Regex("""\bseason\s+(i|ii|iii|iv|v|vi|vii|viii|ix|x)\b""")
    private val SEASON_SUFFIX_NUM_REGEX = Regex("""\s+([2-9]|[1-2][0-9])\s*$""")
    private val SEASON_SUFFIX_ROMAN_REGEX = Regex("""\s+(ii|iii|iv|v|vi|vii|viii|ix|x)\s*$""")
    private val PART_NUM_REGEX = Regex("""\b(?:part|cour)\s*([0-9]{1,2})\b""")
    private val PART_NTH_REGEX = Regex("""\b([0-9]{1,2})(?:st|nd|rd|th)\s+(?:part|cour)\b""")
    private val PART_ROMAN_REGEX = Regex("""\b(?:part|cour)\s+(i|ii|iii|iv|v|vi|vii|viii|ix|x)\b""")
    private val SPECIAL_REGEX = Regex("""(?i)\b(movie|special|recap|ova|ona)\b""")

    private val ROMAN_MAP = mapOf(
        "i" to 1, "ii" to 2, "iii" to 3, "iv" to 4, "v" to 5,
        "vi" to 6, "vii" to 7, "viii" to 8, "ix" to 9, "x" to 10
    )

    private val STOP_WORDS = setOf(
        "the", "a", "an", "by", "of", "in", "to", "with", "and", "for", "is", "at",
        "on", "from", "de", "wa", "no", "wo", "i", "my", "into", "ill", "ll"
    )

    private val WEAK_TITLE_WORDS = setOf(
        "strongest", "magic", "magical", "world", "another", "isekai", "hero", "heroes",
        "girl", "girls", "boy", "boys", "lord", "city", "village", "party", "become",
        "cute", "support", "turns", "nameless", "fortified", "production", "defense",
        "territory", "optimistic", "easygoing", "adventure", "adventurer", "reincarnated",
        "overpowered", "level", "skill", "skills", "dungeon", "slime", "demon", "king",
        "queen", "prince", "princess", "season", "cour", "part", "episode", "tv"
        // REMOVED: cultivation, martial, arts, action, fantasy, supernatural, manhua, manhwa, webtoon
        // These are STRONG genre signals for manga/manhua sources, not weak words
    )

    fun cleanForSearch(query: String): String {
        return query.lowercase()
            .replace(NON_ALNUM_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun cleanTitleForHiAnime(title: String): String {
        var t = title
        t = t.replace(HIANIME_PAREN_TAG_REGEX, "")
        t = t.replace(HIANIME_BRACKET_TAG_REGEX, "")
        t = t.replace('[', ' ').replace(']', ' ')
        t = t.replace('【', ' ').replace('】', ' ')
        t = t.replace('「', ' ').replace('」', ' ')
        t = t.replace('"', ' ').replace('“', ' ').replace('”', ' ')
        t = t.replace(MULTI_SPACE_REGEX, " ")
        return t.trim()
    }

    fun cleanWords(s: String): List<String> {
        val raw = WORD_REGEX.findAll(s.lowercase()).map { it.value }.toList()
        return raw.filter { it !in STOP_WORDS && (it.length > 1 || it.all { c -> c.isDigit() }) }
    }

    fun parseSeasonAndPart(title: String): SeasonPartInfo {
        val s = title.lowercase()
        var season: Int? = null
        var part: Int? = null

        val mSeason = SEASON_NUM_REGEX.find(s)
        if (mSeason != null) {
            season = mSeason.groupValues[1].toIntOrNull()
        } else {
            val mNth = SEASON_NTH_REGEX.find(s)
            if (mNth != null) {
                season = mNth.groupValues[1].toIntOrNull()
            } else {
                val mRoman = SEASON_ROMAN_REGEX.find(s)
                if (mRoman != null) {
                    season = ROMAN_MAP[mRoman.groupValues[1]]
                }
            }
        }

        if (season == null) {
            // Try numeric suffix (e.g., "Goblin Slayer 2" -> season 2)
            // But avoid matching "Part 3" at the end
            val mSuffixNum = SEASON_SUFFIX_NUM_REGEX.find(s)
            if (mSuffixNum != null) {
                val matchStart = mSuffixNum.range.first
                val beforeMatch = s.substring(0, matchStart).lowercase()
                // Don't match if preceded by "part" or "cour"
                if (!beforeMatch.endsWith("part") && !beforeMatch.endsWith("cour")) {
                    season = mSuffixNum.groupValues[1].toIntOrNull()
                }
            }
            if (season == null) {
                // Try roman numeral suffix (e.g., "Goblin Slayer II" -> season 2)
                val mSuffixRoman = SEASON_SUFFIX_ROMAN_REGEX.find(s)
                if (mSuffixRoman != null) {
                    val matchStart = mSuffixRoman.range.first
                    val beforeMatch = s.substring(0, matchStart).lowercase()
                    // Don't match if preceded by "part" or "cour"
                    if (!beforeMatch.endsWith("part") && !beforeMatch.endsWith("cour")) {
                        season = ROMAN_MAP[mSuffixRoman.groupValues[1]]
                    }
                }
            }
        }

        if (season == null) {
            when {
                "stone wars" in s -> season = 2
                "new world" in s -> season = 3
                "science future" in s -> season = 4
                "shibuya incident" in s -> season = 2
                "yuukaku-hen" in s || "entertainment district" in s -> season = 2
                "katanakaji no sato" in s || "swordsmith village" in s -> season = 3
                "hashira geiko" in s || "hashira training" in s -> season = 4
                "thousand-year blood war" in s || "sennen kessen-hen" in s -> season = 2
                "final season" in s -> season = 4
            }
        }

        val allParts = PART_NUM_REGEX.findAll(s).toList()
        if (allParts.isNotEmpty()) {
            part = allParts.last().groupValues[1].toIntOrNull()
        } else {
            val allPartsNth = PART_NTH_REGEX.findAll(s).toList()
            if (allPartsNth.isNotEmpty()) {
                part = allPartsNth.last().groupValues[1].toIntOrNull()
            } else {
                val allPartsRoman = PART_ROMAN_REGEX.findAll(s).toList()
                if (allPartsRoman.isNotEmpty()) {
                    part = ROMAN_MAP[allPartsRoman.last().groupValues[1]]
                }
            }
        }

        return SeasonPartInfo(season = season, part = part)
    }

    fun extractSubtitleKeywords(title: String): List<String> {
        val s = title.trim()
        val subtitlePart = when {
            ":" in s -> s.substringAfter(":")
            " - " in s -> s.substringAfter(" - ")
            else -> ""
        }
        if (subtitlePart.isBlank()) return emptyList()
        val words = cleanWords(subtitlePart)
        val ignore = setOf("season", "part", "cour", "tv", "dub", "sub", "hd")
        return words.filter { it !in ignore && !it.all { c -> c.isDigit() } }
    }

    fun titleSimilarity(a: String, b: String): Double {
        val sa = a.lowercase().trim()
        val sb = b.lowercase().trim()
        if (sa == sb) return 1.0
        if (sa.isEmpty() || sb.isEmpty()) return 0.0

        // Use token-based Jaccard for better search relevance
        // Bigram similarity produces too many false positives (e.g., "Solo Leveling" ~ "Solo Farming")
        val tokensA = cleanWords(sa).toSet()
        val tokensB = cleanWords(sb).toSet()
        if (tokensA.isEmpty() && tokensB.isEmpty()) return 1.0
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0

        val intersection = tokensA.intersect(tokensB)
        return intersection.size.toDouble() / (tokensA.size + tokensB.size - intersection.size)
    }

    fun isValidTitleMatch(query: String, candidateName: String, candidateSlug: String = ""): Boolean {
        val qLower = query.lowercase().trim()
        val cLower = candidateName.lowercase().trim()
        val cSlug = candidateSlug.lowercase().trim()

        if (qLower.isEmpty() || cLower.isEmpty()) return false

        val qInfo = parseSeasonAndPart(qLower)
        val cInfo = parseSeasonAndPart("$cLower ${cSlug.replace('-', ' ')}")

        if (qInfo.season != null && cInfo.season != null && qInfo.season != cInfo.season) {
            return false
        }
        if (qInfo.season != null && qInfo.season > 1 && cInfo.season == 1) {
            return false
        }
        if (qInfo.season != null && qInfo.season > 1 && cInfo.season == null) {
            return false
        }
        if (qInfo.season == null && cInfo.season != null && cInfo.season > 1) {
            return false
        }
        if (qInfo.part != null && cInfo.part != null && qInfo.part != cInfo.part) {
            return false
        }

        if (qLower == cLower || qLower == cSlug) return true

        val cFullWords = cleanWords("$cLower ${cSlug.replace('-', ' ')}").toSet()
        val qSub = extractSubtitleKeywords(qLower)
        if (qSub.isNotEmpty()) {
            val subOverlap = qSub.intersect(cFullWords)
            val strongSubHits = subOverlap.filter { it !in WEAK_TITLE_WORDS }
            if (strongSubHits.isEmpty() && subOverlap.size < 2) {
                return false
            }
        }

        val qWords = cleanWords(qLower)
        val cWords = cleanWords("$cLower ${cSlug.replace('-', ' ')}")
        if (qWords.isEmpty() || cWords.isEmpty()) return false

        val setQ = qWords.toSet()
        val setC = cWords.toSet()
        val overlap = setQ.intersect(setC)
        val strongOverlap = overlap.filter { it !in WEAK_TITLE_WORDS }

        val qPrefix = qLower.substringBefore(':').substringBefore(" - ").trim()
        val prefixWords = cleanWords(qPrefix)
        if (prefixWords.isNotEmpty()) {
            val prefixOverlap = prefixWords.toSet().intersect(setC)
            val prefixRatio = prefixOverlap.size.toDouble() / prefixWords.size
            if (prefixRatio < 0.6) return false
            val strongPrefixHits = prefixOverlap.filter { it !in WEAK_TITLE_WORDS }
            if (strongPrefixHits.isEmpty() && prefixWords.any { it !in WEAK_TITLE_WORDS }) {
                return false
            }
        }

        val qRatio = overlap.size.toDouble() / setQ.size
        if (qRatio < 0.45 && strongOverlap.size < 2) return false
        if (strongOverlap.isEmpty() && overlap.size < 3) return false

        return true
    }

    fun wordOverlapRatio(a: String, b: String): Double {
        val wa = cleanWords(a).toSet()
        val wb = cleanWords(b).toSet()
        if (wa.isEmpty() || wb.isEmpty()) return 0.0
        return wa.intersect(wb).size.toDouble() / wa.size
    }

    fun scoreSearchResult(
        query: String,
        title: String,
        englishName: String?,
        romajiName: String?,
        episodes: Int,
        type: String?,
        status: String?
    ): Int {
        val q = cleanForSearch(query)
        val rawTitles = listOfNotNull(title, englishName, romajiName)
        var bestTitleScore = Int.MIN_VALUE
        var exactMatch = false
        val qInfo = parseSeasonAndPart(query)

        for (raw in rawTitles) {
            val t = cleanForSearch(raw)
            var candidateScore = when {
                t == q -> {
                    exactMatch = true
                    100_000
                }
                t.startsWith("$q ") -> 20_000
                q.isNotEmpty() && q in t -> 5_000
                else -> 0
            }

            val tInfo = parseSeasonAndPart(raw)
            if (qInfo.season != null && tInfo.season != null) {
                candidateScore += if (qInfo.season == tInfo.season) 30_000 else -50_000
            }
            if (qInfo.part != null && tInfo.part != null) {
                candidateScore += if (qInfo.part == tInfo.part) 30_000 else -50_000
            }

            if (candidateScore > bestTitleScore) {
                bestTitleScore = candidateScore
            }
        }

        var score = if (bestTitleScore == Int.MIN_VALUE) 0 else bestTitleScore

        val isSpecial = SPECIAL_REGEX.containsMatchIn(title)
        val asksSpecial = SPECIAL_REGEX.containsMatchIn(query)
        if (isSpecial && !asksSpecial) {
            score -= 200_000
        }

        val showType = (type ?: "").uppercase()
        val showStatus = (status ?: "").uppercase()
        val isTv = showType in listOf("TV", "TV_SHORT")
        val isAiring = showStatus in listOf("RELEASING", "NOT_YET_RELEASED", "UPCOMING")

        if (!asksSpecial && !exactMatch && episodes <= 1 && !(isTv || isAiring)) {
            score -= 200_000
        }

        score += minOf(episodes, 1_000)
        return score
    }
}
