package com.github.panwaramit.easy.groczy.slots

import groovy.transform.CompileStatic
import groovy.transform.Immutable

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** A time of the day in which the shop delivers, and the days on which a customer can choose it. */
@Immutable(knownImmutableClasses = [LocalTime])
@CompileStatic
class SlotWindow {

    String code
    LocalTime start
    LocalTime end
    int firstDay
    int lastDay
    int closesHoursBefore
    int capacity

    /** Reads what staff typed in. An error there names the window, so that they can find it. */
    static SlotWindow of(String code, String start, String end, Integer firstDay, Integer lastDay, Integer closesHoursBefore, Integer capacity) {
        try {
            SlotWindow window = new SlotWindow(code, LocalTime.parse(start), LocalTime.parse(end), firstDay, lastDay, closesHoursBefore, capacity)
            if (!window.start.isBefore(window.end) || firstDay < 0 || lastDay < firstDay || closesHoursBefore < 0) {
                throw new IllegalArgumentException('its end is not after its start, or its days or hours are wrong')
            }
            return window
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("The delivery window '${code}' cannot be used: ${e.message}", e)
        }
    }

    List<LocalDate> openDays(ZonedDateTime now) {
        return (firstDay..lastDay).collect { int days -> now.toLocalDate().plusDays(days) }.findAll { LocalDate day -> isOpen(day, now) }
    }

    boolean isOpen(LocalDate day, ZonedDateTime now) {
        long ahead = ChronoUnit.DAYS.between(now.toLocalDate(), day)
        return ahead >= firstDay && ahead <= lastDay && !now.plusHours(closesHoursBefore).isAfter(day.atTime(start).atZone(now.zone))
    }
}
