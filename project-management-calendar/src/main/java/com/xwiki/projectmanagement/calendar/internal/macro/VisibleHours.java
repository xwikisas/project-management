/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
package com.xwiki.projectmanagement.calendar.internal.macro;

import java.time.Duration;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.xwiki.rendering.macro.MacroExecutionException;

/**
 * The hours displayed by the week and day views of a calendar, written in the {@code timeInterval} parameter of the
 * calendar macros as a start and an end separated by a dash, e.g. {@code 06:00-20:00}. The end of the day is
 * {@code 24:00}, or {@code 00:00} as an end, which the time fields of the macro editor can hold. Like in the macro
 * editor, a missing start or end is the start or the end of the day, and a value without a dash is a start; without
 * any time, the calendar displays its default hours.
 *
 * @version $Id$
 * @since 1.5.0
 */
final class VisibleHours
{
    /**
     * A time of the day, in hours and minutes, with optional seconds.
     */
    private static final Pattern TIME = Pattern.compile("(\\d{1,2}):(\\d{2})(?::(\\d{2}))?");

    private static final Duration END_OF_DAY = Duration.ofDays(1);

    private static final String START_OF_DAY_TIME = "00:00";

    private static final String END_OF_DAY_TIME = "24:00";

    private final String start;

    private final String end;

    private VisibleHours(String start, String end)
    {
        this.start = start;
        this.end = end;
    }

    /**
     * The calendar displays the whole day or no time slot for times it can't read, no time slot when its visible
     * hours don't end after they start, and hours of the next day when they end after 24:00: all are reported as an
     * invalid parameter, rather than displaying an empty or a wrong week or day without explanation.
     *
     * @param timeInterval the value of the {@code timeInterval} parameter, or {@code null} when it isn't set
     * @return the visible hours
     * @throws MacroExecutionException if a time of the visible hours can't be read or comes after 24:00, or if their
     *     end doesn't come after their start
     */
    static VisibleHours parse(String timeInterval) throws MacroExecutionException
    {
        String[] times = split(timeInterval);
        String start = times[0];
        String end = times[1];
        Duration startTime = parseTime(start, timeInterval);
        Duration endTime = parseTime(end, timeInterval);
        if (isAfterEndOfDay(startTime) || isAfterEndOfDay(endTime)) {
            throw new MacroExecutionException(String.format("The [timeInterval] parameter must hold times between "
                + "00:00 and 24:00 (e.g. 06:00-20:00), but is [%s].", timeInterval));
        }
        if (Duration.ZERO.equals(endTime)) {
            // The end of the day, which the calendar needs as 24:00.
            end = END_OF_DAY_TIME;
            endTime = END_OF_DAY;
        }
        if (startTime != null && endTime != null && endTime.compareTo(startTime) <= 0) {
            throw new MacroExecutionException(String.format("The [timeInterval] parameter must end after it starts "
                + "(e.g. 06:00-20:00), but is [%s].", timeInterval));
        }
        return new VisibleHours(start, end);
    }

    /**
     * @return the first visible hour, e.g. {@code 06:00}, or {@code null} for the default hours of the calendar
     */
    String getStart()
    {
        return this.start;
    }

    /**
     * @return the end of the last visible hour, e.g. {@code 20:00}, or {@code null} for the default hours of the
     *     calendar
     */
    String getEnd()
    {
        return this.end;
    }

    /**
     * @param timeInterval the value of the {@code timeInterval} parameter, or {@code null} when it isn't set
     * @return the start and the end of the visible hours, the start or the end of the day standing for a missing one,
     *     or two {@code null} when the parameter holds no time
     */
    private static String[] split(String timeInterval)
    {
        if (timeInterval == null) {
            return new String[2];
        }
        int separator = timeInterval.indexOf('-');
        String start = StringUtils.trimToNull(separator < 0 ? timeInterval : timeInterval.substring(0, separator));
        String end = separator < 0 ? null : StringUtils.trimToNull(timeInterval.substring(separator + 1));
        if (start == null && end == null) {
            return new String[2];
        }
        return new String[] { Objects.requireNonNullElse(start, START_OF_DAY_TIME),
            Objects.requireNonNullElse(end, END_OF_DAY_TIME) };
    }

    private static boolean isAfterEndOfDay(Duration time)
    {
        return time != null && time.compareTo(END_OF_DAY) > 0;
    }

    /**
     * @param time a time of the day, e.g. {@code 06:00}, or {@code null}
     * @param timeInterval the value of the {@code timeInterval} parameter holding the time, for the error message
     * @return the duration since the start of the day, or {@code null} if there's no time
     * @throws MacroExecutionException if the time can't be read
     */
    private static Duration parseTime(String time, String timeInterval) throws MacroExecutionException
    {
        if (time == null) {
            return null;
        }
        Matcher matcher = TIME.matcher(time);
        if (!matcher.matches()) {
            throw new MacroExecutionException(String.format("The [timeInterval] parameter must hold a start and an "
                + "end time separated by a dash (e.g. 06:00-20:00), but is [%s].", timeInterval));
        }
        Duration duration =
            Duration.ofHours(Integer.parseInt(matcher.group(1))).plusMinutes(Integer.parseInt(matcher.group(2)));
        return matcher.group(3) != null ? duration.plusSeconds(Integer.parseInt(matcher.group(3))) : duration;
    }
}
