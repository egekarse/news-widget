package com.ege.newswidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** The top 3 stories at set times of day, e.g. 12:00 and 21:00. */
object Digest {
    private const val OPEN_DIGEST = "com.ege.newswidget.OPEN_DIGEST"

    internal fun inboxIntent(context: Context, sentAt: Long): Intent =
        Intent(context, MainActivity::class.java).setAction(OPEN_DIGEST)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("digest_time", sentAt)

    internal fun inboxTarget(intent: Intent): Long? =
        if (intent.action == OPEN_DIGEST) intent.getLongExtra("digest_time", 0L) else null

    private const val WORK = "digest"
    private const val CHANNEL = "digest"

    /** Günün Özeti is Türkiye's since countries are gone (shared design). */
    @Suppress("UNUSED_PARAMETER")
    fun regionNow(context: Context, s: AppSettings): Region = Region.TURKIYE

    fun delayToNext(times: List<Int>, now: Calendar = Calendar.getInstance()): Long {
        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val next = times.sorted().firstOrNull { it > nowMin } ?: (times.min() + 24 * 60)
        val target = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, next)
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(1_000L)
    }

    fun schedule(context: Context, s: AppSettings, afterCurrent: Boolean = false) {
        val wm = WorkManager.getInstance(context)
        val prefs = context.getSharedPreferences("digest_schedule", Context.MODE_PRIVATE)
        if (!s.digest || s.digestTimes.isEmpty()) {
            wm.cancelUniqueWork(WORK)
            prefs.edit().clear().apply()
            return
        }
        val signature = s.digestTimes.sorted().joinToString(",") + "@" + java.util.TimeZone.getDefault().id
        val changed = prefs.getString("times", null) != signature
        val req = OneTimeWorkRequestBuilder<DigestWorker>()
            .setInitialDelay(delayToNext(s.digestTimes), TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniqueWork(WORK, schedulePolicy(afterCurrent, changed), req)
        if (changed) prefs.edit().putString("times", signature).apply()
    }

    internal fun schedulePolicy(afterCurrent: Boolean, changed: Boolean) = when {
        afterCurrent -> ExistingWorkPolicy.APPEND_OR_REPLACE
        changed -> ExistingWorkPolicy.REPLACE
        else -> ExistingWorkPolicy.KEEP
    }

    internal data class Entry(val article: Article, val line: String, val related: List<Article>)

    /** Keep Gündem order within each tier. Use source text only, never a generated status or placeholder. */
    /**
     * [digest] is Günün Özeti: it may carry a story already sent as Son dakika or Öne çıkan, and leaves out only
     * what an earlier digest said. A new headline in a story an earlier digest carried can still come back.
     * Without it (Öne çıkanlar), nothing already sent in any notification comes back.
     */
    internal fun choose(ranked: List<Article>, s: AppSettings, now: Long = System.currentTimeMillis(),
                        preferences: NotificationPreferences = NotificationPreferences.NONE,
                        interest: (Article) -> Float = { 0f }, language: String = "tr", digest: Boolean = false,
                        limit: Int = 3, highlight: Boolean = false): List<Entry> {
        val seen = (if (digest) s.digestSeen else s.digestSeen + s.notified).toHashSet()
        val recent = if (digest) s.digestSeen.filterNot { it.startsWith("url:") }.takeLast(12).map { Breaking.words(Breaking.cleanTitle(it)) }
            else Breaking.recentStories(s)
        // Six minutes after an alert the same story opened the digest (Ege, Dec 28). The day's big stories may still come
        // back later (Ege, Dec 24), so only what went out in the last while is left out.
        val justSent = if (digest) s.sentStories.mapNotNull { x -> x.substringAfter('|').takeIf { now - (x.substringBefore('|').toLongOrNull() ?: 0L) in 0 until JUST_SENT } } else emptyList()
        val justWords = justSent.map { Breaking.words(it) }
        fun repeats(group: List<Article>) = justSent.isNotEmpty() && group.any { a -> Breaking.norm(Breaking.cleanTitle(a.title)) in justSent ||
            Breaking.words(Breaking.cleanTitle(a.title)).let { w -> justWords.any { Breaking.sameStory(w, it) } } }
        fun said(a: Article) = Breaking.alertKeys(a).any { it in seen } ||
            Breaking.words(Breaking.cleanTitle(a.title)).let { w -> recent.any { Breaking.sameStory(w, it) } }
        val since = maxOf(now - 12 * 3600_000L, s.lastDigestAt - 30 * 60_000L)
        val groups = Breaking.cluster(ranked.filter { a ->
            a.link.isNotBlank() && a.time in (now - 24 * 3600_000L)..(now + 15 * 60_000L) && s.shows(a)
        }, keepAll = true)
        val entries = groups.mapNotNull { all ->
            // The digest keeps a story's new headlines and drops the ones it already said; the others drop the story.
            val group = if (digest) all.filterNot(::said) else all.takeUnless { it.any(::said) }.orEmpty()
            if (group.isEmpty() || repeats(all)) return@mapNotNull null
            val shared = wordShare(group)
            val headline = group.mapNotNull { a ->
                val line = Breaking.cleanTitle(a.title)
                if (line.length in 12..95 && Breaking.usableLine(line) && !Gundem.foreign(line, language)) Entry(a, line, group) else null
            }.minByOrNull { lineOrder(it.line) + 4 * (1 - plainness(it.line, shared)) }
            // A line that only says something happened or was said ("korkutan patlama: Valilik'ten açıklama geldi")
            // gives way to a sentence from the stories that says what (Ege, Dec 27); with none, the story stays out.
            headline?.takeUnless { teaser(it.line) } ?: group.firstNotNullOfOrNull { a ->
                val line = Breaking.bestSentence(a, a.summary)
                if (line.isBlank() || teaser(line) || Gundem.foreign(line, language) || !s.shows(a.copy(title = line))) null else Entry(a, line, group)
            }
        }
        return entries.filterNot { Breaking.norm(it.line) in seen }.map { entry ->
            // New since the last digest by when the story first appeared, not by a later reprint or translation.
            val fresh = entry.related.mapNotNull { it.time.takeIf { t -> t > 0L } }.minOrNull()?.let { it > since } ?: false
            val coverage = Gundem.sourceCount(entry.related).coerceAtMost(MOST)
            val variants = entry.related.distinctBy { Breaking.norm(Breaking.cleanTitle(it.title)) }.size.coerceAtMost(minOf(3, coverage))
            val relevance = when {
                coverage > 1 && Gundem.publicOutcome(entry.line) -> 5
                Gundem.highImpact(entry.line) -> 1
                else -> 0
            }
            val preference = if (s.personalize) preferences.score(entry.line) else 0
            // Bana Özel's interest model, where the caller passes it (Öne çıkanlar). About ±2 per strong signal.
            val personal = if (s.personalize) (interest(entry.article) / 2f).toInt().coerceIn(-2, 3) else 0
            val score = (if (fresh) 6 else 0) - (if (reaction(entry.line)) 5 else 0) + coverage + variants + relevance + preference + personal
            score to entry
        }.sortedByDescending { it.first }.map { it.second }.distinctBy { Breaking.norm(it.line) }
            .let { val news = todaysNames(ranked, now); val spread = termSpread(ranked)
                if (digest) balanced(oneLinePerTopic(it.filterNot { e -> ceremony.containsMatchIn(Breaking.norm(e.line)) }, limit + 5, news, spread)).take(limit)
                // Öne çıkan sends an accident or crime only when it is strong; weak ones go before the cut, so the
                // next suitable story still gets its place (Ege, Dec 27: no daily limit).
                else oneLinePerTopic(if (highlight) it.filterNot { e -> weakIncident(e) || forSome(e) } else it, limit, news, spread) }
    }

    // Emotive or empty wording that says something happened or was said, not what.
    private val teaserWords = Regex(
        """açıklama (?:geldi|yapıldı)|(?:dan|den|tan|ten) (?:ilk )?açıklama$|korkutan|panik(?:e| yarattı| anları)|""" +
            """son dakika|flaş|ortaya çıktı|o anlar|kamerada|görüntüleri|dikkat çeken|faciadan dönüldü|savaş alanına döndü|""" +
            """(?:bilanço|bilançosu)(?:nu açıkladı)?$|herkesi şaşırttı|gündem oldu|sosyal medyada|""" +
            """acı haber|tarih[iî]? bir ilk|sıra dışı|dibi gördü"""
    )
    internal fun teaser(line: String) = teaserWords.containsMatchIn(Breaking.norm(line).trimEnd('.', '!', ' '))
    // What happened, with a number or an outcome ("1'i ağır 4 yaralı", "afet bölgesi ilan edildi").
    private val fact = Regex("""\d|ilan edildi|tamamlandı|gözaltı|tutuklan|kurtarıldı|tahliye""")
    /**
     * Headline order inside a story: plain news first, then outcomes for the public, then short lines. For an
     * accident or disaster, a line with the count or the outcome ("1'i ağır 4 yaralı") comes before "yaralılar var".
     */
    private fun lineOrder(line: String): Float {
        val n = Breaking.norm(line)
        return (if (teaser(line)) 8 else 0) + (if (loaded(line)) 6 else 0) + (if (quoted.containsMatchIn(line)) 2 else 0) + (if (reaction(line)) 3 else 0) + (if (Gundem.publicOutcome(line)) 0 else 4) +
            (if (incident(line) && !fact.containsMatchIn(n)) 2 else 0) + (if (line.length <= 70) 0f else 1f)
    }

    private const val JUST_SENT = 90 * 60_000L
    private const val MOST = 12

    // Words that judge or dramatise instead of telling (Ege, Dec 28: "feci kaza!", "haydutça").
    private val loadedWords = Regex("""!|(?<!\p{L})(?:feci|korkunç|dehşet|kahreden|vahşet|vahşice|skandal|haydut|alçak|hain|kanlı|şok|şoke|bomba gibi|""" +
        """yürek (?:yakan|burkan)|kan donduran|korku dolu|can pazarı|ortalık|çılgın|rezalet|facia(?:sı)?(?!\p{L})|acımasız|müjde|milli gurur|devrim yap|fersah|destan yaz|tarih yaz|çağ atla|flaş)""")
    /** What someone said about the event, not the event: "tepki", "kınadı", "protesto edildi", "Bakan X'ten ... mesajı". */
    internal fun reaction(line: String) = reactionWords.containsMatchIn(Breaking.norm(line).trimEnd('.', '!', ' '))
    private val reactionWords = Regex("""(?<!\p{L})(?:tepki|kınad|kınıyor|protesto)|mesajı(?:$|:)|hakkında konuştu|(?:yorumladı|değerlendirdi)$""")
    private val quoted = Regex("[\"“”‘]\\p{L}+[ ,]\\p{L}")
    internal fun loaded(line: String) = loadedWords.containsMatchIn(Breaking.norm(line))
    /** For each word of a story's headlines, the share of its outlets that use it. */
    private fun wordShare(group: List<Article>): Map<String, Float> {
        val byOutlet = group.groupBy(Gundem::sourceKey).values.map { l -> l.flatMapTo(HashSet()) { Breaking.words(Breaking.cleanTitle(it.title)) } }
        return byOutlet.flatten().groupingBy { it }.eachCount().mapValues { it.value.toFloat() / byOutlet.size }
    }
    /** How far a headline tells the story in the words the other outlets use too; one outlet's own angle scores low. */
    private fun plainness(line: String, shared: Map<String, Float>): Float =
        Breaking.words(line).let { w -> if (w.isEmpty()) 0f else w.sumOf { (shared[it] ?: 0f).toDouble() }.toFloat() / w.size }

    /** How many of the day's headlines each term appears in, for telling one event's own words from everyday ones. */
    internal fun termSpread(ranked: List<Article>): Map<String, Int> {
        val count = HashMap<String, Int>()
        for (a in ranked.distinctBy { it.link }) for (t in terms(Breaking.cleanTitle(a.title))) count.merge(t, 1, Int::plus)
        return count
    }
    // Words cut to six letters, as Breaking.words cuts them, so a long name and its word count once.
    private fun terms(line: String): Set<String> = Breaking.words(line).filterNot { ':' in it }.toSet() + names(line).map { it.take(6) }

    /**
     * One event told in two groups of headlines ("Muradiye afet bölgesi ilan edildi" and "Van Muradiye'de hasar
     * tespit tamamlandı"): the two groups share two or more words that are this event's own, words whose mentions
     * in the day's headlines are mostly in these two groups. A city alone (Van for a bus crash and an earthquake)
     * is one word, so it never joins two events.
     */
    internal fun sameEvent(a: Entry, b: Entry, spread: Map<String, Int>): Boolean {
        if (spread.isEmpty()) return false
        val ta = a.related.map { terms(Breaking.cleanTitle(it.title)) }; val tb = b.related.map { terms(Breaking.cleanTitle(it.title)) }
        val shared = ta.flatten().toSet().intersect(tb.flatten().toSet())
        val own = shared.filter { t ->
            val total = spread[t] ?: return@filter false
            val inside = (ta + tb).count { t in it }
            total >= 2 && inside * 10 >= total * 6
        }
        // One of them names the place or the people: two earthquakes elsewhere share "deprem" and "büyüklüğünde".
        val named = (a.related + b.related).flatMapTo(HashSet()) { names(Breaking.cleanTitle(it.title)).map { n -> n.take(6) } }
        return own.size >= 2 && own.any { it in named }
    }

    private val incidentWords = Regex(
        """kaza|devril|çarpış|şarampole|yaralı|cinayet|öldürül|bıçakl|silahlı saldırı|kurşunla|yangın|patlama|""" +
            """hayatını kaybetti|cansız bedeni|boğul|göçük|enkaz|""" +
            // Earthquakes, floods and their aftermath count too: three quake lines are no mix (Ege, Dec 27).
            """deprem|sarsıntı|artçı|afet bölgesi|hasar tespit|afad|(?<!\p{L})(?:sel|seller|selde|sele|taşkın|heyelan|çığ)(?!\p{L})|orman yangın"""
    )
    private val toll = Regex("""(?<!\d)(?:[3-9]|[1-9]\d+) (?:\p{L}+ )?(?:öl|hayatını kaybet)|(?:can kaybı|ölü sayısı) (?:[3-9]|[1-9]\d+)""")

    /** An accident or a crime: these score high on their own, and on a quiet afternoon could fill all three lines. */
    internal fun incident(line: String) = AlertPriority.disaster(line) || incidentWords.containsMatchIn(Breaking.norm(line))

    /**
     * Günün Özeti carries at most one accident or crime story among its three lines, unless five or more outlets
     * carry it or it names three or more dead, and a court ruling on an accident comes after the other stories
     * (Ege, Dec 24). The ones held back move after the remaining stories.
     */
    // A court ruling on an old accident is not the accident: its death toll doesn't put it ahead (Ege, Dec 24).
    private fun ruling(e: Entry) = incident(e.line) && verdict.containsMatchIn(Breaking.norm(e.line))
    // One or two hurt and nobody dead in any of the headlines (Ege, Dec 29: a tree in Kadıköy, one hurt, six outlets).
    private val fewHurt = Regex("""(?<![\d.,])(?:1|2|bir|iki|biri)(?:['’]\p{L}+)? (?:\p{L}+ ){0,2}yaral""")
    private val worse = Regex("""(?<![\d.,])(?:[3-9]|[1-9]\d+|üç|dört|beş|altı|yedi|sekiz|dokuz|on)(?:['’]\p{L}+)? (?:\p{L}+ ){0,2}yaral|""" +
        """öldü|ölü(?!m)|hayatını kaybe|can kaybı|yaşamını yitir|can verdi|cansız""")
    private fun slight(e: Entry) = e.related.map { Breaking.norm(it.title) }.let { t -> t.any(fewHurt::containsMatchIn) && t.none(worse::containsMatchIn) }
    /** Five or more outlets (eight when it is [slight]), or three or more dead (not a court ruling's toll). */
    private fun strong(e: Entry) = Gundem.sourceCount(e.related) >= (if (slight(e)) Highlights.BIG_OUTLETS else 5) || (!ruling(e) && toll.containsMatchIn(Breaking.norm(e.line)))
    /** An accident or crime story that isn't strong enough to stand out on its own. */
    internal fun weakIncident(e: Entry) = incident(e.line) && !strong(e)

    /**
     * A story that matters to some readers only, so it is no Öne çıkan for everyone (Ege, Dec 27): sports, which goes
     * to those who chose the category or follow the team's name, and what is [routine].
     */
    internal fun forSome(e: Entry) = e.related.count { Classify.of(it) == "SPORTS" } * 2 >= e.related.size || routine(e)
    /**
     * Carried by many outlets, but nothing has happened: a yellow warning or an everyday forecast, which concerns the
     * provinces it names, and a politician's message for an anniversary. Orange and red codes and weather that has
     * happened are not routine.
     */
    internal fun routine(e: Entry) = e.related.count { mildWarning(it.title) } * 2 >= e.related.size ||
        ceremony.containsMatchIn(Breaking.norm(e.line))
    private val ceremony = Regex("""(?<!\p{L})(?:andı|anıldı|anma (?:töreni|programı|mesajı)|taziye|tebrik (?:etti|mesajı)|(?:gününü|bayramını|yılını) kutladı)(?!\p{L})|""" +
        // A visitor received ("Erdoğan, Aksakal'ı kabul etti"), not a law passed.
        """['’](?:y|n)?[ıiuü] kabul etti$""")
    private val yellow = Regex("""(?<!\p{L})sarı(?!\p{L}).{0,14}(?:kod|uyarı|alarm)""")
    private val bulletin = Regex("""(?:meteoroloji|akom|valilik).{0,70}(?<!\p{L})(?:uyarısı|uyarı|uyarıları|uyarılar|uyardı)(?!\p{L})|hava (?:durumu|nasıl)""")
    private val severe = Regex("""(?<!\p{L})(?:turuncu|kırmızı)(?!\p{L})""")
    internal fun mildWarning(title: String) = Breaking.norm(title).let {
        !severe.containsMatchIn(it) && !AlertPriority.weatherDisaster(title) && (yellow.containsMatchIn(it) || bulletin.containsMatchIn(it))
    }

    internal fun balanced(entries: List<Entry>): List<Entry> {
        val out = mutableListOf<Entry>(); val later = mutableListOf<Entry>()
        for (e in entries) {
            // At most two such lines, and a second one only when both stand out on their own: two different big
            // events. Never three disasters (Ege, Dec 27).
            val before = out.filter { incident(it.line) }
            val held = incident(e.line) && (before.size >= 2 || (!strong(e) && (before.isNotEmpty() || ruling(e))) ||
                (before.size == 1 && !strong(before[0])))
            if (out.size < 3 && held) later += e else out += e
        }
        // A held ruling still fills a place that no other story can.
        return out + later
    }
    private val verdict = Regex("""karar|hapis|dava|duruşma|mahkeme|ceza|sanık""")

    /**
     * Three different subjects: two lines that share two or more key words (like "asgari ücret") count as one,
     * unless each names places or people the other doesn't (an earthquake in Van and another in İzmir).
     */
    internal fun oneLinePerTopic(entries: List<Entry>, limit: Int = 3, news: Set<String> = emptySet(),
                                 spread: Map<String, Int> = emptyMap()): List<Entry> {
        val picked = mutableListOf<Entry>()
        for (e in entries) {
            if (picked.none { sameTopic(e, it, news) || sameEvent(e, it, spread) }) picked += e
            if (picked.size == limit) break
        }
        return picked
    }

    /**
     * Two lines are one subject when they share two or more key words (like "asgari ücret"), unless each names places
     * or people the other doesn't (an earthquake in Van and another in İzmir). A reaction to the day's event often
     * shares only the event's name with it ("KAAN ilk uçuşunu yaptı" and "Erdoğan: Türkiye Yüzyılı KAAN'ın
     * kanatlarında yükselecek"). So two lines are also one subject when both stories are about a name that is
     * today's news ([news]): nearly all its mentions in the feeds are from the last hours, unlike a name that is in
     * the news every day (Erdoğan, İmamoğlu, İstanbul), which alone never joins two stories.
     */
    internal fun sameTopic(a: Entry, b: Entry, news: Set<String> = emptySet()): Boolean {
        val mine = names(a.line); val theirs = names(b.line)
        if (mine.isNotEmpty() && theirs.isNotEmpty() && mine.none(theirs::contains)) return false
        // Shared names alone ("Özgür Özel", "Cumhurbaşkanı Erdoğan") don't make two stories one.
        val named = nameWords(a.line) + nameWords(b.line)
        if (Breaking.words(a.line).count { it in Breaking.words(b.line) && it !in named } >= 2) return true
        fun about(e: Entry, name: String) = e.related.count { name in names(Breaking.cleanTitle(it.title)) } * 2 >= e.related.size
        // The one who speaks ("Erdoğan:", "Duran'dan") is not what the line is about.
        val subjects = subjectNames(a.line).intersect(subjectNames(b.line))
        return subjects.any { it in news && about(a, it) && about(b, it) }
    }

    private val speaker = Regex("""^[^:]{0,40}?(\p{Lu}[\p{L}]+)(?:['’](?:dan|den|tan|ten)\b|\s*:)""")

    private val place = Regex("""(\p{Lu}[\p{L}]*)['’](?:da|de|ta|te|dan|den|tan|ten|daki|deki)\b""")

    /**
     * The line's names without its speaker and without places: in "Cumhurbaşkanı Erdoğan: KAAN'ın kanatlarında" only
     * KAAN is its subject, and in "Van'da otobüs devrildi" Van is where it happened, not what it is about.
     */
    internal fun subjectNames(line: String): Set<String> {
        val who = speaker.find(line)?.groupValues?.get(1)?.let { Breaking.norm(it) }
        val where = place.findAll(line).map { Breaking.norm(it.groupValues[1]) }.toSet()
        return names(line) - setOfNotNull(who) - where
    }

    /** Names whose mentions in the feeds are nearly all from the last twelve hours: today's news, not a daily name. */
    internal fun todaysNames(ranked: List<Article>, now: Long): Set<String> {
        val total = HashMap<String, Int>(); val recent = HashMap<String, Int>()
        for (a in ranked.distinctBy { it.link }) {
            val fresh = a.time > now - 12 * 3600_000L
            for (n in names(Breaking.cleanTitle(a.title))) { total.merge(n, 1, Int::plus); if (fresh) recent.merge(n, 1, Int::plus) }
        }
        return total.filter { (n, t) -> t >= 3 && (recent[n] ?: 0) >= t * 0.85 }.keys
    }

    // Capitalised words without their suffix (Van'da -> van). The first word counts only with a suffix,
    // since any headline starts with a capital.
    /** The key words that belong to names, with a leading title or first name ("Cumhurbaşkanı Erdoğan", "Özgür Özel"). */
    private fun nameWords(line: String): Set<String> {
        val raw = line.split(Regex("""[^\p{L}'’]+""")).filter { it.isNotEmpty() }
        val lead = raw.firstOrNull()?.takeIf { raw.size > 1 && raw[1][0].isUpperCase() }
        return Breaking.words((names(line) + listOfNotNull(lead)).joinToString(" "))
    }

    // Short capitals (KAAN, MSB, TBMM) count as names too, unless the whole headline is in capitals.
    private fun names(line: String): Set<String> {
        val letters = line.filter(Char::isLetter)
        val shouting = letters.isNotEmpty() && letters.count(Char::isUpperCase) * 10 > letters.length * 6
        return line.split(Regex("""[^\p{L}'’]+""")).filter { it.isNotEmpty() }
            .filterIndexed { i, w -> i > 0 || '\'' in w || '’' in w }
            .filter { w -> w.length >= 2 && w[0].isUpperCase() && (w.drop(1).any(Char::isLowerCase) ||
                (!shouting && w.length <= 6 && w.all(Char::isUpperCase))) }
            .mapTo(HashSet()) { Breaking.norm(it.substringBefore('\'').substringBefore('’')) }
    }

    internal suspend fun post(context: Context, entries: List<Entry>) {
        if (entries.isEmpty()) return
        val lines = entries.map { it.line }
        val sentAt = System.currentTimeMillis()
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.digest), NotificationManager.IMPORTANCE_DEFAULT)
        )
        (2001..2003).forEach { nm.cancel(it) }
        val body = digestBody(lines).ifEmpty { return }
        context.postNotice(
            2000,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.digest_title))
                .brand(context)
                .setContentText(collapsedDigest(body))
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(
                    PendingIntent.getActivity(
                        context, 2000, inboxIntent(context, sentAt),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
                .setAutoCancel(true),
            NoticeKind.DAILY, entries.map { it.article to it.line }, sentAt = sentAt,
        )
    }
}

