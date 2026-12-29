package uk.pixelinteractor.app.scout

class ListenSessionBook {
    var listening: Boolean = false
        private set
    var sessionGeneration: Int = 0
        private set
    var listenerGeneration: Int = 0
        private set

    fun isLive(callbackGeneration: Int, machineGeneration: Int): Boolean {
        return callbackGeneration == listenerGeneration &&
            listenerGeneration == sessionGeneration &&
            sessionGeneration == machineGeneration
    }

    fun isStale(machineGeneration: Int): Boolean {
        return listening && (sessionGeneration != machineGeneration || listenerGeneration != machineGeneration)
    }

    fun markStarted(machineGeneration: Int) {
        sessionGeneration = machineGeneration
        listenerGeneration = machineGeneration
        listening = true
    }

    fun markStopped() {
        listening = false
    }

    fun resetIfStale(machineGeneration: Int): Boolean {
        if (!isStale(machineGeneration)) return false
        listening = false
        return true
    }
}

class ListenSessionDriver(
    val machine: ScoutListenMachine = ScoutListenMachine(),
    val book: ListenSessionBook = ListenSessionBook()
) {
    val delivered = mutableListOf<String>()
    var starts = 0
        private set
    var cancels = 0
        private set

    fun foreground(now: Long) = apply(machine.onForeground(now), now)
    fun speaking(active: Boolean, now: Long) = apply(machine.onSpeaking(active, now), now)
    fun pending(active: Boolean, now: Long) = apply(machine.onPending(active, now), now)
    fun tick(now: Long) = apply(machine.onTick(now), now)

    fun hear(text: String, now: Long): Boolean {
        recoverIfStale(now)
        if (!book.listening || !book.isLive(book.listenerGeneration, machine.generation)) return false
        book.markStopped()
        apply(machine.onFinal(text, now, machine.generation), now)
        return delivered.isNotEmpty() && delivered.last() == text
    }

    fun recoverIfStale(now: Long): Boolean {
        if (!book.resetIfStale(machine.generation)) return false
        if (machine.shouldListen(now)) start(now)
        return true
    }

    private fun apply(effects: List<ScoutListenMachine.Effect>, now: Long) {
        recoverIfStale(now)
        for (effect in effects) {
            when (effect) {
                ScoutListenMachine.Effect.Start -> start(now)
                ScoutListenMachine.Effect.Stop, ScoutListenMachine.Effect.Cancel -> {
                    book.markStopped()
                    cancels += 1
                }
                ScoutListenMachine.Effect.Recreate -> book.markStopped()
                is ScoutListenMachine.Effect.Send -> {
                    machine.markTurnDone()
                    delivered += effect.text
                }
                is ScoutListenMachine.Effect.Later -> {
                    val gen = machine.generation
                    if (gen == machine.generation && machine.canStart(now + effect.delayMs) && !book.listening) {
                        start(now + effect.delayMs)
                    }
                }
                else -> {}
            }
        }
        if (machine.shouldListen(now) && !book.listening) start(now)
    }

    private fun start(now: Long) {
        recoverIfStale(now)
        if (book.listening || !machine.canStart(now)) return
        book.markStarted(machine.generation)
        starts += 1
    }
}
