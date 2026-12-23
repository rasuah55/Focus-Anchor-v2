package dev.oneapp.data.action

import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.study.Fsrs
import dev.oneapp.core.study.Memory
import dev.oneapp.core.today
import dev.oneapp.core.dayOf
import dev.oneapp.core.at
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Study subjects and their questions (H3.1). Each answer is one review; Undo takes it back and the card is as it was before. */
class StudyWork : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.AddStudy -> addStudy(action, ctx)
        is Action.EditStudy -> editStudy(action, ctx)
        is Action.AnswerCard -> answerCard(action, ctx)
        else -> null
    }

    private suspend fun addStudy(a: Action.AddStudy, ctx: Ctx): Outcome {
        if (a.title.isBlank()) throw CantDo("A study subject needs a title.")
        val kind = a.forKind; val forId = a.forId
        if ((kind == null) != (forId == null)) throw CantDo("A subject belongs to a project, a goal or a topic, or to nothing.")
        if (kind != null && forId != null && !belongsTo(ctx, kind, forId)) throw CantDo("That's gone.")
        val id = Ids.new()
        val line = "Added a study subject: ${a.title}"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = Kind.STUDY_SUBJECT to id
            put(Tables.studySubject, StudySubject(id = id, title = a.title, forKind = kind, forId = forId, createdAt = now))
        }
        return Outcome(line, log, listOf(id))
    }

    private suspend fun editStudy(a: Action.EditStudy, ctx: Ctx): Outcome {
        val subject = ctx.store.get(Tables.studySubject, a.subjectId) ?: throw CantDo("That subject is gone.")
        if (a.title?.isBlank() == true) throw CantDo("A study subject needs a title.")
        a.perDay?.let { if (it !in 1..10) throw CantDo("A subject asks 1 to 10 questions a day.") }
        val next = subject.copy(
            title = a.title ?: subject.title,
            on = a.on ?: subject.on,
            perDay = a.perDay ?: subject.perDay,
            remindAt = when (val at = a.remindAt) { null -> subject.remindAt; "" -> null; else -> at },
        )
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = "Changed a study subject"; about = Kind.STUDY_SUBJECT to subject.id
            if (next != subject) put(Tables.studySubject, next)
        }
        return Outcome("Changed a study subject", log, listOf(subject.id))
    }

    /**
     * A card answered again within 2 s of its last answer changes nothing. The check reads only reviews not in the bin,
     * so an answer taken back with Undo doesn't count against the next one.
     */
    private suspend fun answerCard(a: Action.AnswerCard, ctx: Ctx): Outcome {
        if (a.rating !in 1..4) throw CantDo("A study answer is forgot, hard, good or easy.")
        val retention = SettingsBook(ctx.store).get(Settings.studyRetention)
        val line = "Answered a study question"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = Kind.STUDY_CARD to a.cardId
            val card = get(Tables.studyCard, a.cardId) ?: throw CantDo("That question is gone.")
            val latest = many(Tables.studyReview, "SELECT * FROM study_review WHERE cardId = ? AND deletedAt IS NULL ORDER BY at DESC LIMIT 1", card.id).firstOrNull()
            if (latest != null && now - latest.at < RAPID_ANSWER_MS) return@write
            val today = ctx.store.clock.today()
            val lastDay = card.lastReviewAt?.let { ctx.store.clock.dayOf(it) }
            val days = lastDay?.let { ChronoUnit.DAYS.between(it, today).toInt() } ?: 0
            val prev = if (card.reps == 0) null else Memory(card.stability, card.difficulty)
            val memory = Fsrs.next(prev, a.rating, days)
            val wait = Fsrs.interval(memory.s, retention)
            val due = ctx.store.clock.at(today.plusDays(wait.toLong()), LocalTime.MIDNIGHT)
            val lapse = a.rating == 1 && card.state == CardState.REVIEW
            val state = when {
                a.rating == 1 && (card.state == CardState.REVIEW || card.state == CardState.RELEARNING) -> CardState.RELEARNING
                a.rating == 1 -> CardState.LEARNING
                else -> CardState.REVIEW
            }
            put(Tables.studyCard, card.copy(
                state = state, stability = memory.s, difficulty = memory.d, dueAt = due, lastReviewAt = now,
                reps = card.reps + 1, lapses = card.lapses + if (lapse) 1 else 0,
            ))
            put(Tables.studyReview, StudyReview(id = Ids.new(), cardId = card.id, at = now, rating = a.rating, ms = a.ms))
        }
        return Outcome(line, log, listOf(a.cardId))
    }

    private suspend fun belongsTo(ctx: Ctx, kind: Kind, id: String): Boolean = when (kind) {
        Kind.PROJECT -> ctx.store.get(Tables.project, id) != null
        Kind.GOAL -> ctx.store.get(Tables.goal, id) != null
        Kind.TOPIC -> ctx.store.get(Tables.topic, id) != null
        else -> false
    }

    private companion object {
        const val RAPID_ANSWER_MS = 2_000L
    }
}