// The three dots signal that the card expands. Never truncate the actual headline.
internal fun collapsedDigest(body: String): String =
    body.substringBefore('\n').trimEnd('.', '…', '!', '?', ' ') + "..."

internal fun digestBody(lines: List<String>): String =
    lines.map { it.replace(Regex("""[\s\u00a0]+"""), " ").trim().removePrefix("•").trimStart() }
        .filter { it.isNotBlank() }.distinct().take(3).joinToString("\n") { "• $it" }

class DigestWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!Decisions.current(applicationContext)) return Result.success()
        val ctx = applicationContext
        val s = ctx.appStore.data.first().appSettings()
        if (!s.digest || !s.onboarded) return Result.success()
        try {
            val region = Digest.regionNow(ctx, s)
            Feeds.custom = s.customMap()
            val ranked = Feeds.topWithOutlets(region)
            if (ranked.isEmpty() && runAttemptCount < 2) return Result.retry()
            // A breaking scan may finish while the feeds are downloading. Check the latest history
            // under the same lock, without holding up a breaking alert for network work here.
            Breaking.checking.withLock {
                val latest = ctx.appStore.data.first().appSettings()
                if (!latest.digest || !latest.onboarded || !channelAllowed(ctx, "digest") ||
                    Digest.regionNow(ctx, latest) != region) return@withLock
                val entries = Digest.choose(ranked, latest, preferences = ctx.notificationPreferences(latest.personalize), language = region.lang, digest = true)
                if (entries.isNotEmpty()) {
                    val keys = entries.flatMap { it.related }.flatMap(Breaking::alertKeys) +
                        entries.map { Breaking.norm(it.line) }
                    ctx.editApp { it.copy(lastDigestAt = System.currentTimeMillis(), digestSeen = it.digestSeen + keys.distinct()) }
                    Digest.post(ctx, entries)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount < 3) return Result.retry()
        }
        Digest.schedule(ctx, ctx.appStore.data.first().appSettings(), afterCurrent = true)
        return Result.success()
    }
}
