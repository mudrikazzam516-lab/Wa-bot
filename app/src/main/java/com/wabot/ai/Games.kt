package com.wabot.ai

import org.json.JSONObject
import kotlin.random.Random

class GameCtx(
    val prefs: Prefs,
    val chat: String,
    val sender: String,
    val args: String,
    /** schedule(delayMs) { text-to-send-or-null } – lets a game send a message later (used by .bomb). */
    val schedule: (Long, () -> String?) -> Unit = { _, _ -> }
) {
    val p: String get() = prefs.prefix
}

/**
 * One chat command. To ADD A NEW GAME: add one GameCmd(...) to the `commands` list at the
 * bottom of this file. It shows up in .menu automatically.
 */
class GameCmd(
    val names: List<String>,
    val usage: String,
    val desc: String,
    val section: String,
    val run: (GameCtx) -> String
)

object Scores {
    @Synchronized
    fun add(prefs: Prefs, chat: String, user: String, pts: Int) {
        val root = try { JSONObject(prefs.getRaw("scores", "{}")) } catch (e: Exception) { JSONObject() }
        val room = root.optJSONObject(chat) ?: JSONObject().also { root.put(chat, it) }
        room.put(user, room.optInt(user, 0) + pts)
        prefs.putRaw("scores", root.toString())
    }

    @Synchronized
    fun top(prefs: Prefs, chat: String, n: Int): List<Pair<String, Int>> {
        val root = try { JSONObject(prefs.getRaw("scores", "{}")) } catch (e: Exception) { JSONObject() }
        val room = root.optJSONObject(chat) ?: return emptyList()
        return room.keys().asSequence().map { it to room.optInt(it, 0) }
            .sortedByDescending { it.second }.take(n).toList()
    }

    fun of(prefs: Prefs, chat: String, user: String): Int =
        top(prefs, chat, 1000).firstOrNull { it.first == user }?.second ?: 0
}

object Games {
    private class Guess(val n: Int) { var tries = 0 }
    private class Hang(val word: String) { val guessed = mutableSetOf<Char>(); var lives = 6 }
    private class Quest(val letter: String, val text: String, val points: Int, val display: String) {
        val at = System.currentTimeMillis()
    }

    private val guesses = HashMap<String, Guess>()
    private val hangs = HashMap<String, Hang>()
    private val quests = HashMap<String, Quest>()

    private class Bomb(val letter: Char)
    private val bombs = HashMap<String, Bomb>()
    private val bombLetters = "ABCDEGHIJKLMNPRSTUW"
    private val pendingRps = HashSet<String>()
    private val pendingBall = HashSet<String>()

    @Synchronized
    fun handle(
        prefs: Prefs, chat: String, sender: String, cmd: String, args: String,
        schedule: (Long, () -> String?) -> Unit
    ): String? {
        val c = commands.firstOrNull { cmd in it.names } ?: return null
        if (CustomCommands.isDisabled(prefs, c.names.first())) return null
        return c.run(GameCtx(prefs, chat, sender, args, schedule))
    }

    /**
     * Plain messages (no prefix) while a game is waiting for an answer count as the answer,
     * so players just reply. Returns null if the message is not an answer.
     */
    @Synchronized
    fun tryAnswer(prefs: Prefs, chat: String, sender: String, text: String): String? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val c = GameCtx(prefs, chat, sender, t)

        // ---- bomb: a short word (1-3 words) starting with the letter ----
        val b = bombs[chat]
        if (b != null) {
            val word = t.trim { !it.isLetter() }
            val parts = word.split(Regex("\\s+"))
            if (word.length >= 2 && parts.size <= 3 && word.all { it.isLetter() || it == ' ' || it == '-' }) {
                return if (word.first().uppercaseChar() == b.letter) {
                    bombs.remove(chat)
                    score(c, 3)
                    "✅ $sender menang! \"$word\" bermula dengan \"${b.letter}\" (+3 mata)"
                } else if (parts.size == 1) {
                    "❌ Mesti bermula dengan huruf \"${b.letter}\""
                } else {
                    null
                }
            }
            return null
        }

        // ---- trivia / math ----
        val q = quests[chat]
        if (q != null) {
            val l = t.lowercase()
            val isAnswer = if (q.letter.isNotEmpty()) {
                (l.length == 1 && l[0] in 'a'..'d') || l == q.text
            } else {
                t.toIntOrNull() != null
            }
            if (isAnswer) return answer(c)
        }

        // ---- guess the number ----
        if (guesses.containsKey(chat) && t.toIntOrNull() != null) return guess(c)

