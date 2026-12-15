package com.ccp.especifications.cache;

/**
 * A command to the cache server that failed (the server unreachable, a timeout, a refused connection). It never reaches
 * the user: {@link CcpCacheFailureTolerant} reads the failure as a miss, or ignores it on a write, and only hands this error
 * to its failure handler, so that it is recorded (in {@code jn_jobsnow_error}, by the REST APIs).
 */
@SuppressWarnings("serial")
public class CcpErrorCacheFailed extends RuntimeException {

	/**
	 * Describes the failed command.
	 * @param operation the command ({@code get}, {@code put}, {@code delete}, {@code deleteAll})
	 * @param target the key, or how many keys
	 * @param cause the failure of the cache client
	 */
	public CcpErrorCacheFailed(String operation, String target, Throwable cause) {
		super("The cache failed on the operation '" + operation + "' of " + target + ", the flow went on without the cache", cause);
	}
}
