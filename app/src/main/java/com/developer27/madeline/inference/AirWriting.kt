package com.developer27.madeline.inference

/**
 * Air writing as in Xamera, the air-writing app of RoFin: between Start Tracking and Stop
 * Tracking the finger writes one capital letter or one digit, and each one may be added to
 * the written text. This object turns the trajectory into the path the Handwriting
 * Recognition Model is given a picture of, and picks what was written out of what the model
 * read. No Android or PyTorch classes are used here, so it can be unit tested.
 *
 * The finger is the pen, and the pen is down from Start Tracking to Stop Tracking. A frame in
 * which the Finger Recognition Model does not find the finger adds no position, and the path
 * goes on at the next frame that shows it. However many frames that takes, the trajectory
 * stays one line: a missed detection never breaks it.
 */
object AirWriting {
    /**
     * Each stretch between two fingertip positions is drawn through this many points. The
     * Finger Recognition Model sees the finger about 7 times a second, which turns every
     * curve into a few straight lines; the points in between round them again.
     */
    const val POINTS_PER_SEGMENT = 4

    /**
     * A path smaller than this fraction of the longer side of the frame in both directions is
     * a finger held still, not writing.
     */
    const val MIN_EXTENT = 0.05f

    /**
     * A reading the model gives less than this probability is not taken: the path was no
     * letter or digit the model knows. On air writing of real hands no right reading was
     * below it, and some wrong ones were.
     */
    const val MIN_CONFIDENCE = 0.3f

    /**
     * Text is mostly letters or mostly digits. After a letter, a letter is taken this many
     * times as likely as the model says, and after a digit a digit: a 5 written after 12 is
     * not read as S that easily. The other kind is still read when the model is sure of it.
     */
    const val SAME_KIND_FACTOR = 3f

    /** Whether the fingertip moved far enough in [trajectory] to have written something. */
    fun moved(trajectory: Trajectory): Boolean {
        val points = trajectory.points
        if (points.size < 2) return false
        val width = (points.maxOf { it.x } - points.minOf { it.x }) * trajectory.frameWidth
        val height = (points.maxOf { it.y } - points.minOf { it.y }) * trajectory.frameHeight
        return maxOf(width, height) >= MIN_EXTENT * maxOf(trajectory.frameWidth, trajectory.frameHeight)
    }

    /**
     * The trajectory as the path that is drawn for the model: one line, a smooth curve through
     * every position of the fingertip, in pixels of the frame. Empty for an empty trajectory.
     * A smoothed trajectory is such a curve already and is taken as it is.
     */
    fun path(trajectory: Trajectory): List<PathPoint> {
        val line = trajectory.points.map { PathPoint(it.x * trajectory.frameWidth, it.y * trajectory.frameHeight) }
        return if (trajectory.smoothed) line else smooth(line, POINTS_PER_SEGMENT)
    }

    /**
     * A curve through every point of [line], with [pointsPerSegment] points for each stretch
     * between two neighbours (a Catmull-Rom spline). The points of [line] stay where they are.
     */
    fun smooth(line: List<PathPoint>, pointsPerSegment: Int): List<PathPoint> {
        if (line.size < 3 || pointsPerSegment < 2) return line
        val curve = ArrayList<PathPoint>((line.size - 1) * pointsPerSegment + 1)
        for (index in 0 until line.size - 1) {
            val before = line[(index - 1).coerceAtLeast(0)]
            val from = line[index]
            val to = line[index + 1]
            val after = line[(index + 2).coerceAtMost(line.size - 1)]
            for (step in 0 until pointsPerSegment) {
                val t = step.toFloat() / pointsPerSegment
                curve.add(
                    PathPoint(
                        TrajectorySmoothing.catmullRom(before.x, from.x, to.x, after.x, t),
                        TrajectorySmoothing.catmullRom(before.y, from.y, to.y, after.y, t)
                    )
                )
            }
        }
        curve.add(line.last())
        return curve
    }

    /**
     * What was written after the text [before], picked from the [readings] of the model, or
     * null when the model read no letter or digit in the path.
     *
     * Two pairs are drawn the same way in the air: O and 0 are a circle, I and 1 a stroke
     * down. The model cannot tell them apart by their form, so each pair counts as one shape
     * here and what the model gives the two is added up. Which of the two is meant is taken
     * from the text: a letter after a letter, a digit after a digit and at the beginning.
     * [append] corrects the beginning once the text shows what it is.
     */
    fun written(readings: List<HandwritingReading>, before: String): String? {
        val shapes = LinkedHashMap<Char, Float>()
        for (reading in readings) {
            val shape = DIGIT_OF_TWIN[reading.character] ?: reading.character
            shapes[shape] = (shapes[shape] ?: 0f) + reading.probability
        }
        val surest = shapes.values.maxOrNull() ?: return null
        if (surest < MIN_CONFIDENCE) return null

        val kind = kindOf(before)
        val shape = shapes.maxByOrNull { (shape, probability) ->
            val fits = kind != null && (shape in LETTER_OF_TWIN || isDigit(shape) == (kind == Kind.DIGITS))
            if (fits) probability * SAME_KIND_FACTOR else probability
        }!!.key
        val letter = LETTER_OF_TWIN[shape]
        // A twin follows the character before it as it stands, a digit when there is none.
        val afterLetter = before.lastOrNull { isLetter(it) || isDigit(it) }?.let(::isLetter) ?: false
        return (if (letter != null && afterLetter) letter else shape).toString()
    }

    /**
     * [text] with the character [written] added to it.
     *
     * A text that so far is only circles and strokes down, such as 0 or 10, may be the
     * beginning of OK or of 105. It is kept as digits until the first character that is no
     * such shape shows what the text is, and then takes its kind: 0 and K give OK.
     */
    fun append(text: String, written: String): String {
        val decides = written.singleOrNull()?.takeIf { (isLetter(it) || isDigit(it)) && !isTwin(it) }
        if (decides == null || text.isEmpty() || !text.all(::isTwin)) return text + written
        val beginning = text.map { twin ->
            if (isLetter(decides)) LETTER_OF_TWIN[twin] ?: twin else DIGIT_OF_TWIN[twin] ?: twin
        }
        return beginning.joinToString("") + written
    }

    /**
     * The text after one more trajectory was read as [written], or as nothing (null). When
     * readings are [adding] up, the reading is added to [text] and a trajectory that could not
     * be read changes nothing. Otherwise the reading is all there is, and a trajectory that
     * could not be read leaves nothing.
     */
    fun after(text: String, written: String?, adding: Boolean): String =
        when {
            !adding -> written.orEmpty()
            written == null -> text
            else -> append(text, written)
        }

    private enum class Kind { LETTERS, DIGITS }

    /**
     * Whether [text] is letters or digits where it ends, or null when it does not say: an
     * empty text, and one of only circles and strokes down.
     */
    private fun kindOf(text: String): Kind? {
        val characters = text.filter { isLetter(it) || isDigit(it) }
        if (characters.isEmpty() || characters.all(::isTwin)) return null
        return if (isDigit(characters.last())) Kind.DIGITS else Kind.LETTERS
    }

    private fun isDigit(character: Char) = character in '0'..'9'
    private fun isLetter(character: Char) = character in 'A'..'Z'
    private fun isTwin(character: Char) = character in DIGIT_OF_TWIN || character in LETTER_OF_TWIN

    /** The letters that are drawn like a digit, and that digit. */
    private val DIGIT_OF_TWIN = mapOf('O' to '0', 'I' to '1')
    private val LETTER_OF_TWIN = DIGIT_OF_TWIN.entries.associate { (letter, digit) -> digit to letter }
}
