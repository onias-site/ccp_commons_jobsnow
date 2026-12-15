package com.ccp.especifications.cache;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import com.ccp.aop.CcpAllowNullReturn;
import com.ccp.business.CcpBusiness;
import com.ccp.decorators.CcpJsonFieldName;
import com.ccp.decorators.CcpJsonRepresentation;

/**
 * Wraps the cache so that its failures never reach the user (since 2026-12-15): the cache only buys performance, and the
 * database is always there behind it. A read that fails is a miss, a write or a removal that fails is skipped, and the
 * failure goes to {@link #failureHandler}, which the REST APIs point to {@code jn_jobsnow_error}.
 * <p>
 * Every use of the cache goes through it ({@link CcpCacheDecorator} wraps the implementation of the dependency injection).
 * Born from a 500 of {@code POST /skills/fromText} on 2026-12-15: the first command of an instance of Cloud Run that had
 * just started did not reach the Memorystore.
 * <ul>
 * <li>After a failure, reads and writes skip the cache for {@link #SECONDS_WITHOUT_THE_CACHE} seconds in the JVM: each
 * failed command waits for the timeouts of the client (some seconds), and paying them on every request would be the slowness
 * the wrapper exists to avoid. The removals are tried even then: a removal skipped while the server is back would leave an
 * outdated record served until it expires.</li>
 * <li>The trade-off accepted: a removal that fails leaves the outdated record in the cache until its expiration, if the
 * server comes back before that.</li>
 * <li>Each kind of failure (operation and class of the error) is handed to the handler at most once every
 * {@link #SECONDS_BETWEEN_REPORTS} seconds in the JVM, so a cache out of reach does not become one error per request.</li>
 * <li>A failure of the cache while the handler records another one (the error entity is cached too) is not handed again,
 * and a failure of the handler is only printed.</li>
 * </ul>
 */
public final class CcpCacheFailureTolerant implements CcpCache {

	/** The commands of the cache, as they are named in the failures. */
	enum Operations implements CcpJsonFieldName {
		get, put, delete, deleteAll
	}

	/** How long reads and writes skip the cache after a failure. */
	static final long SECONDS_WITHOUT_THE_CACHE = 30;

	/** The shortest interval between two reports of the same kind of failure. */
	static final long SECONDS_BETWEEN_REPORTS = 60;

	/**
	 * Records a failure of the cache: receives the JSON of a {@link CcpErrorCacheFailed}. The REST APIs set the recorder of
	 * {@code jn_jobsnow_error} before starting; the other processes keep the error output.
	 */
	public static CcpBusiness failureHandler = CcpCachePrintFailure.INSTANCE;

	/** Until when, in milliseconds since the epoch, reads and writes skip the cache. */
	private static final AtomicLong skipTheCacheUntil = new AtomicLong();

	/** When each kind of failure was last reported, in milliseconds since the epoch. */
	private static final Map<String, Long> lastReportOfTheFailure = new ConcurrentHashMap<>();

	/** Whether the thread is recording a failure, so a failure of the cache inside it is not reported again. */
	private static final ThreadLocal<Boolean> reportingAFailure = ThreadLocal.withInitial(() -> false);

	/** The wrapped cache. */
	private final CcpCache cache;

	/**
	 * Wraps the cache.
	 * @param cache the implementation of the dependency injection
	 */
	public CcpCacheFailureTolerant(CcpCache cache) {
		this.cache = cache;
	}

	/**
	 * Reads the key; a failure, or the cache skipped after a recent one, is a miss.
	 * @param key the cache key
	 * @return the value, or {@code null} on a miss
	 */
	@CcpAllowNullReturn
	public Object get(String key) {
		boolean skipTheCache = isTheCacheSkipped();

		if(skipTheCache) {
			return null;
		}

		try {
			Object value = this.cache.get(key);
			return value;
		} catch (RuntimeException e) {
			handleTheFailure(Operations.get, key, e);
			return null;
		}
	}

	/**
	 * Stores the value; a failure, or the cache skipped after a recent one, leaves it out of the cache.
	 * @param key the cache key
	 * @param value the value
	 * @param secondsDelay expiration in seconds
	 * @return this cache
	 */
	public CcpCache put(String key, Object value, int secondsDelay) {
		boolean skipTheCache = isTheCacheSkipped();

		if(skipTheCache) {
			return this;
		}

		try {
			this.cache.put(key, value, secondsDelay);
			return this;
		} catch (RuntimeException e) {
			handleTheFailure(Operations.put, key, e);
			return this;
		}
	}

	/**
	 * Removes the key, even while reads and writes skip the cache; a failure is only reported.
	 * @param key the cache key
	 */
	public void delete(String key) {
		try {
			this.cache.delete(key);
		} catch (RuntimeException e) {
			handleTheFailure(Operations.delete, key, e);
		}
	}

	/**
	 * Removes the keys, even while reads and writes skip the cache; a failure is only reported.
	 * @param keys the keys to remove
	 */
	public void deleteAll(Collection<String> keys) {
		try {
			this.cache.deleteAll(keys);
		} catch (RuntimeException e) {
			int keysCount = keys.size();
			String target = keysCount + " keys";
			handleTheFailure(Operations.deleteAll, target, e);
		}
	}

	/**
	 * Whether reads and writes are skipping the cache after a recent failure.
	 * @return {@code true} inside the interval
	 */
	private static boolean isTheCacheSkipped() {
		long now = System.currentTimeMillis();
		long skipUntil = skipTheCacheUntil.get();
		boolean skipped = now < skipUntil;
		return skipped;
	}

	/**
	 * Skips the cache for a while and reports the failure, at most once per interval for each kind of failure.
	 * @param operation the failed command
	 * @param target the key, or how many keys
	 * @param e the failure of the cache client
	 */
	private static void handleTheFailure(Operations operation, String target, RuntimeException e) {
		long now = System.currentTimeMillis();
		long skipUntil = now + SECONDS_WITHOUT_THE_CACHE * 1000;
		skipTheCacheUntil.set(skipUntil);

		boolean alreadyReporting = reportingAFailure.get();

		if(alreadyReporting) {
			return;
		}

		Class<? extends RuntimeException> failureClass = e.getClass();
		String failureClassName = failureClass.getName();
		String operationName = operation.name();
		String kindOfFailure = operationName + failureClassName;
		Long lastReport = lastReportOfTheFailure.getOrDefault(kindOfFailure, 0L);
		long nextReport = lastReport + SECONDS_BETWEEN_REPORTS * 1000;
		boolean reportedRecently = now < nextReport;

		if(reportedRecently) {
			return;
		}

		lastReportOfTheFailure.put(kindOfFailure, now);
		CcpErrorCacheFailed failure = new CcpErrorCacheFailed(operationName, target, e);
		CcpJsonRepresentation failureJson = new CcpJsonRepresentation(failure);
		reportingAFailure.set(true);
		try {
			failureHandler.execute(failureJson);
		} catch (RuntimeException reportFailure) {
			reportFailure.printStackTrace();
		} finally {
			reportingAFailure.set(false);
		}
	}
}
