package com.ccp.especifications.cache;

import com.ccp.business.CcpBusiness;
import com.ccp.decorators.CcpJsonRepresentation;

/**
 * The default handler of a failure of the cache: writes it to the error output (the log of the process manager, of the
 * Cloud Run Job). The REST APIs replace it with the recorder of {@code jn_jobsnow_error}.
 */
public class CcpCachePrintFailure implements CcpBusiness {

	/** The single instance: the business keeps no state. */
	public static final CcpCachePrintFailure INSTANCE = new CcpCachePrintFailure();

	private CcpCachePrintFailure() {}

	/**
	 * Writes the failure.
	 * @param json the details of the failure
	 * @return the details of the failure
	 */
	public CcpJsonRepresentation apply(CcpJsonRepresentation json) {
		String failure = json.asPrettyJson();
		System.err.println(failure);
		return json;
	}
}