        // ---- hangman ----
        val h = hangs[chat]
        if (h != null) {
            val l = t.lowercase()
            if (l.all { it.isLetter() } && (l.length == 1 || l.length == h.word.length)) return hguess(c)
        }

        // ---- rock paper scissors / 8ball waiting for input ----
        if (pendingRps.contains(chat)) {
            if (t.lowercase() in setOf("r", "p", "s", "rock", "paper", "scissors", "batu", "kertas", "gunting")) {
                pendingRps.remove(chat)
                return rps(c)
            }
        }
        if (pendingBall.contains(chat) && t.endsWith("?")) {
            pendingBall.remove(chat)
            return ball(c)
        }
        return null
    }

    /** Built-in commands, used by the command editor screen. */
    fun builtins(): List<GameCmd> = commands

    fun menu(prefs: Prefs): String {
        val p = prefs.prefix
        val sb = StringBuilder("🤖 *${prefs.botName} Menu*\n")
        if (prefs.gamesEnabled) {
            commands.filter { !CustomCommands.isDisabled(prefs, it.names.first()) }
                .groupBy { it.section }
                .forEach { (section, list) ->
                    sb.append("\n*$section*\n")
                    list.forEach { sb.append("${p}${it.usage} – ${it.desc}\n") }
                }
        }
        val custom = CustomCommands.all(prefs)
        if (custom.isNotEmpty()) {
            sb.append("\n*Custom*\n")
            custom.forEach { sb.append("${p}${it.name}\n") }
        }
        return sb.toString().trim()
    }

    private fun score(c: GameCtx, pts: Int) = Scores.add(c.prefs, c.chat, c.sender, pts)

    // ---------- data ----------
    private val triviaBank = listOf(
        listOf("What is the capital of Japan?", "Tokyo", "Seoul", "Beijing", "Bangkok"),
        listOf("Which planet is called the Red Planet?", "Mars", "Venus", "Jupiter", "Mercury"),
        listOf("How many continents are there?", "7", "5", "6", "8"),
        listOf("What is the largest ocean?", "Pacific", "Atlantic", "Indian", "Arctic"),
        listOf("H2O is the formula for?", "Water", "Salt", "Oxygen", "Hydrogen"),
        listOf("Who painted the Mona Lisa?", "Leonardo da Vinci", "Michelangelo", "Raphael", "Van Gogh"),
        listOf("How many legs does a spider have?", "8", "6", "10", "12"),
        listOf("What is the fastest land animal?", "Cheetah", "Lion", "Horse", "Leopard"),
        listOf("Which gas do plants absorb?", "Carbon dioxide", "Oxygen", "Nitrogen", "Helium"),
        listOf("What is the capital of Indonesia?", "Jakarta", "Bandung", "Surabaya", "Medan"),
        listOf("How many players per side on a football (soccer) pitch?", "11", "9", "10", "12"),
        listOf("What is the hardest natural substance?", "Diamond", "Gold", "Iron", "Quartz"),
        listOf("What is the largest mammal?", "Blue whale", "Elephant", "Giraffe", "Hippo"),
        listOf("In which year did World War II end?", "1945", "1939", "1950", "1918"),
        listOf("What is the smallest prime number?", "2", "1", "3", "0"),
        listOf("Which planet is famous for its rings?", "Saturn", "Mars", "Venus", "Earth"),
        listOf("What do bees make?", "Honey", "Silk", "Milk", "Sugar"),
        listOf("At what temperature (°C) does water boil at sea level?", "100", "90", "120", "50")
    )
    private val hangWords = listOf(
        "android", "whatsapp", "keyboard", "rainbow", "dragon", "galaxy", "pirate", "jungle",
        "planet", "rocket", "castle", "wizard", "monkey", "banana", "guitar", "island"
    )
    private val ballAnswers = listOf(
        "Yes, definitely.", "It is certain.", "Most likely.", "Ask again later.", "Cannot predict now.",
        "Don't count on it.", "My sources say no.", "Very doubtful.", "Without a doubt.", "Outlook not so good."
    )
    private val jokes = listOf(
        "Why do programmers prefer dark mode? Because light attracts bugs. 🐛",
        "I told my phone I needed space. Now it won't stop saying 'Storage almost full'.",
        "Why did the scarecrow win an award? He was outstanding in his field. 🌾",
        "Why don't eggs tell jokes? They'd crack each other up. 🥚",
        "I'm reading a book about anti-gravity. It's impossible to put down.",
        "Why was the math book sad? It had too many problems. 📘",
        "What do you call a fake noodle? An impasta. 🍝"
    )
    private val facts = listOf(
        "Honey never spoils. Archaeologists found edible honey in ancient tombs. 🍯",
        "Octopuses have three hearts. 🐙",
        "A day on Venus is longer than its year.",
        "Bananas are berries, but strawberries are not. 🍌",
        "Sharks existed before trees did. 🦈",
        "The Eiffel Tower grows a few cm taller in summer because metal expands in heat.",
        "Wombat poop is cube-shaped."
    )
    private val truths = listOf(
        "What's the most embarrassing thing you've done in public?",
        "What's your biggest fear?",
        "What's the last lie you told?",
        "Who was your first crush?",
        "What's a secret talent nobody here knows about?",
        "What's the worst gift you ever received?",
        "What app do you waste the most time on?"
    )
    private val dares = listOf(
        "Send a voice note singing the chorus of your favorite song. 🎤",
        "Change your WhatsApp status to 'I love broccoli' for 1 hour.",
        "Type the next 3 messages using only emojis.",
        "Share the last photo in your gallery (if you dare!).",
        "Say something nice about every person in this chat.",
        "Send a voice note doing your best animal impression. 🐒"
    )

    // ---------- game logic ----------
    private fun ping(c: GameCtx) = "🏓 Pong! ${c.prefs.botName} is online."

    private fun dice(c: GameCtx): String {
        val sides = c.args.trim().toIntOrNull()?.coerceIn(2, 1000) ?: 6
        return "🎲 You rolled *${Random.nextInt(1, sides + 1)}* (d$sides)"
    }

    private fun roll(c: GameCtx): String {
        val m = Regex("^(\\d{1,2})d(\\d{1,4})$").find(c.args.trim().lowercase())
            ?: return "Usage: ${c.p}roll 2d6"
        val n = m.groupValues[1].toInt().coerceIn(1, 20)
        val s = m.groupValues[2].toInt().coerceAtLeast(2)
        val rolls = List(n) { Random.nextInt(1, s + 1) }
        return "🎲 ${n}d$s → ${rolls.joinToString(" + ")} = *${rolls.sum()}*"
    }

    private fun flip(c: GameCtx) = if (Random.nextBoolean()) "🪙 *Heads!*" else "🪙 *Tails!*"

    private fun ball(c: GameCtx): String {
        if (c.args.isBlank()) {
            pendingBall.add(c.chat)
            return "🎱 Ask me a yes/no question (end it with ?) – just reply!"
        }
        return "🎱 ${ballAnswers.random()}"
    }

    private fun rps(c: GameCtx): String {
        val map = mapOf(
            "r" to "rock", "rock" to "rock", "p" to "paper", "paper" to "paper",
            "s" to "scissors", "scissors" to "scissors",
            "batu" to "rock", "kertas" to "paper", "gunting" to "scissors"
        )
        if (c.args.isBlank()) {
            pendingRps.add(c.chat)
            return "✊ ✋ ✌️ Rock, paper or scissors? Just reply with your choice!"
        }
        val me = map[c.args.trim().lowercase()] ?: return "Choose rock, paper or scissors."
        val bot = listOf("rock", "paper", "scissors").random()
        val emoji = mapOf("rock" to "🪨", "paper" to "📄", "scissors" to "✂️")
        val iWin = (me == "rock" && bot == "scissors") || (me == "paper" && bot == "rock") ||
            (me == "scissors" && bot == "paper")
        val res = when {
            me == bot -> "🤝 Draw!"
            iWin -> { score(c, 1); "🎉 ${c.sender} wins! +1 point" }
            else -> "😈 I win!"
        }
        return "${emoji[me]} vs ${emoji[bot]}\n$res"
    }

    private fun guess(c: GameCtx): String {
        val a = c.args.trim().lowercase()
        if (a == "stop") { guesses.remove(c.chat); return "Guess game stopped." }
        if (a.isEmpty() || a == "start") {
            guesses[c.chat] = Guess(Random.nextInt(1, 101))
            return "🔢 I'm thinking of a number between 1 and 100.\nJust reply with a number"
        }
        val g = guesses[c.chat] ?: return "No game running. Start one with ${c.p}guess"
        val n = a.toIntOrNull() ?: return "Send a number, e.g. ${c.p}guess 42"
        g.tries++
        return when {
            n == g.n -> {
                guesses.remove(c.chat)
                val pts = maxOf(1, 8 - g.tries)
                score(c, pts)
                "🎯 Correct! ${c.sender} got it in ${g.tries} tries (+$pts pts)"
            }
            n < g.n -> "⬆️ Higher!"
            else -> "⬇️ Lower!"
        }
    }

    private fun stillRunning(c: GameCtx, q: Quest) =
        "⏳ Soalan masih aktif! Just reply with your answer.\n\n${q.display}\n(${c.p}stop to cancel)"

    private fun trivia(c: GameCtx): String {
        quests[c.chat]?.let {
            if (System.currentTimeMillis() - it.at < 60000) return stillRunning(c, it)
        }
        val t = triviaBank.random()
        val correct = t[1]
        val opts = t.drop(1).shuffled()
        val letter = ('a' + opts.indexOf(correct)).toString()
        val sb = StringBuilder("❓ *Trivia*\n${t[0]}\n\n")
        opts.forEachIndexed { i, o -> sb.append("${'A' + i}) $o\n") }
        sb.append("\nJust reply with the letter (A-D) or the answer")
        val text = sb.toString().trim()
        quests[c.chat] = Quest(letter, correct.lowercase(), 3, text)
        return text
    }

    private fun math(c: GameCtx): String {
        quests[c.chat]?.let {
            if (System.currentTimeMillis() - it.at < 60000) return stillRunning(c, it)
        }
        val a = Random.nextInt(2, 30)
        val b = Random.nextInt(2, 12)
        val (q, ans) = when (Random.nextInt(3)) {
            0 -> "$a + $b" to (a + b)
            1 -> "${a + b} - $b" to a
            else -> "$a × $b" to (a * b)
        }
        val text = "🧮 *Quick Math*\nWhat is $q ?\nJust reply with the number"
        quests[c.chat] = Quest("", ans.toString(), 2, text)
        return text
    }

    private fun answer(c: GameCtx): String {
        val q = quests[c.chat] ?: return "No question active. Try ${c.p}trivia or ${c.p}math"
        val a = c.args.trim().lowercase()
        if (a.isEmpty()) return "Usage: ${c.p}a <answer>"
        val ok = a == q.text || (q.letter.isNotEmpty() && a == q.letter)
        return if (ok) {
            quests.remove(c.chat)
            score(c, q.points)
            "✅ ${c.sender} is right! The answer was *${q.text}* (+${q.points} pts)"
        } else {
            "❌ Not that one, ${c.sender}. Try again!"
        }
    }

    private fun render(h: Hang) = h.word.map { if (it in h.guessed) it else '_' }.joinToString(" ")

    private fun hangman(c: GameCtx): String {
        if (c.args.trim().lowercase() == "stop") { hangs.remove(c.chat); return "Hangman stopped." }
        val h = Hang(hangWords.random())
        hangs[c.chat] = h
        return "🪢 *Hangman*\n${render(h)}\nLives: 6 ❤️\nJust reply with a letter (or the whole word)"
    }

    private fun hguess(c: GameCtx): String {
        val h = hangs[c.chat] ?: return "No hangman game. Start with ${c.p}hangman"
        val a = c.args.trim().lowercase()
        if (a.isEmpty()) return "Usage: ${c.p}h <letter or word>"
        val hit: Boolean
        if (a.length == 1) {
            val ch = a[0]
            if (ch in h.guessed) return "You already tried '$ch'.\n${render(h)}"
            h.guessed.add(ch)
            hit = ch in h.word
        } else {
            hit = a == h.word
            if (hit) h.guessed.addAll(h.word.toList())
        }
        if (!hit) h.lives--
        return when {
            h.word.all { it in h.guessed } -> {
                hangs.remove(c.chat); score(c, 4)
                "🎉 ${c.sender} solved it: *${h.word}* (+4 pts)"
            }
            h.lives <= 0 -> {
                hangs.remove(c.chat)
                "💀 Game over! The word was *${h.word}*"
            }
            else -> {
                val mark = if (hit) "✅" else "❌"
                "$mark ${render(h)}\nLives: ${h.lives} ❤️\nTried: ${h.guessed.sorted().joinToString(" ")}"
            }
        }
    }

    private fun slots(c: GameCtx): String {
        val s = listOf("🍒", "🍋", "🍉", "⭐", "🔔", "7️⃣")
        val r = List(3) { s.random() }
        val distinct = r.toSet().size
        val pts = when (distinct) {
            1 -> 10
            2 -> 1
            else -> 0
        }
        if (pts > 0) score(c, pts)
        val msg = when (pts) {
            10 -> "💰 JACKPOT! +10 pts"
            1 -> "Two match! +1 pt"
            else -> "No luck, spin again!"
        }
        return "🎰 ${r.joinToString(" | ")}\n$msg"
    }

    private fun leaderboard(c: GameCtx): String {
        val top = Scores.top(c.prefs, c.chat, 10)
        if (top.isEmpty()) return "🏆 No points yet. Play some games!"
        val medals = listOf("🥇", "🥈", "🥉")
        val sb = StringBuilder("🏆 *Leaderboard*\n")
        top.forEachIndexed { i, (name, pts) -> sb.append("${medals.getOrElse(i) { "${i + 1}." }} $name – $pts\n") }
        return sb.toString().trim()
    }

    private fun me(c: GameCtx) = "⭐ ${c.sender}, you have *${Scores.of(c.prefs, c.chat, c.sender)}* points."

    private fun bomb(c: GameCtx): String {
        if (bombs.containsKey(c.chat)) return "💣 Bom masih aktif! Cepat jawab."
        val secs = c.args.trim().toIntOrNull()?.coerceIn(3, 30) ?: 5
        val b = Bomb(bombLetters.random())
        bombs[c.chat] = b
        c.schedule(secs * 1000L) {
            synchronized(Games) {
                if (bombs[c.chat] === b) {
                    bombs.remove(c.chat)
                    "💥 *BOOM!* Masa tamat, tiada siapa menjawab. Cuba lagi dengan ${c.p}bomb"
                } else {
                    null
                }
            }
        }
        return "💣 *BOM!*\nsebutkan kata yang bermula dengan huruf \"${b.letter}\"\n⏳ $secs saat!"
    }

    private fun stopAll(c: GameCtx): String {
        guesses.remove(c.chat); hangs.remove(c.chat); quests.remove(c.chat); bombs.remove(c.chat)
        pendingRps.remove(c.chat); pendingBall.remove(c.chat)
        return "🛑 All running games stopped."
    }

    // ---------- command registry (add new games here) ----------
    private val commands: List<GameCmd> = listOf(
        GameCmd(listOf("guess"), "guess [number]", "Guess the number (1-100)", "Games") { guess(it) },
        GameCmd(listOf("trivia"), "trivia", "Multiple-choice trivia", "Games") { trivia(it) },
        GameCmd(listOf("math"), "math", "Quick math challenge", "Games") { math(it) },
        GameCmd(listOf("a", "answer"), "a <answer>", "Answer trivia / math", "Games") { answer(it) },
        GameCmd(listOf("hangman"), "hangman", "Start hangman", "Games") { hangman(it) },
        GameCmd(listOf("h"), "h <letter>", "Guess a hangman letter", "Games") { hguess(it) },
        GameCmd(listOf("rps"), "rps <rock|paper|scissors>", "Rock paper scissors vs bot", "Games") { rps(it) },
        GameCmd(listOf("bomb"), "bomb [seconds]", "Word bomb: say a word with the letter before time runs out", "Games") { bomb(it) },
        GameCmd(listOf("slots"), "slots", "Spin the slot machine", "Games") { slots(it) },
        GameCmd(listOf("dice"), "dice [sides]", "Roll a die", "Games") { dice(it) },
        GameCmd(listOf("roll"), "roll 2d6", "Roll several dice", "Games") { roll(it) },
        GameCmd(listOf("flip"), "flip", "Flip a coin", "Games") { flip(it) },
        GameCmd(listOf("8ball"), "8ball <question>", "Ask the magic 8-ball", "Fun") { ball(it) },
        GameCmd(listOf("joke"), "joke", "Random joke", "Fun") { jokes.random() },
        GameCmd(listOf("fact"), "fact", "Random fun fact", "Fun") { "💡 ${facts.random()}" },
        GameCmd(listOf("truth"), "truth", "Truth question", "Fun") { "🫣 *Truth:* ${truths.random()}" },
        GameCmd(listOf("dare"), "dare", "Dare challenge", "Fun") { "😈 *Dare:* ${dares.random()}" },
        GameCmd(listOf("score", "top", "leaderboard"), "score", "Chat leaderboard", "Info") { leaderboard(it) },
        GameCmd(listOf("me", "points"), "me", "Your points", "Info") { me(it) },
        GameCmd(listOf("stop", "endgame"), "stop", "Stop running games", "Info") { stopAll(it) },
        GameCmd(listOf("ping"), "ping", "Check the bot is alive", "Info") { ping(it) }
    )
}
