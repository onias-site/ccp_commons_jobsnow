package com.ccp.decorators;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Decorator over a timestamp in milliseconds ({@code Long}) offering calendar operations, date/time formatting,
 * midnight computation and thread sleeping. Midnight, year and formatting are all in the Brazilian time zone
 * (America/Sao_Paulo), whatever the time zone of the JVM (until 2026-10-07 year and formatting used the JVM one).
 */
public class CcpTimeDecorator implements CcpDecorator<Long> {

	/** The wrapped timestamp, in milliseconds since the epoch. */
	public final Long content;

	/**
	 * Wraps the given timestamp.
	 * @param time the timestamp in milliseconds
	 */
	public CcpTimeDecorator(Long time) {
		this.content = time;
	}

	/** Wraps the current time ({@code System.currentTimeMillis()}). */
	public CcpTimeDecorator() {
		this(System.currentTimeMillis());
	}

	/**
	 * Wraps the instant named by a text in the given {@code SimpleDateFormat} pattern, read in the America/Sao_Paulo time
	 * zone, as {@link #getFormattedDateTime(String)} writes it.
	 * @param formattedDateTime the date/time text
	 * @param pattern the {@code SimpleDateFormat} pattern
	 */
	public CcpTimeDecorator(String formattedDateTime, String pattern) {
		this(parse(formattedDateTime, pattern, Locale.getDefault(Locale.Category.FORMAT)));
	}

	/**
	 * Wraps the instant named by a text in the given {@code SimpleDateFormat} pattern and locale, read in the
	 * America/Sao_Paulo time zone, as {@link #getFormattedDateTime(String, Locale)} writes it. The locale matters to the
	 * patterns of the week ({@code YYYY}, {@code ww}): it says the first day of the week and the days of the first week.
	 * @param formattedDateTime the date/time text
	 * @param pattern the {@code SimpleDateFormat} pattern
	 * @param locale the locale of the pattern
	 */
	public CcpTimeDecorator(String formattedDateTime, String pattern, Locale locale) {
		this(parse(formattedDateTime, pattern, locale));
	}

	/**
	 * Reads a date/time text in the America/Sao_Paulo time zone.
	 * @param formattedDateTime the date/time text
	 * @param pattern the {@code SimpleDateFormat} pattern
	 * @param locale the locale of the pattern
	 * @return the timestamp in milliseconds
	 */
	private static Long parse(String formattedDateTime, String pattern, Locale locale) {
		SimpleDateFormat sdf = new SimpleDateFormat(pattern, locale);
		TimeZone brazilianTimeZone = TimeZone.getTimeZone("America/Sao_Paulo");
		sdf.setTimeZone(brazilianTimeZone);
		Date date = sdf.parse(formattedDateTime);
		long time = date.getTime();
		return time;
	}

	/**
	 * Computes how many whole seconds separate the wrapped timestamp from the midnight of its own day in the
	 * America/Sao_Paulo time zone (see {@link #getMidnight()}).
	 * @return the elapsed seconds
	 */
	public long getSecondsEnlapsedSinceMidnight() {
		Long midnight = this.getMidnight();
		Long millisSinceMidnight = this.content - midnight;
		long secondsSinceMidnight = (millisSinceMidnight) / 1000L;
		return secondsSinceMidnight;
	}

	/**
	 * Returns the year of the wrapped timestamp in the America/Sao_Paulo time zone, as {@link #getMidnight()} does. Until
	 * 2026-10-07 it used the time zone of the JVM, so on a server in UTC the last hours of December 31 already counted as
	 * the next year.
	 * @return the year
	 */
	public int getYear() {
		Calendar instance = this.getBrazilianCalendar();
		int year = instance.get(Calendar.YEAR);
		return year;
	}

	/**
	 * Returns the timestamp of the midnight of the day of the wrapped timestamp in the America/Sao_Paulo time zone.
	 * @return the midnight timestamp in milliseconds
	 */
	public Long getMidnight() {
		Calendar cal = this.getBrazilianCalendar();
		cal.set(Calendar.HOUR_OF_DAY, 0);
		cal.set(Calendar.MINUTE, 0);
		cal.set(Calendar.SECOND, 0);
		cal.set(Calendar.MILLISECOND, 0);
		long timeInMillis = cal.getTimeInMillis();
		return timeInMillis;

	}

	/**
	 * Formats the wrapped timestamp with the given {@code SimpleDateFormat} pattern, in the America/Sao_Paulo time zone,
	 * as {@link #getMidnight()} does. Until 2026-10-07 it used the time zone of the JVM: on a server outside Brazil the
	 * dates (and the keys of the expurgable and disposable records built from them) disagreed with the Brazilian midnight.
	 * @param pattern the {@code SimpleDateFormat} pattern
	 * @return the formatted date/time
	 */
	public String getFormattedDateTime(String pattern) {
		Locale defaultLocale = Locale.getDefault(Locale.Category.FORMAT);
		String formattedDateTime = this.getFormattedDateTime(pattern, defaultLocale);
		return formattedDateTime;
	}

	/**
	 * Formats the wrapped timestamp with the given {@code SimpleDateFormat} pattern and locale, in the America/Sao_Paulo
	 * time zone. The locale matters to the patterns of the week ({@code YYYY}, {@code ww}): it says the first day of the
	 * week and the days of the first week, so a period of a week must not depend on the locale of the JVM.
	 * @param pattern the {@code SimpleDateFormat} pattern
	 * @param locale the locale of the pattern
	 * @return the formatted date/time
	 */
	public String getFormattedDateTime(String pattern, Locale locale) {
		Date d = new Date();
		d.setTime(this.content);
		SimpleDateFormat sdf = new SimpleDateFormat(pattern, locale);
		TimeZone brazilianTimeZone = TimeZone.getTimeZone("America/Sao_Paulo");
		sdf.setTimeZone(brazilianTimeZone);
		String format = sdf.format(d);
		return format;
	}

	/**
	 * Returns a new {@code Calendar} set to the wrapped timestamp in the {@code America/Sao_Paulo} time zone.
	 * @return the calendar
	 */
	public Calendar getBrazilianCalendar() {
		TimeZone timeZone = TimeZone.getTimeZone("America/Sao_Paulo");
		Calendar calendar = Calendar.getInstance(timeZone);
		calendar.setTimeInMillis(this.content);
		return calendar;
	}

	/**
	 * Tells whether the wrapped timestamp falls on a Saturday or a Sunday, in the America/Sao_Paulo time zone.
	 * @return {@code true} on the weekend
	 */
	public boolean isWeekend() {
		Calendar calendar = this.getBrazilianCalendar();
		int dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK);
		boolean weekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY;
		return weekend;
	}

	/**
	 * Returns the timestamp of the given number of days before the wrapped one.
	 * @param days how many days back
	 * @return the earlier timestamp in milliseconds
	 */
	public long getDaysAgo(int days) {
		long daysInMillis = days * 24L * 60L * 60L * 1000L;
		long daysAgo = this.content - daysInMillis;
		return daysAgo;
	}

	/**
	 * Pauses the current thread.
	 * @param i the pause in milliseconds
	 * @return {@code true} when the pause completed; {@code false} when {@code i <= 0} or the thread was interrupted
	 */
	public boolean sleep(int i) {
		boolean noMoreDays = i <= 0;

		if (noMoreDays) {
			return false;
		}

		try {
			Thread.sleep(i);
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	/**
	 * Returns the wrapped timestamp.
	 * @return the timestamp in milliseconds
	 */
	public Long getContent() {
		return this.content;
	}
}
