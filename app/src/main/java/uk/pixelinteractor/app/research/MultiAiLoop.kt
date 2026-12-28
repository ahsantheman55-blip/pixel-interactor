package uk.pixelinteractor.app.research

class MultiAiLoop {
    enum class Stage { IDLE, INTERVIEW, CONFIRM, HANDOFF, AWAIT_CAPTURE, SUMMARISE, COMPARE }

    var stage: Stage = Stage.IDLE
        private set
    var topic: String = ""
        private set
    var sites: List<AiShortlist.Site> = AiShortlist.defaults
        private set
    var index: Int = 0
        private set
    var interviewStep: Int = 0
        private set
    val interviewAnswers = mutableListOf<String>()
    var shapedPrompt: String = ""
        private set
    val captures = linkedMapOf<String, String>()
    val summaries = linkedMapOf<String, String>()
    var shuffleIndex: Int = 0
        private set

    fun configure(command: String) {
        sites = AiShortlist.customise(sites, command)
    }

    fun start(topic: String, sites: List<AiShortlist.Site> = this.sites): String {
        this.topic = topic.trim()
        this.sites = if (sites.size in 3..5) sites else AiShortlist.defaults
        index = 0
        interviewStep = 0
        interviewAnswers.clear()
        captures.clear()
        summaries.clear()
        shapedPrompt = ""
        shuffleIndex = 0
        stage = Stage.INTERVIEW
        return "Multi-AI research on ${this.topic}. ${AiShortlist.spoken(this.sites)} First question: what exactly do you want the AIs to answer?"
    }

    fun answerInterview(text: String): String {
        if (stage != Stage.INTERVIEW) return "The interview is not waiting for an answer."
        interviewAnswers += text.trim()
        interviewStep++
        if (interviewStep < 2) {
            return "Second question: any limit, date, or point of view I should include?"
        }
        shapedPrompt = shapeLocal()
        stage = Stage.CONFIRM
        return "I shaped the question as: $shapedPrompt. Say yes to copy it and open ${current()?.name ?: "the first AI"}."
    }

    fun setShapedPrompt(text: String) {
        if (text.isNotBlank()) shapedPrompt = text
        stage = Stage.CONFIRM
    }

    fun confirmPrompt(shaped: String? = null): String {
        if (shaped != null && shaped.isNotBlank()) shapedPrompt = shaped
        if (shapedPrompt.isBlank()) shapedPrompt = shapeLocal()
        stage = Stage.HANDOFF
        return shapedPrompt
    }

    fun skipCurrent(): String {
        val skipped = current()?.name ?: "this AI"
        if (index < sites.lastIndex) {
            index++
            stage = Stage.HANDOFF
            return "Skipped $skipped. Next is ${current()?.name}."
        }
        stage = Stage.COMPARE
        return "Skipped $skipped. That was the last chosen site. Say compare them, or shuffle answers."
    }

    fun reset() {
        stage = Stage.IDLE
        topic = ""
        index = 0
        interviewStep = 0
        interviewAnswers.clear()
        shapedPrompt = ""
        captures.clear()
        summaries.clear()
        shuffleIndex = 0
    }

    fun handedOff(): String {
        stage = Stage.AWAIT_CAPTURE
        val site = current()?.name ?: "this AI"
        return "Focus is on the input box for $site. Your question is copied; submit with TalkBack, then say capture when the reply is ready."
    }

    fun capture(text: String): String {
        val site = current() ?: return "There is no AI site waiting."
        captures[site.name] = text.take(4000)
        stage = Stage.SUMMARISE
        return "Captured the reply from ${site.name}."
    }

    fun summarised(summary: String): String {
        val site = current() ?: return "There is no AI site to summarise."
        summaries[site.name] = summary.take(800)
        if (index < sites.lastIndex) {
            index++
            stage = Stage.HANDOFF
            return "Takeaway from ${site.name}: $summary Next is ${current()?.name}."
        }
        stage = Stage.COMPARE
        return "Takeaway from ${site.name}: $summary All chosen sites are collected. Say compare them, or shuffle answers."
    }

    fun compareSpoken(comparison: String): String {
        stage = Stage.COMPARE
        return comparison
    }

    fun shuffle(): String {
        if (summaries.isEmpty() && captures.isEmpty()) return "No AI answers are collected yet."
        val names = (summaries.keys + captures.keys).distinct()
        shuffleIndex = (shuffleIndex + 1) % names.size
        val name = names[shuffleIndex]
        val text = summaries[name] ?: captures[name].orEmpty()
        stage = Stage.COMPARE
        return "$name: $text"
    }

    fun whatDid(siteName: String): String {
        val site = AiShortlist.find(siteName) ?: return "I do not have that AI in the shortlist."
        val text = summaries[site.name] ?: captures[site.name]
        return if (text.isNullOrBlank()) "${site.name} has not been captured yet." else "${site.name} said: $text"
    }

    fun current(): AiShortlist.Site? = sites.getOrNull(index)

    fun shapeLocal(): String {
        val extra = interviewAnswers.joinToString(" ")
        return "Please answer clearly for a blind British user. Topic: $topic. $extra".trim()
    }
}
