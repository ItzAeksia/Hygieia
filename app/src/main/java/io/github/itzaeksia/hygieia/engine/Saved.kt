package io.github.itzaeksia.hygieia.engine

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** Turns the state and log into text and back. */
object Saved {
    fun write(state: State): String = JSONObject()
        .put("version", 1)
        .put("alarms", JSONArray(state.alarms.map {
            JSONObject().put("id", it.id).put("time", it.time.toString()).put("loudness", it.loudness.name)
                .put("date", it.date?.toString()).put("doneThrough", it.doneThrough.toEpochDay()).put("doneAt", it.doneAt)
                .put("dose", it.dose).put("day", it.day?.toString()).put("sound", it.sound)
        }))
        .put("dues", JSONArray(state.dues.map {
            JSONObject().put("alarm", it.alarm).put("at", it.at).put("loudness", it.loudness.name).put("rings", it.rings)
                .put("until", it.until).put("next", it.next).put("snoozed", it.snoozed)
                .put("dose", it.dose).put("day", it.day?.toString()).put("sound", it.sound)
        }))
        .put("events", JSONArray(state.events.map(::event)))
        .put("lastNumber", state.lastNumber)
        .put("facts", JSONArray(state.facts.map {
            JSONObject().put("time", it.time).put("day", it.day.toString()).put("answer", it.answer?.name).put("at", it.at).put("noted", it.noted).put("number", it.number)
        }))
        .put("lastFact", state.lastFact)
        .put("checkedOn", state.checkedOn)
        .toString()

    fun read(text: String): State {
        val json = JSONObject(text)
        return State(
            alarms = json.getJSONArray("alarms").objects().map {
                Alarm(
                    it.getLong("id"), LocalTime.parse(it.getString("time")), Loudness.valueOf(it.getString("loudness")),
                    it.date("date"),
                    LocalDate.ofEpochDay(it.getLong("doneThrough")), it.getLong("doneAt"),
                    it.optBoolean("dose"), it.date("day"), it.optInt("sound"),
                )
            },
            dues = json.getJSONArray("dues").objects().map {
                Due(
                    it.getLong("alarm"), it.getLong("at"), Loudness.valueOf(it.getString("loudness")), it.getInt("rings"),
                    it.moment("until"), it.moment("next"), it.getBoolean("snoozed"),
                    it.optBoolean("dose"), it.date("day"), it.optInt("sound"),
                )
            },
            events = json.getJSONArray("events").objects().map(::event),
            lastNumber = json.getLong("lastNumber"),
            // Version 0.1.0 had none of these.
            facts = json.optJSONArray("facts")?.objects().orEmpty().map {
                Fact(
                    it.getLong("time"), LocalDate.parse(it.getString("day")), if (it.has("answer")) Answer.valueOf(it.getString("answer")) else null,
                    it.getLong("at"), it.getLong("noted"), it.getLong("number"),
                )
            },
            lastFact = json.optLong("lastFact"),
            checkedOn = json.getString("checkedOn"),
        )
    }

    fun event(event: Event): JSONObject = JSONObject().put("number", event.number).put("at", event.at).put("what", event.what.name)
        .put("due", event.due).put("planned", event.planned).put("note", event.note)

    fun event(json: JSONObject) = Event(
        json.getLong("at"), What.valueOf(json.getString("what")), json.moment("due"), json.moment("planned"), json.getString("note"), json.getLong("number"),
    )

    private fun JSONObject.moment(name: String): Long? = if (has(name)) getLong(name) else null

    private fun JSONObject.date(name: String): LocalDate? = if (has(name)) LocalDate.parse(getString(name)) else null

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map(::getJSONObject)
}
